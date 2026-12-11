package br.com.qwerty.portal.review;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import br.com.qwerty.portal.audit.AuditLogRepository;
import br.com.qwerty.portal.deliverable.Deliverable;
import br.com.qwerty.portal.deliverable.DeliverableVersion;
import br.com.qwerty.portal.deliverable.MediaKind;
import br.com.qwerty.portal.deliverable.VersionRepository;
import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;
import br.com.qwerty.portal.tenancy.Client;

/** GET /versions/{id}/download: so depois da aprovacao, por URL assinada, com auditoria. */
@IntegrationTest
class VersionDownloadTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;
    @Autowired
    VersionRepository versions;
    @Autowired
    AuditLogRepository auditLog;
    @Autowired
    PlatformTransactionManager txManager;

    @Test
    void downloadAntesDaAprovacaoERecusadoEDepoisLiberadoParaClienteEEquipe() throws Exception {
        Client client = data.client("Download");
        Project project = data.project(client);
        UserAccount staff = data.staff();
        UserAccount clientUser = data.clientUser(client);
        data.link(project, staff, false);
        data.link(project, clientUser, true);
        Deliverable d = data.deliverable(project, MediaKind.IMAGE);
        DeliverableVersion v = data.version(d, staff, true);
        String clientToken = data.tokenFor(clientUser);
        String staffToken = data.tokenFor(staff);

        mvc.perform(get("/api/v1/versions/{id}/download", v.getId()).header("Authorization", bearer(clientToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("version_not_approved"));
        mvc.perform(get("/api/v1/versions/{id}/download", v.getId()).header("Authorization", bearer(staffToken)))
                .andExpect(status().isConflict());

        new TransactionTemplate(txManager).executeWithoutResult(s ->
                versions.findById(v.getId()).orElseThrow().markApproved());

        mvc.perform(get("/api/v1/versions/{id}/download", v.getId()).header("Authorization", bearer(clientToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value(org.hamcrest.Matchers.containsString("/api/v1/media?")))
                .andExpect(jsonPath("$.filename").value("arquivo.bin"));
        mvc.perform(get("/api/v1/versions/{id}/download", v.getId()).header("Authorization", bearer(staffToken)))
                .andExpect(status().isOk());
        assertThat(auditLog.findByEntity("version", v.getId()).stream()
                .filter(e -> e.action().equals("downloaded")).count()).isEqualTo(2);

        // fora do projeto: 404, como em qualquer rota de versao
        String outsider = data.tokenFor(data.clientUser(data.client("Outro")));
        mvc.perform(get("/api/v1/versions/{id}/download", v.getId()).header("Authorization", bearer(outsider)))
                .andExpect(status().isNotFound());
        String otherStaff = data.tokenFor(data.staff());
        mvc.perform(get("/api/v1/versions/{id}/download", v.getId()).header("Authorization", bearer(otherStaff)))
                .andExpect(status().isNotFound());
    }
}
