package br.com.qwerty.portal.comments;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.qwerty.portal.comments.CommentService.AnchorInput;
import br.com.qwerty.portal.comments.CommentService.NewComment;
import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.shared.web.IdempotencyKeys;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/v1")
public class CommentController {

    private final CommentService service;

    public CommentController(CommentService service) {
        this.service = service;
    }

    /** Lista plana ordenada por tempo; respostas tem parentId. O cliente nunca recebe nota interna. */
    @GetMapping("/versions/{versionId}/comments")
    public List<CommentResponse> list(@AuthenticationPrincipal AuthenticatedUser user,
                                      @PathVariable UUID versionId) {
        return service.list(user, versionId).stream().map(CommentResponse::of).toList();
    }

    /** Comentario novo (com ancora) ou resposta (com parentId). Idempotency-Key opcional, recomendada. */
    @PostMapping("/versions/{versionId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse create(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID versionId,
                                  @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
                                  @Valid @RequestBody CreateCommentRequest r) {
        String key = idempotencyKey == null ? null : IdempotencyKeys.validate(idempotencyKey);
        return CommentResponse.of(service.create(user, versionId,
                new NewComment(r.body(), r.anchor(), r.visibility(), r.parentId()), key));
    }

    @PatchMapping("/comments/{commentId}/status")
    public CommentResponse changeStatus(@AuthenticationPrincipal AuthenticatedUser user,
                                        @PathVariable String commentId,
                                        @Valid @RequestBody ChangeStatusRequest r) {
        return CommentResponse.of(service.changeStatus(user, commentId, r.status(), r.assigneeId()));
    }

    public record CreateCommentRequest(@NotBlank @Size(max = CommentDocument.MAX_BODY) String body,
                                       AnchorInput anchor, CommentVisibility visibility,
                                       @Size(max = 64) String parentId) {
    }

    public record ChangeStatusRequest(@NotNull CommentStatus status, UUID assigneeId) {
    }

    public record CommentResponse(String id, String versionId, String parentId, String authorId, String authorName,
                                  String body, CommentVisibility visibility, Anchor anchor, CommentStatus status,
                                  String assigneeId, String assigneeName, Instant resolvedAt, Instant createdAt) {
        static CommentResponse of(CommentDocument c) {
            return new CommentResponse(c.getId(), c.getVersionId(), c.getParentId(), c.getAuthorId(),
                    c.getAuthorName() == null ? "Usuario" : c.getAuthorName(), c.getBody(), c.getVisibility(),
                    c.getAnchor(), c.getStatus(), c.getAssigneeId(), c.getAssigneeName(), c.getResolvedAt(),
                    c.getCreatedAt());
        }
    }
}
