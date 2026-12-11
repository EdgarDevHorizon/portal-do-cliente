package br.com.qwerty.portal.review;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;
import br.com.qwerty.portal.tenancy.Client;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Criterio de aceite da S2: o gestor cria um projeto de video com etapas (template) e o cliente ve
 * etapas, prazos, responsavel e progresso. Etapa interna nao aparece para o cliente.
 */
@IntegrationTest
class StageAndProjectFlowTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;
    @Autowired
    ObjectMapper json;

    @Test
    void projetoDeVideoNasceComEtapasDoTemplateEClienteVeResponsavelEProgresso() throws Exception {
        UserAccount admin = data.admin();
        String adminToken = data.tokenFor(admin);
        Client client = data.client("Template");
        UserAccount clientUser = data.clientUser(client);

        JsonNode project = read(mvc.perform(post("/api/v1/projects").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clientId":"%s","code":"%s","name":"Filme","serviceType":"VIDEO","pmId":"%s",
                                 "dueDate":"2027-01-31"}""".formatted(client.getId(), TestData.unique("QW"), admin.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pmName").value("Admin"))
                .andExpect(jsonPath("$.clientName").value(client.getName()))
                .andExpect(jsonPath("$.progressPct").value(0))
                .andReturn().getResponse().getContentAsString());
        String projectId = project.get("id").asString();
        mvc.perform(put("/api/v1/projects/{id}/members/{u}", projectId, clientUser.getId())
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"approver\":true}"))
                .andExpect(status().isOk());

        JsonNode stages = read(mvc.perform(get("/api/v1/projects/{id}/stages", projectId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)))
                .andExpect(jsonPath("$[0].name").value("Roteiro"))
                .andExpect(jsonPath("$[5].name").value("Entrega"))
                .andReturn().getResponse().getContentAsString());

        // Conclui a primeira etapa com responsavel e prazo; cria uma etapa interna.
        mvc.perform(patch("/api/v1/stages/{id}", stages.get(0).get("id").asString())
                        .header("Authorization", bearer(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DONE\",\"ownerId\":\"%s\",\"dueDate\":\"2026-12-20\"}"
                                .formatted(admin.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerName").value("Admin"))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());
        mvc.perform(post("/api/v1/projects/{id}/stages", projectId).header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Backup interno\",\"clientVisible\":false}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.position").value(7));

        String clientToken = data.tokenFor(clientUser);
        mvc.perform(get("/api/v1/projects/{id}/stages", projectId).header("Authorization", bearer(clientToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)))
                .andExpect(jsonPath("$[*].name", not(hasItem("Backup interno"))))
                .andExpect(jsonPath("$[0].status").value("DONE"))
                .andExpect(jsonPath("$[0].ownerName").value("Admin"))
                .andExpect(jsonPath("$[0].dueDate").value("2026-12-20"));
        // 1 de 7 etapas concluida = 14%
        mvc.perform(get("/api/v1/projects/{id}", projectId).header("Authorization", bearer(clientToken)))
                .andExpect(jsonPath("$.pmName").value("Admin"))
                .andExpect(jsonPath("$.clientName").value(client.getName()))
                .andExpect(jsonPath("$.progressPct").value(14));
        mvc.perform(get("/api/v1/projects").header("Authorization", bearer(clientToken)))
                .andExpect(jsonPath("$[0].progressPct").value(14));

        // Feed: o cliente ve a mudanca de etapa visivel.
        mvc.perform(get("/api/v1/projects/{id}/activity", projectId).header("Authorization", bearer(clientToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].type", hasItem("stage_status_changed")))
                .andExpect(jsonPath("$[*].type", hasItem("project_created")))
                .andExpect(jsonPath("$[*].type", not(hasItem("stage_created"))));
    }

    @Test
    void templatesPorTipoDeServico() throws Exception {
        String adminToken = data.tokenFor(data.admin());
        Client client = data.client("Tipos");
        for (String type : List.of("WEBSITE", "MARKETING", "AI_CHATBOT")) {
            JsonNode p = read(mvc.perform(post("/api/v1/projects").header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"clientId\":\"%s\",\"code\":\"%s\",\"name\":\"P\",\"serviceType\":\"%s\"}"
                                    .formatted(client.getId(), TestData.unique("QW"), type)))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
            String first = switch (type) {
                case "WEBSITE" -> "Briefing";
                case "MARKETING" -> "Planejamento";
                default -> "Descoberta";
            };
            mvc.perform(get("/api/v1/projects/{id}/stages", p.get("id").asString())
                            .header("Authorization", bearer(adminToken)))
                    .andExpect(jsonPath("$[0].name").value(first));
        }
        // applyTemplate=false: sem etapas, progresso null; depois aplica o template pela rota.
        JsonNode empty = read(mvc.perform(post("/api/v1/projects").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"%s\",\"code\":\"%s\",\"name\":\"P\",\"serviceType\":\"APP\",\"applyTemplate\":false}"
                                .formatted(client.getId(), TestData.unique("QW"))))
                .andExpect(jsonPath("$.progressPct").isEmpty())
                .andReturn().getResponse().getContentAsString());
        String id = empty.get("id").asString();
        mvc.perform(post("/api/v1/projects/{id}/stages/template", id).header("Authorization", bearer(adminToken)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$", hasSize(6)));
        mvc.perform(post("/api/v1/projects/{id}/stages/template", id).header("Authorization", bearer(adminToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("stages_already_defined"));
    }

    @Test
    void equipeAlocadaEditaReordenaEApagaEtapasEClienteNaoEdita() throws Exception {
        Client client = data.client("CRUD");
        var project = data.project(client);
        UserAccount staff = data.staff();
        UserAccount clientUser = data.clientUser(client);
        data.link(project, staff, false);
        data.link(project, clientUser, false);
        String staffToken = data.tokenFor(staff);
        String clientToken = data.tokenFor(clientUser);

        String a = createStage(staffToken, project.getId().toString(), "A");
        String b = createStage(staffToken, project.getId().toString(), "B");
        String c = createStage(staffToken, project.getId().toString(), "C");

        mvc.perform(put("/api/v1/projects/{id}/stages/order", project.getId())
                        .header("Authorization", bearer(staffToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stageIds\":[\"%s\",\"%s\",\"%s\"]}".formatted(c, a, b)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", contains("C", "A", "B")));
        mvc.perform(put("/api/v1/projects/{id}/stages/order", project.getId())
                        .header("Authorization", bearer(staffToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stageIds\":[\"%s\"]}".formatted(c)))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(delete("/api/v1/stages/{id}", c).header("Authorization", bearer(staffToken)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/projects/{id}/stages", project.getId()).header("Authorization", bearer(staffToken)))
                .andExpect(jsonPath("$[*].name", contains("A", "B")))
                .andExpect(jsonPath("$[0].position").value(1));

        // Cliente: ve, mas nao cria, altera nem apaga (403, pois o recurso e visivel para ele).
        mvc.perform(post("/api/v1/projects/{id}/stages", project.getId()).header("Authorization", bearer(clientToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"X\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/stages/{id}", a).header("Authorization", bearer(clientToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DONE\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/stages/{id}", a).header("Authorization", bearer(clientToken)))
                .andExpect(status().isForbidden());
        // Cliente nao pode ser responsavel por etapa.
        mvc.perform(patch("/api/v1/stages/{id}", a).header("Authorization", bearer(staffToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ownerId\":\"%s\"}".formatted(clientUser.getId())))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("invalid_owner"));
    }

    @Test
    void etapaInternaResponde404ParaOCliente() throws Exception {
        Client client = data.client("Interna");
        var project = data.project(client);
        UserAccount staff = data.staff();
        UserAccount clientUser = data.clientUser(client);
        data.link(project, staff, false);
        data.link(project, clientUser, false);
        String staffToken = data.tokenFor(staff);
        JsonNode stage = read(mvc.perform(post("/api/v1/projects/{id}/stages", project.getId())
                        .header("Authorization", bearer(staffToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Interna\",\"clientVisible\":false}"))
                .andReturn().getResponse().getContentAsString());
        mvc.perform(patch("/api/v1/stages/{id}", stage.get("id").asString())
                        .header("Authorization", bearer(data.tokenFor(clientUser)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DONE\"}"))
                .andExpect(status().isNotFound());
        assertThat(stage.get("clientVisible").asBoolean()).isFalse();
    }

    private String createStage(String token, String projectId, String name) throws Exception {
        return read(mvc.perform(post("/api/v1/projects/{id}/stages", projectId).header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asString();
    }

    private JsonNode read(String body) {
        return json.readTree(body);
    }
}
