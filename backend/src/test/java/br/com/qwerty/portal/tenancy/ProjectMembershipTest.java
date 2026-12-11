package br.com.qwerty.portal.tenancy;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;

@IntegrationTest
class ProjectMembershipTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;

    @Test
    void adminCriaClienteEProjetoEVinculaUsuario() throws Exception {
        String adminToken = data.tokenFor(data.admin());
        String clientJson = mvc.perform(post("/api/v1/clients").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Nova Empresa\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String clientId = clientJson.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        mvc.perform(post("/api/v1/projects").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"" + clientId + "\",\"code\":\"" + TestData.unique("QW")
                                + "\",\"name\":\"Video institucional\",\"serviceType\":\"VIDEO\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PLANNING"));
    }

    @Test
    void cnpjComESemPontuacaoEOMesmoCliente() throws Exception {
        String adminToken = data.tokenFor(data.admin());
        String digits = String.format("%014d", Math.abs(java.util.UUID.randomUUID().getMostSignificantBits()) % 100_000_000_000_000L);
        String formatted = digits.substring(0, 2) + "." + digits.substring(2, 5) + "." + digits.substring(5, 8) + "/"
                + digits.substring(8, 12) + "-" + digits.substring(12);
        mvc.perform(post("/api/v1/clients").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Com pontuacao\",\"cnpj\":\"" + formatted + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cnpj").value(digits));
        mvc.perform(post("/api/v1/clients").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Sem pontuacao\",\"cnpj\":\"" + digits + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("cnpj_in_use"));
    }

    @Test
    void clienteNaoCriaProjetoNemCliente() throws Exception {
        Client client = data.client("Sem permissao");
        String token = data.tokenFor(data.clientUser(client));
        mvc.perform(post("/api/v1/clients").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"X\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/projects").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"" + client.getId() + "\",\"code\":\"QW-1\",\"name\":\"X\","
                                + "\"serviceType\":\"VIDEO\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void existeUmUnicoAprovadorPorProjeto() throws Exception {
        Client client = data.client("Aprovacao");
        Project project = data.project(client);
        UserAccount first = data.clientUser(client);
        UserAccount second = data.clientUser(client);
        String adminToken = data.tokenFor(data.admin());

        putMember(adminToken, project, first, true);
        putMember(adminToken, project, second, true);

        mvc.perform(get("/api/v1/projects/{id}/members", project.getId()).header("Authorization", bearer(adminToken)))
                .andExpect(jsonPath("$[?(@.approver == true)].userId").value(second.getId().toString()))
                .andExpect(jsonPath("$[?(@.userId == '" + first.getId() + "')].approver").value(false));
    }

    @Test
    void equipeNaoPodeSerAprovadora() throws Exception {
        Project project = data.project(data.client("Equipe"));
        String adminToken = data.tokenFor(data.admin());
        mvc.perform(put("/api/v1/projects/{id}/members/{u}", project.getId(), data.staff().getId())
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"approver\":true}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("approver_must_be_client_user"));
    }

    private void putMember(String token, Project project, UserAccount user, boolean approver) throws Exception {
        mvc.perform(put("/api/v1/projects/{id}/members/{u}", project.getId(), user.getId())
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"approver\":" + approver + "}"))
                .andExpect(status().isOk());
    }
}
