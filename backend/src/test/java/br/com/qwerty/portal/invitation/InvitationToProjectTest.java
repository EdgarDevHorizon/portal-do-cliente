package br.com.qwerty.portal.invitation;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;
import br.com.qwerty.portal.tenancy.Client;
import tools.jackson.databind.ObjectMapper;

/**
 * Convite ligado a projeto: ao aceitar, a pessoa entra no projeto (e vira aprovadora, se pedido),
 * faz login e ja ve o projeto. Projeto de outro cliente e aprovador sem projeto sao recusados.
 */
@IntegrationTest
class InvitationToProjectTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;
    @Autowired
    ObjectMapper json;

    Client client;
    Client other;
    Project project;
    Project otherProject;
    String admin;

    @BeforeEach
    void setUp() throws Exception {
        client = data.client("Convite projeto");
        other = data.client("Outro cliente");
        project = data.project(client);
        otherProject = data.project(other);
        admin = data.tokenFor(data.admin());
    }

    @Test
    void aceitarConviteDeAprovadorIncluiNoProjetoEOLoginJaVeOProjeto() throws Exception {
        String email = TestData.unique("aprov") + "@cliente.test";
        String token = invite(email, project.getId(), true);

        mvc.perform(post("/api/v1/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\",\"fullName\":\"Ana Aprovadora\",\"password\":\"uma-senha-boa-123\"}"))
                .andExpect(status().isCreated());

        String login = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"uma-senha-boa-123\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String userToken = json.readTree(login).get("accessToken").asString();

        mvc.perform(get("/api/v1/projects").header("Authorization", bearer(userToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(project.getId().toString()));
        mvc.perform(get("/api/v1/projects/{id}/members", project.getId()).header("Authorization", bearer(admin)))
                .andExpect(jsonPath("$[?(@.email == '" + email + "')].approver").value(true));
    }

    @Test
    void codigoSoTemLetrasENumerosEAceitaColadoDoWhatsAppComSujeira() throws Exception {
        String email = TestData.unique("zap") + "@cliente.test";
        String token = invite(email, project.getId(), false);
        org.assertj.core.api.Assertions.assertThat(token).matches("[2-9A-HJKMNP-Z]{5}(-[2-9A-HJKMNP-Z]{5}){4}");

        // Colado de uma conversa: minusculas, sem hifens, entre asteriscos, com espaco e quebra de linha.
        String pasted = " *" + token.replace("-", " ").toLowerCase() + "*\\n"; // quebra de linha escapada no JSON
        mvc.perform(post("/api/v1/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + pasted + "\",\"fullName\":\"Zap\",\"password\":\"uma-senha-boa-123\"}"))
                .andExpect(status().isCreated());
        // Mensagem inteira do WhatsApp colada no campo: o codigo e achado no meio do texto.
        String email2 = TestData.unique("zap2") + "@cliente.test";
        String token2 = invite(email2, project.getId(), false);
        String whole = "Ola! Voce foi convidado(a) para o projeto. 1. Abra o app e toque em Tenho um convite."
                + " 2. Copie e cole o codigo abaixo: " + token2 + " 3. Crie sua senha. Seu login e " + email2 + ".";
        mvc.perform(post("/api/v1/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("token", whole, "fullName", "Zap 2",
                                "password", "uma-senha-boa-123"))))
                .andExpect(status().isCreated());
        // Codigo errado continua recusado.
        mvc.perform(post("/api/v1/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"ABCDE-ABCDE-ABCDE-ABCDE-ABCDE\",\"fullName\":\"X\",\"password\":\"uma-senha-boa-123\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void recusaProjetoDeOutroClienteEAprovadorSemProjeto() throws Exception {
        mvc.perform(post("/api/v1/clients/{id}/invitations", client.getId()).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"x" + UUID.randomUUID().toString().substring(0, 6) + "@c.test\",\"projectId\":\""
                                + otherProject.getId() + "\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("invalid_project"));
        mvc.perform(post("/api/v1/clients/{id}/invitations", client.getId()).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"y" + UUID.randomUUID().toString().substring(0, 6) + "@c.test\",\"approver\":true}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("approver_requires_project"));
    }

    private String invite(String email, UUID projectId, boolean approver) throws Exception {
        String response = mvc.perform(post("/api/v1/clients/{id}/invitations", client.getId())
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"projectId\":\"" + projectId + "\",\"approver\":" + approver + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.projectId").value(projectId.toString()))
                .andExpect(jsonPath("$.approver").value(approver))
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("acceptToken").asString();
    }
}
