package br.com.qwerty.portal.budget;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.ResultActions;

import br.com.qwerty.portal.audit.AuditLogEntry;
import br.com.qwerty.portal.audit.AuditLogRepository;
import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;
import br.com.qwerty.portal.tenancy.Client;

/**
 * Orcamento do projeto: isolamento (STAFF e outro cliente recebem 404) e historico de aditivos.
 * A cobranca e acertada fora do app, entao o orcamento nao tem totais de faturas.
 */
@IntegrationTest
class BudgetFlowTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;
    @Autowired
    AuditLogRepository auditLog;
    @Autowired
    BudgetRevisionRepository revisions;
    @Autowired
    JdbcTemplate jdbc;

    Client clientA;
    Client clientB;
    Project projectA;
    Project projectA2;
    Project projectB;
    String admin;
    String staff;
    String userA;
    String userA2;
    String userB;

    @BeforeEach
    void setUp() throws Exception {
        clientA = data.client("Orc A");
        clientB = data.client("Orc B");
        projectA = data.project(clientA);
        projectA2 = data.project(clientA);
        projectB = data.project(clientB);
        UserAccount staffUser = data.staff();
        UserAccount a = data.clientUser(clientA);
        UserAccount a2 = data.clientUser(clientA);
        UserAccount b = data.clientUser(clientB);
        data.link(projectA, a, true);
        data.link(projectA, staffUser, false);
        data.link(projectA2, a2, false);
        data.link(projectB, b, true);
        admin = data.tokenFor(data.admin());
        staff = data.tokenFor(staffUser);
        userA = data.tokenFor(a);
        userA2 = data.tokenFor(a2);
        userB = data.tokenFor(b);
    }

    // ------------------------------------------------------------------ isolamento

    @Test
    void equipeRecebe404MesmoNoProjetoEmQueEstaIncluida() throws Exception {
        saveBudget(projectA, 1_000_000, "APROVADO").andExpect(status().isOk());
        for (RequestBuilder r : List.of(
                get("/api/v1/projects/{id}/budget", projectA.getId()),
                put("/api/v1/projects/{id}/budget", projectA.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content(budgetBody(5_000, "PROPOSTO", null)))) {
            mvc.perform(with(r, staff)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("not_found"));
        }
        assertThat(body(get("/api/v1/projects/{id}/budget", projectA.getId()), staff))
                .isEqualTo(body(get("/api/v1/projects/{id}/budget", UUID.randomUUID()), staff));
    }

    @Test
    void clienteBRecebe404NoOrcamentoDoClienteA() throws Exception {
        saveBudget(projectA, 1_000_000, "APROVADO").andExpect(status().isOk());
        mvc.perform(get("/api/v1/projects/{id}/budget", projectA.getId()).header("Authorization", bearer(userB)))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/projects/{id}/budget", projectA.getId()).header("Authorization", bearer(userB))
                        .contentType(MediaType.APPLICATION_JSON).content(budgetBody(1, "APROVADO", null)))
                .andExpect(status().isNotFound());
        // mesmo cliente, mas fora do projeto: tambem 404
        mvc.perform(get("/api/v1/projects/{id}/budget", projectA.getId()).header("Authorization", bearer(userA2)))
                .andExpect(status().isNotFound());
        String other = body(get("/api/v1/projects/{id}/budget", projectA.getId()), userB);
        String missing = body(get("/api/v1/projects/{id}/budget", UUID.randomUUID()), userB);
        assertThat(other).isEqualTo(missing);
    }

    @Test
    void clienteIncluidoVeMasSoOAdminAltera() throws Exception {
        saveBudget(projectA, 800_000, "PROPOSTO").andExpect(status().isOk());
        mvc.perform(get("/api/v1/projects/{id}/budget", projectA.getId()).header("Authorization", bearer(userA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROPOSTO"))
                .andExpect(jsonPath("$.amountCents").value(800_000))
                .andExpect(jsonPath("$.approvedAmountCents").doesNotExist());
        mvc.perform(put("/api/v1/projects/{id}/budget", projectA.getId()).header("Authorization", bearer(userA))
                        .contentType(MediaType.APPLICATION_JSON).content(budgetBody(900_000, "APROVADO", null)))
                .andExpect(status().isForbidden());
    }

    @Test
    void projetoSemOrcamentoResponde404Proprio() throws Exception {
        mvc.perform(get("/api/v1/projects/{id}/budget", projectA.getId()).header("Authorization", bearer(admin)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("budget_not_found"));
    }

    @Test
    void orcamentoNaoTemMaisTotaisDeFaturas() throws Exception {
        saveBudget(projectA, 1_000_000, "APROVADO").andExpect(status().isOk());
        mvc.perform(get("/api/v1/projects/{id}/budget", projectA.getId()).header("Authorization", bearer(userA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvedAmountCents").value(1_000_000))
                .andExpect(jsonPath("$.billedCents").doesNotExist())
                .andExpect(jsonPath("$.paidCents").doesNotExist())
                .andExpect(jsonPath("$.remainingCents").doesNotExist());
    }

    // ------------------------------------------------------------------ revisoes e aditivos

    @Test
    void aditivoGeraNovaRevisaoSemSobrescreverEGravaAuditoria() throws Exception {
        saveBudget(projectA, 400_000, "PROPOSTO").andExpect(jsonPath("$.kind").value("INICIAL"));
        saveBudget(projectA, 450_000, "PROPOSTO").andExpect(jsonPath("$.kind").value("REVISAO"));
        mvc.perform(put("/api/v1/projects/{id}/budget", projectA.getId()).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(budgetBody(450_000, "APROVADO", "\"approvedOn\":\"2026-11-30\",\"expectedRevision\":2,")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("APROVACAO"))
                .andExpect(jsonPath("$.approvedOn").value("2026-11-30"));

        // aprovado nao volta a proposto
        saveBudget(projectA, 300_000, "PROPOSTO").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("budget_already_approved"));
        // revisao esperada desatualizada
        mvc.perform(put("/api/v1/projects/{id}/budget", projectA.getId()).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(budgetBody(500_000, "APROVADO", "\"expectedRevision\":2,")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("budget_changed"));

        mvc.perform(put("/api/v1/projects/{id}/budget", projectA.getId()).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(budgetBody(520_000, "APROVADO", "\"note\":\"Mais 2 videos\",\"expectedRevision\":3,")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(4))
                .andExpect(jsonPath("$.kind").value("ADITIVO"))
                .andExpect(jsonPath("$.approvedAmountCents").value(520_000))
                .andExpect(jsonPath("$.revisions", hasSize(4)))
                .andExpect(jsonPath("$.revisions[0].note").value("Mais 2 videos"))
                .andExpect(jsonPath("$.revisions[1].amountCents").value(450_000))
                .andExpect(jsonPath("$.revisions[3].amountCents").value(400_000));

        // o cliente ve o historico completo
        mvc.perform(get("/api/v1/projects/{id}/budget", projectA.getId()).header("Authorization", bearer(userA)))
                .andExpect(jsonPath("$.revisions", hasSize(4)));

        List<BudgetRevision> history = revisions.findHistory(clientA.getId(), projectA.getId());
        assertThat(history).extracting(BudgetRevision::getAmountCents)
                .containsExactly(520_000L, 450_000L, 450_000L, 400_000L);
        List<String> actions = history.stream()
                .flatMap(r -> auditLog.findByEntity("project_budget", r.getId()).stream())
                .map(AuditLogEntry::action).toList();
        assertThat(actions).containsExactly("amended", "approved", "revised", "created");
        AuditLogEntry amended = auditLog.findByEntity("project_budget", history.getFirst().getId()).getFirst();
        assertThat(amended.before()).contains("450000");
        assertThat(amended.after()).contains("520000").contains("ADITIVO");
    }

    @Test
    void revisaoGravadaNaoPodeSerAlteradaNoBanco() throws Exception {
        saveBudget(projectA, 400_000, "APROVADO").andExpect(status().isOk());
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE project_budget_revisions SET amount_cents = 1 WHERE project_id = ?", projectA.getId()))
                .isInstanceOf(Exception.class);
    }

    @Test
    void semMudancaNaoGeraRevisao() throws Exception {
        saveBudget(projectA, 400_000, "APROVADO").andExpect(status().isOk());
        saveBudget(projectA, 400_000, "APROVADO").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("budget_unchanged"));
    }

    // ------------------------------------------------------------------ apoio

    private ResultActions saveBudget(Project project, long amount, String status) throws Exception {
        return mvc.perform(put("/api/v1/projects/{id}/budget", project.getId()).header("Authorization", bearer(admin))
                .contentType(MediaType.APPLICATION_JSON).content(budgetBody(amount, status, null)));
    }

    private static String budgetBody(long amount, String status, String extra) {
        return "{" + (extra == null ? "" : extra) + """
                "amountCents":%d,"description":"Pacote de 4 videos","status":"%s"}""".formatted(amount, status);
    }

    private String body(RequestBuilder r, String token) throws Exception {
        return mvc.perform(with(r, token)).andReturn().getResponse().getContentAsString();
    }

    private static RequestBuilder with(RequestBuilder r, String token) {
        return ((org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<?>) r)
                .header("Authorization", bearer(token));
    }
}
