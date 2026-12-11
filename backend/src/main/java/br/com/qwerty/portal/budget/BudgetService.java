package br.com.qwerty.portal.budget;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import br.com.qwerty.portal.audit.AuditEvent;
import br.com.qwerty.portal.audit.AuditService;
import br.com.qwerty.portal.identity.UserRole;
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.project.ProjectAccessService;
import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.shared.error.ApiException;

/**
 * Orcamento do projeto. Quem ve: ADMIN todos; CLIENT os dos projetos em que esta incluido
 * (via ProjectAccessService); STAFF nunca (404). Escrita: so ADMIN.
 *
 * Toda alteracao grava uma nova revisao imutavel e um evento no audit_log. Depois de aprovado,
 * o orcamento so muda por ADITIVO (continua APROVADO). Projeto sem revisao nao tem orcamento.
 */
@Service
public class BudgetService {

    static final ZoneId BRAZIL = ZoneId.of("America/Sao_Paulo");
    static final long MAX_AMOUNT_CENTS = 100_000_000_000L;

    private final BudgetRevisionRepository revisions;
    private final ProjectAccessService access;
    private final AuditService audit;
    private final TransactionTemplate tx;
    private final Clock clock;

    public BudgetService(BudgetRevisionRepository revisions, ProjectAccessService access,
                         AuditService audit, PlatformTransactionManager txManager, Clock clock) {
        this.revisions = revisions;
        this.access = access;
        this.audit = audit;
        this.tx = new TransactionTemplate(txManager);
        this.clock = clock;
    }

    // ---------------------------------------------------------------- leitura

    public BudgetView get(AuthenticatedUser user, UUID projectId) {
        Project project = requireVisibleProject(user, projectId);
        List<BudgetRevision> history = revisions.findHistory(project.getClientId(), project.getId());
        if (history.isEmpty()) {
            // O usuario ja enxerga o projeto, entao um codigo proprio nao revela nada.
            throw new ApiException(org.springframework.http.HttpStatus.NOT_FOUND, "budget_not_found",
                    "Este projeto nao tem orcamento");
        }
        return toView(project, history);
    }

    // ---------------------------------------------------------------- escrita (admin)

    /**
     * Grava uma nova revisao. Sem orcamento: cria a primeira. Proposto: ajusta ou aprova.
     * Aprovado: so aditivo (status continua APROVADO). expectedRevision evita sobrepor uma mudanca concorrente.
     */
    public BudgetView save(AuthenticatedUser user, UUID projectId, BudgetChange change) {
        Project project = requireVisibleProject(user, projectId);
        if (!user.isAdmin()) {
            throw ApiException.forbidden();
        }
        validate(change);
        try {
            return tx.execute(status -> {
                List<BudgetRevision> history = new ArrayList<>(
                        revisions.findHistory(project.getClientId(), project.getId()));
                BudgetRevision previous = history.isEmpty() ? null : history.getFirst();
                int currentNumber = previous == null ? 0 : previous.getRevision();
                if (change.expectedRevision() != null && change.expectedRevision() != currentNumber) {
                    throw ApiException.conflict("budget_changed",
                            "O orcamento foi alterado por outra pessoa. Recarregue e tente de novo");
                }
                if (previous != null && previous.isApproved() && change.status() == BudgetStatus.PROPOSTO) {
                    throw ApiException.unprocessable("budget_already_approved",
                            "Orcamento aprovado so muda por aditivo (continua aprovado)");
                }
                String description = change.description().trim();
                String note = change.note() == null || change.note().isBlank() ? null : change.note().trim();
                if (previous != null && previous.getStatus() == change.status()
                        && previous.getAmountCents() == change.amountCents()
                        && previous.getDescription().equals(description)
                        && (change.approvedOn() == null || change.approvedOn().equals(previous.getApprovedOn()))) {
                    throw ApiException.unprocessable("budget_unchanged", "Nada mudou em relacao a revisao atual");
                }
                LocalDate approvedOn = change.status() == BudgetStatus.APROVADO
                        ? (change.approvedOn() != null ? change.approvedOn() : today()) : null;
                BudgetRevisionKind kind = BudgetRevisionKind.next(previous, change.status());
                BudgetRevision saved = revisions.saveAndFlush(new BudgetRevision(project.getClientId(),
                        project.getId(), currentNumber + 1, kind, change.status(), change.amountCents(), description,
                        approvedOn, note, user.id()));
                audit.record(AuditEvent.byUser(user.id(), "project_budget", saved.getId(), action(kind))
                        .withClient(project.getClientId()).withProject(project.getId())
                        .withBefore(previous == null ? null : snapshot(previous))
                        .withAfter(snapshot(saved)));
                history.addFirst(saved);
                return toView(project, history);
            });
        } catch (DataIntegrityViolationException e) {
            // Duas gravacoes simultaneas disputaram o mesmo numero de revisao.
            throw ApiException.conflict("budget_changed",
                    "O orcamento foi alterado por outra pessoa. Recarregue e tente de novo");
        }
    }

    // ---------------------------------------------------------------- apoio

    /** STAFF nunca ve orcamento (404 identico ao de projeto inexistente). */
    private Project requireVisibleProject(AuthenticatedUser user, UUID projectId) {
        if (user.role() == UserRole.STAFF) {
            throw ApiException.notFound();
        }
        return access.requireVisible(user, projectId);
    }

    private BudgetView toView(Project project, List<BudgetRevision> history) {
        return BudgetView.of(history);
    }

    private static void validate(BudgetChange change) {
        if (change.amountCents() <= 0 || change.amountCents() > MAX_AMOUNT_CENTS) {
            throw ApiException.badRequest("validation_error", "Valor do orcamento invalido");
        }
        if (change.description() == null || change.description().isBlank()) {
            throw ApiException.badRequest("validation_error", "Descreva o escopo do orcamento");
        }
        Objects.requireNonNull(change.status(), "status");
        if (change.status() == BudgetStatus.PROPOSTO && change.approvedOn() != null) {
            throw ApiException.badRequest("validation_error", "Orcamento proposto nao tem data de aprovacao");
        }
    }

    private static String action(BudgetRevisionKind kind) {
        return switch (kind) {
            case INICIAL -> "created";
            case REVISAO -> "revised";
            case APROVACAO -> "approved";
            case ADITIVO -> "amended";
        };
    }

    private static Map<String, Object> snapshot(BudgetRevision r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("revision", r.getRevision());
        m.put("kind", r.getKind().name());
        m.put("status", r.getStatus().name());
        m.put("amountCents", r.getAmountCents());
        m.put("approvedOn", r.getApprovedOn() == null ? null : r.getApprovedOn().toString());
        m.put("note", r.getNote());
        return m;
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(BRAZIL));
    }

    public record BudgetChange(long amountCents, String description, BudgetStatus status, LocalDate approvedOn,
                               String note, Integer expectedRevision) {
    }
}
