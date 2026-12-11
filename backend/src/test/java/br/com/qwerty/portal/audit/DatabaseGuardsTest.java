package br.com.qwerty.portal.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import br.com.qwerty.portal.approval.ApprovalRecord;
import br.com.qwerty.portal.approval.ApprovalRepository;
import br.com.qwerty.portal.approval.Decision;
import br.com.qwerty.portal.deliverable.Deliverable;
import br.com.qwerty.portal.deliverable.DeliverableVersion;
import br.com.qwerty.portal.deliverable.MediaKind;
import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;
import br.com.qwerty.portal.tenancy.Client;

/** Garantias que valem no banco, mesmo se a aplicacao tiver bug. */
@IntegrationTest
class DatabaseGuardsTest {

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    TestData data;
    @Autowired
    ApprovalRepository approvals;
    @Autowired
    AuditService audit;
    @Autowired
    AuditLogRepository auditLog;

    @Test
    void approvalsNaoAceitaUpdateNemDelete() {
        Client client = data.client("Imutavel");
        Project project = data.project(client);
        UserAccount approver = data.clientUser(client);
        Deliverable deliverable = data.deliverable(project, MediaKind.VIDEO);
        DeliverableVersion version = data.version(deliverable, data.staff(), true);
        UUID deliverableId = deliverable.getId();
        ApprovalRecord record = new ApprovalRecord(UUID.randomUUID(), client.getId(), project.getId(), deliverableId,
                version.getId(), 3, Decision.APPROVED, approver.getId(), approver.getFullName(),
                approver.getEmail(), Instant.now(), "a".repeat(64), null, 0, false, "127.0.0.1", "teste",
                UUID.randomUUID().toString());
        approvals.insert(record);

        assertThat(approvals.findByDeliverable(client.getId(), deliverableId)).hasSize(1);
        assertThat(approvals.findByDeliverable(UUID.randomUUID(), deliverableId)).isEmpty();

        assertThatThrownBy(() -> jdbc.update("UPDATE approvals SET note = 'alterado' WHERE id = ?", record.id()))
                .isInstanceOf(DataAccessException.class)
                .rootCause().hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM approvals WHERE id = ?", record.id()))
                .isInstanceOf(DataAccessException.class)
                .rootCause().hasMessageContaining("append-only");
        assertThat(approvals.findByDeliverable(client.getId(), deliverableId))
                .singleElement().satisfies(a -> assertThat(a.note()).isNull());
    }

    @Test
    void auditLogNaoAceitaUpdateNemDelete() {
        UUID entityId = UUID.randomUUID();
        audit.record(AuditEvent.bySystem("teste", entityId, "created").withAfter(Map.of("campo", "valor")));
        assertThat(auditLog.findByEntity("teste", entityId))
                .singleElement()
                .satisfies(e -> assertThat(e.after()).contains("campo"));

        assertThatThrownBy(() -> jdbc.update("UPDATE audit_log SET action = 'x' WHERE entity_id = ?", entityId))
                .isInstanceOf(DataAccessException.class)
                .rootCause().hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM audit_log WHERE entity_id = ?", entityId))
                .isInstanceOf(DataAccessException.class)
                .rootCause().hasMessageContaining("append-only");
    }

