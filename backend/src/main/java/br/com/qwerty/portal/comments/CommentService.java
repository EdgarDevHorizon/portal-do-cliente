package br.com.qwerty.portal.comments;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.qwerty.portal.activity.ActivityFeedService;
import br.com.qwerty.portal.audit.AuditEvent;
import br.com.qwerty.portal.audit.AuditService;
import br.com.qwerty.portal.deliverable.DeliverableAccess;
import br.com.qwerty.portal.deliverable.DeliverableAccess.VersionContext;
import br.com.qwerty.portal.deliverable.DeliverableVersion;
import br.com.qwerty.portal.deliverable.MediaKind;
import br.com.qwerty.portal.deliverable.VersionReviewStatus;
import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.identity.UserRepository;
import br.com.qwerty.portal.identity.UserRole;
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.project.ProjectAccessService;
import br.com.qwerty.portal.project.ProjectMemberId;
import br.com.qwerty.portal.project.ProjectMemberRepository;
import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.shared.error.ApiException;

/**
 * Comentarios ancorados e pedidos de ajuste.
 * - O cliente so le e escreve comentarios visiveis ao cliente; nota interna nunca sai para ele.
 * - Threads de 1 nivel: resposta aponta para um comentario raiz da mesma versao.
 * - Status e responsavel do ajuste: so a equipe (ADMIN/STAFF com acesso ao projeto).
 */
@Service
public class CommentService {

    private final CommentRepository comments;
    private final DeliverableAccess versions;
    private final ProjectAccessService projects;
    private final ProjectMemberRepository members;
    private final UserRepository users;
    private final AuditService audit;
    private final ActivityFeedService feed;
    private final Clock clock;

    public CommentService(CommentRepository comments, DeliverableAccess versions, ProjectAccessService projects,
                          ProjectMemberRepository members, UserRepository users, AuditService audit,
                          ActivityFeedService feed, Clock clock) {
        this.comments = comments;
        this.versions = versions;
        this.projects = projects;
        this.members = members;
        this.users = users;
        this.audit = audit;
        this.feed = feed;
        this.clock = clock;
    }

    public List<CommentDocument> list(AuthenticatedUser user, UUID versionId) {
        VersionContext ctx = versions.requireVersion(user, versionId);
        String clientId = ctx.project().getClientId().toString();
        return user.isClientUser()
                ? comments.findByClientIdAndVersionIdAndVisibilityAndDeletedAtIsNullOrderByAnchorTimeMsAscCreatedAtAsc(
                        clientId, versionId.toString(), CommentVisibility.CLIENT)
                : comments.findByClientIdAndVersionIdAndDeletedAtIsNullOrderByAnchorTimeMsAscCreatedAtAsc(clientId,
                        versionId.toString());
    }

