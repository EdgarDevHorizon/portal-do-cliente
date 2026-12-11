package br.com.qwerty.portal.tenancy;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;

/**
 * Criterio de aceite da S1: isolamento entre clientes e entre projetos.
 * Cenario: cliente A com projetos A1 (usuario incluido) e A2 (usuario nao incluido); cliente B com projeto B1.
 */
@IntegrationTest
class TenantIsolationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;

    Client clientA;
    Client clientB;
    Project projectA1;
    Project projectA2;
    Project projectB1;
    UserAccount userA;
    UserAccount userB;
    String tokenA;

    @BeforeEach
    void setUp() throws Exception {
        clientA = data.client("Cliente A");
        clientB = data.client("Cliente B");
        projectA1 = data.project(clientA);
        projectA2 = data.project(clientA);
        projectB1 = data.project(clientB);
        userA = data.clientUser(clientA);
        userB = data.clientUser(clientB);
        data.link(projectA1, userA, true);
        data.link(projectB1, userB, true);
        tokenA = data.tokenFor(userA);
    }

    @Test
    void usuarioDoClienteARecebe404NoProjetoDoClienteB() throws Exception {
        mvc.perform(get("/api/v1/projects/{id}", projectB1.getId()).header("Authorization", bearer(tokenA)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("not_found"));
        mvc.perform(get("/api/v1/projects/{id}/members", projectB1.getId()).header("Authorization", bearer(tokenA)))
                .andExpect(status().isNotFound());
    }

    @Test
    void usuarioDoClienteARecebe404NoCadastroDoClienteB() throws Exception {
        mvc.perform(get("/api/v1/clients/{id}", clientB.getId()).header("Authorization", bearer(tokenA)))
                .andExpect(status().isNotFound());
    }

    @Test
    void respostaParaRecursoDeOutroClienteEIgualAResposteParaRecursoInexistente() throws Exception {
        String other = mvc.perform(get("/api/v1/projects/{id}", projectB1.getId())
                        .header("Authorization", bearer(tokenA)))
                .andReturn().getResponse().getContentAsString();
        String missing = mvc.perform(get("/api/v1/projects/{id}", java.util.UUID.randomUUID())
                        .header("Authorization", bearer(tokenA)))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(other).isEqualTo(missing);
    }

    @Test
    void usuarioRecebe404EmProjetoDoProprioClienteAoQualNaoFoiVinculado() throws Exception {
        mvc.perform(get("/api/v1/projects/{id}", projectA2.getId()).header("Authorization", bearer(tokenA)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/projects/{id}/members", projectA2.getId()).header("Authorization", bearer(tokenA)))
                .andExpect(status().isNotFound());
    }

    @Test
    void usuarioDoClienteVeSoOProjetoEmQueFoiIncluido() throws Exception {
        mvc.perform(get("/api/v1/projects").header("Authorization", bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(projectA1.getId().toString()));
        mvc.perform(get("/api/v1/projects/{id}", projectA1.getId()).header("Authorization", bearer(tokenA)))
                .andExpect(status().isOk());
    }

    @Test
    void usuarioDoClienteListaSoOProprioCliente() throws Exception {
        mvc.perform(get("/api/v1/clients").header("Authorization", bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(clientA.getId().toString()));
    }

    @Test
    void adminVeTodosOsProjetos() throws Exception {
        String adminToken = data.tokenFor(data.admin());
        mvc.perform(get("/api/v1/projects").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(projectA1.getId().toString())))
                .andExpect(jsonPath("$[*].id", hasItem(projectA2.getId().toString())))
                .andExpect(jsonPath("$[*].id", hasItem(projectB1.getId().toString())));
        mvc.perform(get("/api/v1/projects/{id}", projectB1.getId()).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
    }

    @Test
    void equipeVeSoProjetosEmQueFoiIncluida() throws Exception {
        UserAccount staff = data.staff();
        data.link(projectB1, staff, false);
        String staffToken = data.tokenFor(staff);
        mvc.perform(get("/api/v1/projects").header("Authorization", bearer(staffToken)))
                .andExpect(jsonPath("$[*].id", containsInAnyOrder(projectB1.getId().toString())));
        mvc.perform(get("/api/v1/projects/{id}", projectA1.getId()).header("Authorization", bearer(staffToken)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/clients/{id}", clientA.getId()).header("Authorization", bearer(staffToken)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/clients/{id}", clientB.getId()).header("Authorization", bearer(staffToken)))
                .andExpect(status().isOk());
    }

    @Test
    void usuarioDoClienteNaoAlteraVinculos() throws Exception {
        mvc.perform(put("/api/v1/projects/{id}/members/{u}", projectA1.getId(), userA.getId())
                        .header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"approver\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/projects/{id}/members/{u}", projectB1.getId(), userB.getId())
                        .header("Authorization", bearer(tokenA)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminNaoConsegueVincularUsuarioDeOutroClienteAoProjeto() throws Exception {
        String adminToken = data.tokenFor(data.admin());
        mvc.perform(put("/api/v1/projects/{id}/members/{u}", projectA1.getId(), userB.getId())
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"approver\":false}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("user_client_mismatch"));
        mvc.perform(get("/api/v1/projects/{id}/members", projectA1.getId()).header("Authorization", bearer(adminToken)))
                .andExpect(jsonPath("$[*].userId", not(hasItem(userB.getId().toString()))));
    }
}