    @Test
    void bancoRecusaAprovacaoQueApontaParaVersaoDeOutroCliente() {
        Client clientA = data.client("FK aprov A");
        Client clientB = data.client("FK aprov B");
        Project projectA = data.project(clientA);
        Project projectB = data.project(clientB);
        Deliverable deliverableB = data.deliverable(projectB, MediaKind.IMAGE);
        DeliverableVersion versionB = data.version(deliverableB, data.staff(), true);
        UserAccount approverA = data.clientUser(clientA);
        // cliente A no registro, mas versao e entregavel do cliente B: a FK composta recusa
        ApprovalRecord crossed = new ApprovalRecord(UUID.randomUUID(), clientA.getId(), projectA.getId(),
                deliverableB.getId(), versionB.getId(), 1, Decision.APPROVED, approverA.getId(), "A", "a@a.test",
                Instant.now(), "c".repeat(64), null, 0, false, null, null, UUID.randomUUID().toString());
        assertThatThrownBy(() -> approvals.insert(crossed)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void bancoRecusaVersaoEPonteiroDeVersaoDeOutroCliente() {
        Client clientA = data.client("FK versao A");
        Client clientB = data.client("FK versao B");
        Project projectB = data.project(clientB);
        Deliverable deliverableB = data.deliverable(projectB, MediaKind.IMAGE);
        UserAccount staff = data.staff();
        // versao gravada com o client_id de A apontando para entregavel e projeto de B
        assertThatThrownBy(() -> jdbc.update("INSERT INTO deliverable_versions (id, client_id, project_id,"
                        + " deliverable_id, version_number, processing_status, review_status, storage_provider,"
                        + " original_filename, mime_type, size_bytes, sha256, uploaded_by, created_at)"
                        + " VALUES (?, ?, ?, ?, 99, 'READY', 'DRAFT', 'local', 'x', 'image/png', 1, ?, ?, ?)",
                UUID.randomUUID(), clientA.getId(), projectB.getId(), deliverableB.getId(), "d".repeat(64),
                staff.getId(), Instant.now().atOffset(ZoneOffset.UTC)))
                .isInstanceOf(DataAccessException.class);
        // o entregavel de B nao aponta a versao atual para uma versao que nao seja dele
        Deliverable deliverableA = data.deliverable(data.project(clientA), MediaKind.IMAGE);
        DeliverableVersion versionA = data.version(deliverableA, staff, false);
        assertThatThrownBy(() -> jdbc.update("UPDATE deliverables SET current_version_id = ? WHERE id = ?",
                versionA.getId(), deliverableB.getId()))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void bancoRecusaVincularUsuarioDeOutroClienteMesmoSemPassarPelaAplicacao() {
        Client clientA = data.client("FK A");
        Client clientB = data.client("FK B");
        Project projectA = data.project(clientA);
        UserAccount userB = data.clientUser(clientB);

        // tentativa 1: declarar o cliente correto do usuario (B) num projeto de A -> CHECK falha
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO project_members (project_id, client_id, user_id, user_client_id, user_role,
                                             is_approver, created_at)
                VALUES (?, ?, ?, ?, 'CLIENT', FALSE, ?)""", projectA.getId(), clientA.getId(), userB.getId(),
                clientB.getId(), Instant.now().atOffset(ZoneOffset.UTC)))
                .isInstanceOf(DataAccessException.class);
        // tentativa 2: mentir o cliente do usuario (A) -> FK composta (user_client_id, user_id) falha
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO project_members (project_id, client_id, user_id, user_client_id, user_role,
                                             is_approver, created_at)
                VALUES (?, ?, ?, ?, 'CLIENT', FALSE, ?)""", projectA.getId(), clientA.getId(), userB.getId(),
                clientA.getId(), Instant.now().atOffset(ZoneOffset.UTC)))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void bancoRecusaVincularUsuarioDoClienteOmitindoOClienteDoUsuario() {
        Client clientA = data.client("FK nulo A");
        Client clientB = data.client("FK nulo B");
        Project projectA = data.project(clientA);
        UserAccount userB = data.clientUser(clientB);

        // tentativa 3: omitir o cliente do usuario (NULL desliga a FK composta) fingindo ser da equipe
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO project_members (project_id, client_id, user_id, user_client_id, user_role,
                                             is_approver, created_at)
                VALUES (?, ?, ?, NULL, 'STAFF', FALSE, ?)""", projectA.getId(), clientA.getId(), userB.getId(),
                Instant.now().atOffset(ZoneOffset.UTC)))
                .isInstanceOf(DataAccessException.class);
        // tentativa 4: declarar o papel correto (CLIENT) mas sem o cliente do usuario -> CHECK falha
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO project_members (project_id, client_id, user_id, user_client_id, user_role,
                                             is_approver, created_at)
                VALUES (?, ?, ?, NULL, 'CLIENT', FALSE, ?)""", projectA.getId(), clientA.getId(), userB.getId(),
                Instant.now().atOffset(ZoneOffset.UTC)))
                .isInstanceOf(DataAccessException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM project_members WHERE user_id = ?", Integer.class,
                userB.getId())).isZero();
    }
}
