package br.com.qwerty.portal.metrics;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


import org.junit.jupiter.api.BeforeEach;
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
 * Painel de rendimentos (so ADMIN; STAFF e CLIENT recebem 404) e avaliacao do app (cada usuario ve
 * e altera so a sua; o agregado so aparece no painel). Os totais sao globais, entao os testes
 * comparam o antes e o depois.
 */
@IntegrationTest
class AdminMetricsTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;
    @Autowired
    ObjectMapper json;

    Client client;
    String admin;
    String staff;
    String clientUser;
    String clientUser2;

    @BeforeEach
    void setUp() throws Exception {
        client = data.client("Metricas");
        admin = data.tokenFor(data.admin());
        staff = data.tokenFor(data.staff());
        UserAccount u = data.clientUser(client);
        clientUser = data.tokenFor(u);
        clientUser2 = data.tokenFor(data.clientUser(client));
    }

    private JsonNode metrics() throws Exception {
        String body = mvc.perform(get("/api/v1/admin/metrics").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    @Test
    void soOAdminVeOPainelEOsDemaisRecebem404() throws Exception {
        mvc.perform(get("/api/v1/admin/metrics").header("Authorization", bearer(staff)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/admin/metrics").header("Authorization", bearer(clientUser)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/admin/metrics")).andExpect(status().isUnauthorized());

        JsonNode m = metrics();
        assertThat(m.at("/clients/total").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(m.has("invoices")).isFalse();
        assertThat(m.has("payments")).isFalse();
        assertThat(m.at("/rating/distribution").size()).isEqualTo(5);
    }

    @Test
    void contaClientesNovos() throws Exception {
        JsonNode before = metrics();
        data.client("Metricas novo");
        JsonNode after = metrics();
        assertThat(after.at("/clients/total").asLong() - before.at("/clients/total").asLong()).isEqualTo(1);
    }

    @Test
    void avaliacaoDoAppUmaPorUsuarioEAgregadaNoPainel() throws Exception {
        JsonNode before = metrics();

        mvc.perform(get("/api/v1/app-rating").header("Authorization", bearer(clientUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").doesNotExist());

        rate(clientUser, "{\"score\":4,\"comment\":\"  Muito pratico  \"}");
        rate(clientUser, "{\"score\":5,\"comment\":\"Melhor ainda\"}"); // substitui a anterior
        rate(clientUser2, "{\"score\":3}");

        mvc.perform(get("/api/v1/app-rating").header("Authorization", bearer(clientUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(5))
                .andExpect(jsonPath("$.comment").value("Melhor ainda"));
        // Cada usuario ve so a propria avaliacao.
        mvc.perform(get("/api/v1/app-rating").header("Authorization", bearer(clientUser2)))
                .andExpect(jsonPath("$.score").value(3))
                .andExpect(jsonPath("$.comment").doesNotExist());

        mvc.perform(put("/api/v1/app-rating").header("Authorization", bearer(clientUser))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"score\":6}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/app-rating").header("Authorization", bearer(clientUser))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"score\":0}"))
                .andExpect(status().isBadRequest());

        JsonNode after = metrics();
        assertThat(after.at("/rating/count").asLong() - before.at("/rating/count").asLong()).isEqualTo(2);
        assertThat(after.at("/rating/distribution/5").asLong() - before.at("/rating/distribution/5").asLong())
                .isEqualTo(1);
        assertThat(after.at("/rating/distribution/4").asLong() - before.at("/rating/distribution/4").asLong())
                .isZero();
        assertThat(after.at("/rating/average").isNumber()).isTrue();
        assertThat(after.at("/rating/recent/0/comment").asString()).isEqualTo("Melhor ainda");
        assertThat(after.at("/rating/recent/0/clientName").asString()).isEqualTo(client.getName());
    }

    private void rate(String token, String body) throws Exception {
        mvc.perform(put("/api/v1/app-rating").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }
}
