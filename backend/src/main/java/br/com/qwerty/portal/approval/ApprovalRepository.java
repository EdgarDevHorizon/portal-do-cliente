package br.com.qwerty.portal.approval;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Acesso append-only a approvals: so INSERT e SELECT, sempre filtrado por cliente.
 * O fluxo completo de aprovacao (S5: versao atual, ajustes em aberto, idempotencia, janela de 5 s)
 * ficara num ApprovalService que usa este repositorio.
 */
@Repository
public class ApprovalRepository {

    private static final String COLUMNS = """
            id, client_id, project_id, deliverable_id, version_id, version_number, decision, decided_by,
            decided_by_name, decided_by_email, decided_at, asset_sha256, note, open_comments_count,
            acknowledged_open_comments, ip, user_agent, idempotency_key""";

    private final JdbcTemplate jdbc;

    public ApprovalRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(ApprovalRecord a) {
        jdbc.update("INSERT INTO approvals (" + COLUMNS + ") VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                a.id(), a.clientId(), a.projectId(), a.deliverableId(), a.versionId(), a.versionNumber(),
                a.decision().name(), a.decidedBy(), a.decidedByName(), a.decidedByEmail(),
                a.decidedAt().atOffset(ZoneOffset.UTC), a.assetSha256(), a.note(), a.openCommentsCount(),
                a.acknowledgedOpenComments(), a.ip(), a.userAgent(), a.idempotencyKey());
    }

    public List<ApprovalRecord> findByDeliverable(UUID clientId, UUID deliverableId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM approvals WHERE client_id = ? AND deliverable_id = ?"
                + " ORDER BY decided_at DESC", ApprovalRepository::map, clientId, deliverableId);
    }

    public Optional<ApprovalRecord> findByIdempotencyKey(UUID decidedBy, String key) {
        return jdbc.query("SELECT " + COLUMNS + " FROM approvals WHERE decided_by = ? AND idempotency_key = ?",
                ApprovalRepository::map, decidedBy, key).stream().findFirst();
    }

    private static ApprovalRecord map(ResultSet rs, int row) throws SQLException {
        return new ApprovalRecord(rs.getObject("id", UUID.class), rs.getObject("client_id", UUID.class),
                rs.getObject("project_id", UUID.class), rs.getObject("deliverable_id", UUID.class),
                rs.getObject("version_id", UUID.class), rs.getInt("version_number"),
                Decision.valueOf(rs.getString("decision")), rs.getObject("decided_by", UUID.class),
                rs.getString("decided_by_name"), rs.getString("decided_by_email"),
                rs.getObject("decided_at", OffsetDateTime.class).toInstant(), rs.getString("asset_sha256"),
                rs.getString("note"), rs.getInt("open_comments_count"),
                rs.getBoolean("acknowledged_open_comments"), rs.getString("ip"), rs.getString("user_agent"),
                rs.getString("idempotency_key"));
    }
}
