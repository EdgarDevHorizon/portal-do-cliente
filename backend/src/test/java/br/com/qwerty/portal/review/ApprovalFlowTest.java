package br.com.qwerty.portal.review;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import br.com.qwerty.portal.deliverable.Deliverable;
import br.com.qwerty.portal.deliverable.DeliverableVersion;
import br.com.qwerty.portal.deliverable.MediaKind;
import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;
import br.com.qwerty.portal.tenancy.Client;

/**
 * Criterios de aceite da S5: a mesma Idempotency-Key gera um unico registro, aprovar versao que nao e a
 * atual devolve 409, so o aprovador designado aprova, ajustes abertos exigem confirmacao, e o registro
 * guarda hash, versao, usuario, IP e user-agent, com auditoria e feed.
 */
@IntegrationTest
class ApprovalFlowTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;
    @Autowired
    JdbcTemplate jdbc;

    Project project;
    UserAccount staff;
    UserAccount approver;
    String approverToken;
    String reviewerToken;
    String staffToken;
    Deliverable deliverable;
    DeliverableVersion version;

    @BeforeEach
    void setUp() throws Exception {
        Client client = data.client("Aprovacao");
        project = data.project(client);
        staff = data.staff();
        approver = data.clientUser(client);
        UserAccount reviewer = data.clientUser(client);
        data.link(project, staff, false);
        data.link(project, approver, true);
        data.link(project, reviewer, false);
        approverToken = data.tokenFor(approver);
        reviewerToken = data.tokenFor(reviewer);
        staffToken = data.tokenFor(staff);
        deliverable = data.deliverable(project, MediaKind.VIDEO);
        version = data.version(deliverable, staff, true);
    }

    @Test
    void mesmaChaveDuasVezesGeraUmUnicoRegistroComProvaCompleta() throws Exception {
        String key = UUID.randomUUID().toString();
        String first = decide(approverToken, version, key, "{\"decision\":\"APPROVED\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.decision").value("APPROVED"))
                .andExpect(jsonPath("$.versionNumber").value(1))
                .andExpect(jsonPath("$.assetSha256").value("b".repeat(64)))
                .andReturn().getResponse().getContentAsString();
        String second = decide(approverToken, version, key, "{\"decision\":\"APPROVED\"}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat(second).isEqualTo(first);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM approvals WHERE version_id = ?", Integer.class,
                version.getId())).isEqualTo(1);

        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM approvals WHERE version_id = ?", version.getId());
        assertThat(row.get("decided_by")).isEqualTo(approver.getId());
        assertThat(row.get("asset_sha256")).isEqualTo("b".repeat(64));
        assertThat(row.get("version_number")).isEqualTo(1);
        assertThat(row.get("ip")).isEqualTo("203.0.113.7");
        assertThat(row.get("user_agent")).isEqualTo("QwertyPortal/1.0 (teste)");
        assertThat(row.get("decided_by_email")).isEqualTo(approver.getEmail());

        // Nova chave depois de aprovada: 409.
        decide(approverToken, version, UUID.randomUUID().toString(), "{\"decision\":\"APPROVED\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("already_approved"));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE entity_type = 'approval'"
                + " AND action = 'approved' AND project_id = ?", Integer.class, project.getId())).isEqualTo(1);
        mvc.perform(get("/api/v1/versions/{id}", version.getId()).header("Authorization", bearer(reviewerToken)))
                .andExpect(jsonPath("$.reviewStatus").value("APPROVED"));
        mvc.perform(get("/api/v1/projects/{id}/deliverables", project.getId())
                        .header("Authorization", bearer(reviewerToken)))
                .andExpect(jsonPath("$[0].reviewStatus").value("APPROVED"))
                .andExpect(jsonPath("$[0].approvedVersionId").value(version.getId().toString()));
        mvc.perform(get("/api/v1/projects/{id}/activity", project.getId())
                        .header("Authorization", bearer(reviewerToken)))
                .andExpect(jsonPath("$[*].type", hasItem("version_approved")));
        mvc.perform(get("/api/v1/deliverables/{id}/approvals", deliverable.getId())
                        .header("Authorization", bearer(reviewerToken)))
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void soOAprovadorDesignadoDecide() throws Exception {
        decide(reviewerToken, version, UUID.randomUUID().toString(), "{\"decision\":\"APPROVED\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("not_approver"));
        decide(staffToken, version, UUID.randomUUID().toString(), "{\"decision\":\"APPROVED\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("not_approver"));
        decide(data.tokenFor(data.admin()), version, UUID.randomUUID().toString(), "{\"decision\":\"APPROVED\"}")
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM approvals WHERE version_id = ?", Integer.class,
                version.getId())).isZero();
    }

    @Test
    void versaoQueNaoEAtualDevolve409() throws Exception {
        DeliverableVersion v2 = data.version(deliverable, staff, true);
        decide(approverToken, version, UUID.randomUUID().toString(), "{\"decision\":\"APPROVED\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("version_not_current"));
        decide(approverToken, v2, UUID.randomUUID().toString(), "{\"decision\":\"APPROVED\"}")
                .andExpect(status().isCreated());
    }

    @Test
    void ajustesAbertosExigemConfirmacaoExplicita() throws Exception {
        for (int t : new int[] {1000, 2000}) {
            mvc.perform(post("/api/v1/versions/{id}/comments", version.getId())
                            .header("Authorization", bearer(reviewerToken)).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"body\":\"Ajuste\",\"anchor\":{\"type\":\"TIMECODE\",\"timeMs\":" + t + "}}"))
                    .andExpect(status().isCreated());
        }
        // Nota interna nao conta como ajuste em aberto.
        mvc.perform(post("/api/v1/versions/{id}/comments", version.getId())
                        .header("Authorization", bearer(staffToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Nota\",\"visibility\":\"INTERNAL\"}"))
                .andExpect(status().isCreated());

        decide(approverToken, version, UUID.randomUUID().toString(), "{\"decision\":\"APPROVED\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("open_comments_pending"))
                .andExpect(jsonPath("$.openCommentsCount").value(2));
        decide(approverToken, version, UUID.randomUUID().toString(),
                "{\"decision\":\"APPROVED\",\"acknowledgedOpenComments\":true}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.openCommentsCount").value(2))
                .andExpect(jsonPath("$.acknowledgedOpenComments").value(true));
    }

    @Test
    void pedirAjustesNaoExigeConfirmacaoEBloqueiaNovaDecisao() throws Exception {
        mvc.perform(post("/api/v1/versions/{id}/comments", version.getId())
                        .header("Authorization", bearer(reviewerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Ajuste\"}"))
                .andExpect(status().isCreated());
        decide(approverToken, version, UUID.randomUUID().toString(),
                "{\"decision\":\"CHANGES_REQUESTED\",\"note\":\"Ver comentarios\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.note").value("Ver comentarios"));
        mvc.perform(get("/api/v1/versions/{id}", version.getId()).header("Authorization", bearer(approverToken)))
                .andExpect(jsonPath("$.reviewStatus").value("CHANGES_REQUESTED"));
        decide(approverToken, version, UUID.randomUUID().toString(), "{\"decision\":\"APPROVED\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("version_not_in_review"));
    }

    @Test
    void idempotencyKeyEObrigatoriaENaoPodeSerReusadaEmOutraVersao() throws Exception {
        mvc.perform(post("/api/v1/versions/{id}/decision", version.getId())
                        .header("Authorization", bearer(approverToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("idempotency_key_required"));

        String key = UUID.randomUUID().toString();
        decide(approverToken, version, key, "{\"decision\":\"CHANGES_REQUESTED\"}").andExpect(status().isCreated());
        Deliverable other = data.deliverable(project, MediaKind.IMAGE);
        DeliverableVersion otherVersion = data.version(other, staff, true);
        decide(approverToken, otherVersion, key, "{\"decision\":\"APPROVED\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("idempotency_key_reused"));
    }

    private ResultActions decide(String token, DeliverableVersion v, String key, String body) throws Exception {
        return mvc.perform(post("/api/v1/versions/{id}/decision", v.getId())
                .header("Authorization", bearer(token))
                .header("Idempotency-Key", key)
                .header("User-Agent", "QwertyPortal/1.0 (teste)")
                .with(r -> {
                    r.setRemoteAddr("203.0.113.7");
                    return r;
                })
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