    @Transactional
    public CommentDocument create(AuthenticatedUser user, UUID versionId, NewComment input, String idempotencyKey) {
        VersionContext ctx = versions.requireVersion(user, versionId);
        CommentVisibility visibility = input.visibility() == null ? CommentVisibility.CLIENT : input.visibility();
        if (user.isClientUser() && visibility == CommentVisibility.INTERNAL) {
            throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "forbidden",
                    "Notas internas sao exclusivas da equipe");
        }
        if (idempotencyKey != null) {
            Optional<CommentDocument> existing = comments.findByAuthorIdAndIdempotencyKey(user.id().toString(),
                    idempotencyKey);
            if (existing.isPresent()) {
                return sameVersionOrConflict(existing.get(), versionId);
            }
        }
        DeliverableVersion v = ctx.version();
        String body = input.body() == null ? "" : input.body().trim();
        if (body.isEmpty() || body.length() > CommentDocument.MAX_BODY) {
            throw ApiException.badRequest("validation_error",
                    "O comentario deve ter de 1 a " + CommentDocument.MAX_BODY + " caracteres");
        }
        CommentDocument created;
        if (input.parentId() != null) {
            CommentDocument parent = comments.findByIdAndClientIdAndDeletedAtIsNull(input.parentId(),
                            ctx.project().getClientId().toString())
                    .filter(p -> p.getVersionId().equals(versionId.toString()))
                    .filter(p -> !user.isClientUser() || p.getVisibility() == CommentVisibility.CLIENT)
                    .orElseThrow(ApiException::notFound);
            if (parent.getParentId() != null) {
                throw ApiException.unprocessable("thread_depth", "Responda ao comentario original da thread");
            }
            created = parent.reply(user.id(), user.fullName(), body, visibility, clock.instant(), idempotencyKey);
        } else {
            if (v.getReviewStatus() == VersionReviewStatus.APPROVED
                    || v.getReviewStatus() == VersionReviewStatus.SUPERSEDED) {
                throw ApiException.conflict("version_locked",
                        "Esta versao nao recebe novos ajustes (aprovada ou substituida)");
            }
            Anchor anchor = toAnchor(input.anchor(), ctx);
            created = CommentDocument.root(ctx.project().getClientId(), ctx.project().getId(),
                    ctx.deliverable().getId(), v.getId(), user.id(), user.fullName(), body, visibility, anchor,
                    clock.instant(), idempotencyKey);
        }
        try {
            created = comments.save(created);
        } catch (DuplicateKeyException e) {
            // Corrida com a mesma Idempotency-Key: devolve o que ja foi gravado.
            return sameVersionOrConflict(comments.findByAuthorIdAndIdempotencyKey(user.id().toString(),
                    idempotencyKey).orElseThrow(() -> e), versionId);
        }
        boolean visibleToClient = created.getVisibility() == CommentVisibility.CLIENT;
        audit.record(AuditEvent.byUser(user.id(), "comment", UUID.fromString(created.getId()),
                        created.getParentId() == null ? "created" : "replied")
                .withClient(ctx.project().getClientId()).withProject(ctx.project().getId())
                .withAfter(Map.of("versionId", versionId.toString(), "visibility", created.getVisibility().name()))
                .visibleToClientIf(visibleToClient));
        String what = created.getParentId() == null ? "comentou" : "respondeu a um comentario";
        Map<String, Object> data = Map.of("versionId", versionId.toString(), "commentId", created.getId());
        String summary = user.fullName() + " " + what + " em " + ctx.deliverable().getTitle() + " v"
                + v.getVersionNumber();
        if (visibleToClient) {
            feed.publishForClient(ctx.project(), user, "comment_created", summary, data);
        } else {
            feed.publishInternal(ctx.project(), user, "internal_note_created", summary + " (nota interna)", data);
        }
        return created;
    }

    /** Muda o status do pedido de ajuste e, opcionalmente, o responsavel (so equipe). */
    @Transactional
    public CommentDocument changeStatus(AuthenticatedUser user, String commentId, CommentStatus status,
                                        UUID assigneeId) {
        CommentDocument comment = requireVisibleComment(user, commentId);
        if (user.isClientUser()) {
            throw ApiException.forbidden();
        }
        if (!comment.isChangeRequest()) {
            throw ApiException.unprocessable("not_a_change_request",
                    "So o comentario original visivel ao cliente tem status");
        }
        Project project = projects.requireVisible(user, UUID.fromString(comment.getProjectId()));
        CommentStatus before = comment.getStatus();
        String beforeAssignee = comment.getAssigneeId();
        if (assigneeId != null) {
            UserAccount assignee = requireTeamMember(project, assigneeId);
            comment.assign(assignee.getId(), assignee.getFullName());
        } else if (status == CommentStatus.IN_PROGRESS && comment.getAssigneeId() == null) {
            // Quem comeca o ajuste sem indicar responsavel assume o ajuste.
            comment.assign(user.id(), user.fullName());
        }
        if (status != null && status != before) {
            comment.changeStatus(status, user.id(), clock.instant());
        }
        comment = comments.save(comment);
        audit.record(AuditEvent.byUser(user.id(), "comment", UUID.fromString(comment.getId()), "status_changed")
                .withClient(project.getClientId()).withProject(project.getId())
                .withBefore(mapOf("status", before.name(), "assigneeId", beforeAssignee))
                .withAfter(mapOf("status", comment.getStatus().name(), "assigneeId", comment.getAssigneeId()))
                .visibleToClient());
        if (comment.getStatus() != before) {
            feed.publishForClient(project, user, "comment_status_changed",
                    "Ajuste marcado como " + label(comment.getStatus()) + " por " + user.fullName(),
                    Map.of("versionId", comment.getVersionId(), "commentId", comment.getId(),
                            "status", comment.getStatus().name()));
        }
        return comment;
    }

    private CommentDocument requireVisibleComment(AuthenticatedUser user, String commentId) {
        Optional<CommentDocument> found = user.isClientUser()
                ? comments.findByIdAndClientIdAndDeletedAtIsNull(commentId, user.clientId().toString())
                : comments.findById(commentId).filter(c -> c.getDeletedAt() == null);
        CommentDocument comment = found.orElseThrow(ApiException::notFound);
        // Confere o acesso a versao (projeto, cliente e rascunho) antes de qualquer outra regra.
        VersionContext ctx = versions.requireVersion(user, UUID.fromString(comment.getVersionId()));
        if (!ctx.project().getClientId().toString().equals(comment.getClientId())
                || (user.isClientUser() && comment.getVisibility() != CommentVisibility.CLIENT)) {
            throw ApiException.notFound();
        }
        return comment;
    }

    private UserAccount requireTeamMember(Project project, UUID userId) {
        UserAccount assignee = users.findById(userId).filter(UserAccount::isActive)
                .filter(u -> u.getRole() != UserRole.CLIENT)
                .orElseThrow(() -> ApiException.unprocessable("invalid_assignee",
                        "O responsavel deve ser da equipe e ter acesso ao projeto"));
        if (assignee.getRole() == UserRole.STAFF
                && !members.existsById(new ProjectMemberId(project.getId(), assignee.getId()))) {
            throw ApiException.unprocessable("invalid_assignee",
                    "O responsavel deve ser da equipe e ter acesso ao projeto");
        }
        return assignee;
    }

    /**
     * Valida a ancora contra a midia: video aceita NONE ou TIMECODE dentro da duracao (com x/y opcional);
     * imagem aceita NONE, POINT ou REGION com coordenadas de 0 a 1.
     */
    static Anchor toAnchor(AnchorInput in, VersionContext ctx) {
        if (in == null) {
            return Anchor.none();
        }
        Anchor anchor;
        try {
            anchor = new Anchor(in.type(), in.timeMs(), in.timeEndMs(), in.x(), in.y(), in.w(), in.h());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("invalid_anchor", e.getMessage());
        }
        MediaKind kind = ctx.deliverable().getMediaKind();
        switch (anchor.type()) {
            case TIMECODE -> {
                if (kind != MediaKind.VIDEO) {
                    throw ApiException.badRequest("invalid_anchor", "Timecode so vale para video");
                }
                Long duration = ctx.version().getDurationMs();
                long end = anchor.timeEndMs() != null ? anchor.timeEndMs() : anchor.timeMs();
                if (duration != null && end > duration) {
                    throw ApiException.badRequest("invalid_anchor", "O timecode passa da duracao do video");
                }
            }
            case POINT, REGION -> {
                if (kind == MediaKind.VIDEO) {
                    throw ApiException.badRequest("invalid_anchor", "No video, use TIMECODE (com x/y opcional)");
                }
            }
            case NONE -> {
                // comentario geral da versao
            }
        }
        return anchor;
    }

    private static CommentDocument sameVersionOrConflict(CommentDocument existing, UUID versionId) {
        if (!existing.getVersionId().equals(versionId.toString())) {
            throw ApiException.conflict("idempotency_key_reused", "Esta Idempotency-Key ja foi usada em outro pedido");
        }
        return existing;
    }

    private static Map<String, Object> mapOf(String k1, Object v1, String k2, Object v2) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put(k1, v1);
        m.put(k2, v2);
        return m;
    }

    private static String label(CommentStatus s) {
        return switch (s) {
            case OPEN -> "aberto";
            case IN_PROGRESS -> "em andamento";
            case RESOLVED -> "resolvido";
            case WONT_FIX -> "nao sera feito";
        };
    }

    public record AnchorInput(AnchorType type, Long timeMs, Long timeEndMs, Double x, Double y, Double w, Double h) {
    }

    public record NewComment(String body, AnchorInput anchor, CommentVisibility visibility, String parentId) {
    }
}
