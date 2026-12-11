package br.com.qwerty.portal.audit;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import br.com.qwerty.portal.shared.web.RequestInfo;

/**
 * Acesso append-only a audit_log via JdbcTemplate: so INSERT e SELECT.
 * O banco rejeita UPDATE/DELETE por gatilho (migration V3).
 */
@Repository
public class AuditLogRepository {

    private final JdbcTemplate jdbc;
    private final String insertSql;

    public AuditLogRepository(JdbcTemplate jdbc, @Value("${portal.db.json-type}") String jsonType) {
        this.jdbc = jdbc;
        if (!jsonType.matches("[A-Za-z ]+")) {
            throw new IllegalStateException("portal.db.json-type invalido");
        }
        this.insertSql = """
                INSERT INTO audit_log (occurred_at, actor_id, actor_type, client_id, project_id, entity_type,
                                       entity_id, action, before_data, after_data, client_visible, ip,
                                       user_agent, request_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS %1$s), CAST(? AS %1$s), ?, ?, ?, ?)
                """.formatted(jsonType);
    }

    public void insert(AuditEvent e, OffsetDateTime occurredAt, String beforeJson, String afterJson,
                       RequestInfo request) {
        jdbc.update(insertSql, occurredAt, e.actorId(), e.actorType().name(), e.clientId(), e.projectId(),
                e.entityType(), e.entityId(), e.action(), beforeJson, afterJson, e.clientVisible(), request.ip(),
                request.userAgent(), request.requestId());
    }

    /** Feed do projeto, sempre filtrado por cliente e projeto. */
    public List<AuditLogEntry> findByProject(UUID clientId, UUID projectId, boolean onlyClientVisible, int limit) {
        String sql = """
                SELECT id, occurred_at, actor_id, actor_type, client_id, project_id, entity_type, entity_id,
                       action, before_data, after_data, client_visible, ip
                FROM audit_log
                WHERE client_id = ? AND project_id = ? AND (client_visible = TRUE OR ? = FALSE)
                ORDER BY occurred_at DESC, id DESC
                LIMIT ?
                """;
        return jdbc.query(sql, AuditLogRepository::map, clientId, projectId, onlyClientVisible, limit);
    }

    public List<AuditLogEntry> findByEntity(String entityType, UUID entityId) {
        String sql = """
                SELECT id, occurred_at, actor_id, actor_type, client_id, project_id, entity_type, entity_id,
                       action, before_data, after_data, client_visible, ip
                FROM audit_log WHERE entity_type = ? AND entity_id = ?
                ORDER BY occurred_at, id
                """;
        return jdbc.query(sql, AuditLogRepository::map, entityType, entityId);
    }

    private static AuditLogEntry map(ResultSet rs, int row) throws SQLException {
        return new AuditLogEntry(rs.getLong("id"),
                rs.getObject("occurred_at", OffsetDateTime.class).toInstant(),
                rs.getObject("actor_id", UUID.class), rs.getString("actor_type"),
                rs.getObject("client_id", UUID.class), rs.getObject("project_id", UUID.class),
                rs.getString("entity_type"), rs.getObject("entity_id", UUID.class), rs.getString("action"),
                rs.getString("before_data"), rs.getString("after_data"), rs.getBoolean("client_visible"),
                rs.getString("ip"));
    }

    static OffsetDateTime utc(java.time.Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
