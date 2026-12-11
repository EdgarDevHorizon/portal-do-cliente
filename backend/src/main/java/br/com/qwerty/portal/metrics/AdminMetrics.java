package br.com.qwerty.portal.metrics;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Numeros do painel do admin (valores em centavos de BRL). */
public record AdminMetrics(
        Instant generatedAt,
        Clients clients,
        Projects projects,
        Budgets budgets,
        Reviews reviews,
        Rating rating) {

    /** total = todos; active = status ACTIVE; users = usuarios CLIENT ativos; staff = ADMIN e STAFF ativos. */
    public record Clients(long total, long active, long users, long staff) {
    }

    /** active = PLANNING, IN_PROGRESS, IN_REVIEW e ON_HOLD. */
    public record Projects(long total, long active, Map<String, Long> byStatus) {
    }

    /** approvedCents: soma do orcamento vigente APROVADO de cada projeto. */
    public record Budgets(long projectsWithBudget, long approvedProjects, long approvedCents) {
    }

    /** Versoes aguardando o cliente e decisoes dos ultimos 30 dias. */
    public record Reviews(long awaitingClient, long approvedLast30Days, long changesRequestedLast30Days,
                          long approvedTotal) {
    }

    /** average null sem avaliacoes; distribution tem as chaves "1" a "5". */
    public record Rating(Double average, long count, Map<String, Long> distribution, List<RatingComment> recent) {
    }

    public record RatingComment(int score, String comment, String userName, String clientName, Instant updatedAt) {
    }
}
