package br.com.qwerty.portal.approval;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.qwerty.portal.activity.ActivityFeedService;
import br.com.qwerty.portal.audit.AuditEvent;
import br.com.qwerty.portal.audit.AuditService;
import br.com.qwerty.portal.comments.CommentCounts;
import br.com.qwerty.portal.deliverable.Deliverable;
import br.com.qwerty.portal.deliverable.DeliverableAccess;
import br.com.qwerty.portal.deliverable.DeliverableAccess.VersionContext;
import br.com.qwerty.portal.deliverable.DeliverableRepository;
import br.com.qwerty.portal.deliverable.DeliverableVersion;
import br.com.qwerty.portal.deliverable.VersionRepository;
import br.com.qwerty.portal.deliverable.VersionReviewStatus;
import br.com.qwerty.portal.project.ProjectMemberId;
import br.com.qwerty.portal.project.ProjectMemberRepository;
import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.shared.error.ApiException;
import br.com.qwerty.portal.shared.web.RequestInfo;

/**
 * Decisao do aprovador designado sobre uma versao (aprovar ou pedir ajustes).
 * Ordem das regras: acesso (404) -> aprovador designado (403) -> Idempotency-Key ja usada (devolve o
 * mesmo registro) -> trava do entregavel -> versao atual (409) -> versao em revisao (409) ->
 * ajustes abertos sem confirmacao (422) -> grava em approvals (append-only), auditoria e feed.
 */
@Service
public class ApprovalService {

    private final DeliverableAccess access;
    private final DeliverableRepository deliverables;
    private final VersionRepository versions;
    private final ProjectMemberRepository members;
    private final ApprovalRepository approvals;
    private final CommentCounts commentCounts;
    private final AuditService audit;
    private final ActivityFeedService feed;
    private final Clock clock;

    public ApprovalService(DeliverableAccess access, DeliverableRepository deliverables, VersionRepository versions,
                           ProjectMemberRepository members, ApprovalRepository approvals,
                           CommentCounts commentCounts, AuditService audit, ActivityFeedService feed, Clock clock) {
        this.access = access;
        this.deliverables = deliverables;
        this.versions = versions;
        this.members = members;
        this.approvals = approvals;
        this.commentCounts = commentCounts;
        this.audit = audit;
        this.feed = feed;
        this.clock = clock;
    }

    @Transactional
    public ApprovalRecord decide(AuthenticatedUser user, UUID versionId, DecisionInput input, String idempotencyKey) {
        VersionContext ctx = access.requireVersion(user, versionId);
        requireDesignatedApprover(user, ctx);
        Optional<ApprovalRecord> replay = replay(user, versionId, idempotencyKey);
        if (replay.isPresent()) {
            return replay.get();
        }

        Deliverable d = deliverables.lockById(ctx.deliverable().getId(), ctx.project().getClientId())
                .orElseThrow(ApiException::notFound);
        // Depois da trava, a mesma chave pode ter sido gravada por um envio concorrente.
        replay = replay(user, versionId, idempotencyKey);
        if (replay.isPresent()) {
            return replay.get();
        }
        DeliverableVersion v = versions.findByIdAndClientId(versionId, d.getClientId())
                .orElseThrow(ApiException::notFound);
        if (!v.getId().equals(d.getCurrentVersionId())) {
            throw ApiException.conflict("version_not_current", "Esta versao nao e mais a atual");
        }
        if (v.getReviewStatus() == VersionReviewStatus.APPROVED) {
            throw ApiException.conflict("already_approved", "Esta versao ja foi aprovada");
        }
        if (v.getReviewStatus() != VersionReviewStatus.IN_REVIEW) {
            throw ApiException.conflict("version_not_in_review", "Esta versao nao esta aguardando revisao");
        }
        int open = commentCounts.openChangeRequests(d.getClientId(), v.getId());
        if (input.decision() == Decision.APPROVED && open > 0 && !input.acknowledgedOpenComments()) {
            throw ApiException.unprocessable("open_comments_pending",
                            "Existem ajustes em aberto. Confirme para aprovar mesmo assim")
                    .with("openCommentsCount", open);
        }

        RequestInfo request = RequestInfo.current();
        ApprovalRecord record = new ApprovalRecord(UUID.randomUUID(), d.getClientId(), d.getProjectId(), d.getId(),
                v.getId(), v.getVersionNumber(), input.decision(), user.id(), user.fullName(), user.email(),
                // Precisao do banco (microssegundos): a resposta repetida com a mesma chave fica identica.
                clock.instant().truncatedTo(ChronoUnit.MICROS), v.getSha256(), blankToNull(input.note()), open,
                input.acknowledgedOpenComments() && open > 0, request.ip(), request.userAgent(), idempotencyKey);
        approvals.insert(record);

        boolean approved = input.decision() == Decision.APPROVED;
        if (approved) {
            v.markApproved();
            d.approve(v.getId());
        } else {
            v.markChangesRequested();
            d.requestChanges();
        }
        audit.record(AuditEvent.byUser(user.id(), "approval", record.id(), approved ? "approved" : "changes_requested")
                .withClient(d.getClientId()).withProject(d.getProjectId())
                .withAfter(Map.of("versionId", v.getId().toString(), "versionNumber", v.getVersionNumber(),
                        "sha256", v.getSha256(), "openCommentsCount", open))
                .visibleToClient());
        String verb = approved ? " aprovou " : " pediu ajustes em ";
        feed.publishForClient(ctx.project(), user, approved ? "version_approved" : "changes_requested",
                user.fullName() + verb + d.getTitle() + " v" + v.getVersionNumber(),
                Map.of("deliverableId", d.getId().toString(), "versionId", v.getId().toString(),
                        "approvalId", record.id().toString()));
        return record;
    }

    /** Registro gravado por outro envio concorrente com a mesma chave (depois de um conflito no banco). */
    @Transactional(readOnly = true)
    public Optional<ApprovalRecord> findReplay(AuthenticatedUser user, UUID versionId, String idempotencyKey) {
        return replay(user, versionId, idempotencyKey);
    }

    @Transactional(readOnly = true)
    public List<ApprovalRecord> history(AuthenticatedUser user, UUID deliverableId) {
        Deliverable d = access.requireDeliverable(user, deliverableId).deliverable();
        return approvals.findByDeliverable(d.getClientId(), d.getId());
    }

    private Optional<ApprovalRecord> replay(AuthenticatedUser user, UUID versionId, String key) {
        return approvals.findByIdempotencyKey(user.id(), key).map(existing -> {
            if (!existing.versionId().equals(versionId)) {
                throw ApiException.conflict("idempotency_key_reused",
                        "Esta Idempotency-Key ja foi usada em outra decisao");
            }
            return existing;
        });
    }

    private void requireDesignatedApprover(AuthenticatedUser user, VersionContext ctx) {
        boolean approver = user.isClientUser() && members
                .findById(new ProjectMemberId(ctx.project().getId(), user.id()))
                .map(m -> m.isApprover() && m.getClientId().equals(user.clientId()))
                .orElse(false);
        if (!approver) {
            throw new ApiException(HttpStatus.FORBIDDEN, "not_approver",
                    "So o aprovador designado do projeto pode decidir sobre a versao");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public record DecisionInput(Decision decision, String note, boolean acknowledgedOpenComments) {
    }
}
