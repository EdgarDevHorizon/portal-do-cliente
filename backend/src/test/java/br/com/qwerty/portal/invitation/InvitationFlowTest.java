package br.com.qwerty.portal.invitation;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;
import br.com.qwerty.portal.tenancy.Client;
import tools.jackson.databind.ObjectMapper;

@IntegrationTest
class InvitationFlowTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;
    @Autowired
    ObjectMapper json;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    InvitationRepository invitations;

    @Test
    void conviteDeClienteCriaUsuarioDaquelaEmpresaEFazLogin() throws Exception {
        Client client = data.client("Convidada");
        String adminToken = data.tokenFor(data.admin());
        String email = TestData.unique("novo") + "@empresa.test";

        String token = invite(adminToken, client.getId(), email);
        // o banco guarda so o hash do token, nunca o token em claro
        assertThat(invitations.findByTokenHash(token)).isEmpty();
        assertThat(invitations.findByTokenHash(InvitationTokens.hash(InvitationTokens.normalize(token)))).isPresent();

        mvc.perform(post("/api/v1/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                        .content(acceptBody(token)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("CLIENT"))
                .andExpect(jsonPath("$.clientId").value(client.getId().toString()));

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email.toUpperCase() + "\",\"password\":\"uma-senha-boa-123\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void conviteNaoPodeSerReutilizado() throws Exception {
        String adminToken = data.tokenFor(data.admin());
        String token = invite(adminToken, data.client("Reuso").getId(), TestData.unique("r") + "@x.test");
        mvc.perform(post("/api/v1/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                        .content(acceptBody(token)))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                        .content(acceptBody(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("invitation_invalid"));
    }

    @Test
    void conviteExpiradoNaoFunciona() throws Exception {
        String adminToken = data.tokenFor(data.admin());
        String token = invite(adminToken, data.client("Expira").getId(), TestData.unique("e") + "@x.test");
        jdbc.update("UPDATE invitations SET expires_at = ? WHERE token_hash = ?",
                Instant.now().minusSeconds(60).atOffset(java.time.ZoneOffset.UTC), InvitationTokens.hash(InvitationTokens.normalize(token)));

        mvc.perform(post("/api/v1/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                        .content(acceptBody(token)))
                .andExpect(status().isNotFound());
    }

    @Test
    void tokenFalsoNaoFunciona() throws Exception {
        mvc.perform(post("/api/v1/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                        .content(acceptBody("token-que-nao-existe")))
                .andExpect(status().isNotFound());
    }

    @Test
    void somenteAdminConvida() throws Exception {
        Client client = data.client("SoAdmin");
        String clientToken = data.tokenFor(data.clientUser(client));
        mvc.perform(post("/api/v1/clients/{id}/invitations", client.getId())
                        .header("Authorization", bearer(clientToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"a@b.test\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/staff/invitations")
                        .header("Authorization", bearer(clientToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"a@b.test\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void conviteDeEquipeCriaUsuarioSemCliente() throws Exception {
        String adminToken = data.tokenFor(data.admin());
        String response = mvc.perform(post("/api/v1/staff/invitations")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + TestData.unique("prod") + "@qwerty.test\",\"role\":\"STAFF\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String token = json.readTree(response).get("acceptToken").asString();
        mvc.perform(post("/api/v1/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                        .content(acceptBody(token)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("STAFF"))
                .andExpect(jsonPath("$.clientId").doesNotExist());
    }

    private String invite(String adminToken, UUID clientId, String email) throws Exception {
        String response = mvc.perform(post("/api/v1/clients/{id}/invitations", clientId)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("acceptToken").asString();
    }

    private static String acceptBody(String token) {
        return "{\"token\":\"" + token + "\",\"fullName\":\"Pessoa Convidada\",\"password\":\"uma-senha-boa-123\"}";
    }
}
