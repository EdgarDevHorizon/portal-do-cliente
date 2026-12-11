package br.com.qwerty.portal.budget;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Orcamento como a API devolve: revisao vigente e historico. A cobranca e acertada fora do app.
 * approvedAmountCents so tem valor quando o status e APROVADO.
 */
public record BudgetView(UUID projectId, int revision, BudgetStatus status, BudgetRevisionKind kind,
                         long amountCents, Long approvedAmountCents, String currency, String description,
                         LocalDate approvedOn, Instant updatedAt,
                         List<RevisionView> revisions) {

    public record RevisionView(UUID id, int revision, BudgetRevisionKind kind, BudgetStatus status,
                               long amountCents, String description, LocalDate approvedOn, String note,
                               Instant createdAt) {
        static RevisionView of(BudgetRevision r) {
            return new RevisionView(r.getId(), r.getRevision(), r.getKind(), r.getStatus(), r.getAmountCents(),
                    r.getDescription(), r.getApprovedOn(), r.getNote(), r.getCreatedAt());
        }
    }

    static BudgetView of(List<BudgetRevision> history) {
        BudgetRevision current = history.getFirst();
        long amount = current.getAmountCents();
        return new BudgetView(current.getProjectId(), current.getRevision(), current.getStatus(), current.getKind(),
                amount, current.isApproved() ? amount : null, current.getCurrency(), current.getDescription(),
                current.getApprovedOn(), current.getCreatedAt(),
                history.stream().map(RevisionView::of).toList());
    }
}
