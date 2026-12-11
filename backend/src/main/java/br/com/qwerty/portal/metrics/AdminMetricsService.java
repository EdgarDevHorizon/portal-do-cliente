package br.com.qwerty.portal.metrics;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.qwerty.portal.project.ProjectStatus;

/**
 * Agrega os numeros do painel do admin com consultas de leitura (SQL portavel, PostgreSQL e H2).
 * So e chamado para ADMIN (o controller garante). Nao altera nada. Clientes e projetos excluidos
 * (deleted_at) ficam fora das contagens; aprovacoes entram sempre (historico).
 */
@Service
public class AdminMetricsService {

    static final ZoneId BRAZIL = ZoneId.of("America/Sao_Paulo");

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public AdminMetricsService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AdminMetrics compute() {
        Instant now = clock.instant();
        return new AdminMetrics(now, clients(), projects(), budgets(), reviews(now), rating());
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    private AdminMetrics.Clients clients() {
        return new AdminMetrics.Clients(
                count("SELECT COUNT(*) FROM clients WHERE deleted_at IS NULL"),
                count("SELECT COUNT(*) FROM clients WHERE status = 'ACTIVE' AND deleted_at IS NULL"),
                count("SELECT COUNT(*) FROM users WHERE role = 'CLIENT' AND is_active = TRUE"),
                count("SELECT COUNT(*) FROM users WHERE role IN ('ADMIN', 'STAFF') AND is_active = TRUE"));
    }

    private AdminMetrics.Projects projects() {
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (ProjectStatus s : ProjectStatus.values()) {
            byStatus.put(s.name(), 0L);
        }
        jdbc.query("SELECT status, COUNT(*) AS n FROM projects WHERE deleted_at IS NULL GROUP BY status",
                rs -> { byStatus.put(rs.getString("status"), rs.getLong("n")); });
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();
        long active = byStatus.get("PLANNING") + byStatus.get("IN_PROGRESS") + byStatus.get("IN_REVIEW")
                + byStatus.get("ON_HOLD");
        return new AdminMetrics.Projects(total, active, byStatus);
    }

    private AdminMetrics.Budgets budgets() {
        long withBudget = count("""
                SELECT COUNT(DISTINCT r.project_id) FROM project_budget_revisions r
                JOIN projects p ON p.id = r.project_id WHERE p.deleted_at IS NULL""");
        String latestApproved = """
                FROM project_budget_revisions r
                JOIN projects p ON p.id = r.project_id
                WHERE r.status = 'APROVADO' AND p.deleted_at IS NULL
                  AND r.revision = (SELECT MAX(r2.revision) FROM project_budget_revisions r2
                                    WHERE r2.project_id = r.project_id)""";
        long approvedProjects = count("SELECT COUNT(*) " + latestApproved);
        long approvedCents = count("SELECT COALESCE(SUM(r.amount_cents), 0) " + latestApproved);
        return new AdminMetrics.Budgets(withBudget, approvedProjects, approvedCents);
    }

    private AdminMetrics.Reviews reviews(Instant now) {
        OffsetDateTime since = now.minusSeconds(30L * 24 * 3600).atOffset(ZoneOffset.UTC);
        return new AdminMetrics.Reviews(
                count("""
                        SELECT COUNT(*) FROM deliverable_versions v
                        JOIN projects p ON p.id = v.project_id
                        WHERE v.review_status = 'IN_REVIEW' AND p.deleted_at IS NULL"""),
                count("SELECT COUNT(*) FROM approvals WHERE decision = 'APPROVED' AND decided_at >= ?", since),
                count("SELECT COUNT(*) FROM approvals WHERE decision = 'CHANGES_REQUESTED' AND decided_at >= ?", since),
                count("SELECT COUNT(*) FROM approvals WHERE decision = 'APPROVED'"));
    }

    private AdminMetrics.Rating rating() {
        Map<String, Long> distribution = new LinkedHashMap<>();
        for (int s = 1; s <= 5; s++) {
            distribution.put(String.valueOf(s), 0L);
        }
        jdbc.query("SELECT score, COUNT(*) AS n FROM app_ratings GROUP BY score",
                rs -> { distribution.put(String.valueOf(rs.getInt("score")), rs.getLong("n")); });
        long count = distribution.values().stream().mapToLong(Long::longValue).sum();
        Double average = null;
        if (count > 0) {
            long sum = 0;
            for (var e : distribution.entrySet()) {
                sum += Long.parseLong(e.getKey()) * e.getValue();
            }
            average = Math.round(sum * 10.0 / count) / 10.0;
        }
        List<AdminMetrics.RatingComment> recent = jdbc.query("""
                SELECT a.score AS score, a.comment AS comment, u.full_name AS user_name, c.name AS client_name,
                       a.updated_at AS updated_at
                FROM app_ratings a
                JOIN users u ON u.id = a.user_id
                LEFT JOIN clients c ON c.id = a.client_id
                WHERE a.comment IS NOT NULL
                ORDER BY a.updated_at DESC
                LIMIT 5""",
                (rs, n) -> new AdminMetrics.RatingComment(rs.getInt("score"), rs.getString("comment"),
                        rs.getString("user_name"), rs.getString("client_name"),
                        rs.getObject("updated_at", OffsetDateTime.class).toInstant()));
        return new AdminMetrics.Rating(average, count, distribution, recent);
    }
}
