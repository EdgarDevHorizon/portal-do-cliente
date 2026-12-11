package br.com.qwerty.portal.comments;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Comentario ancorado (MongoDB). Ids do PostgreSQL sao guardados como texto; o id do proprio
 * comentario e um UUID (assim ele entra no audit_log, cuja coluna entity_id e uuid).
 * clientId e projectId sao obrigatorios e toda consulta filtra por eles.
 * parentId != null indica resposta (thread de 1 nivel); respostas nao tem status.
 * Nota interna (INTERNAL) e da equipe: nao tem status e o cliente nunca a recebe.
 */
@Document("comments")
@CompoundIndex(name = "timeline", def = "{'clientId': 1, 'versionId': 1, 'anchor.timeMs': 1}")
@CompoundIndex(name = "change_requests", def = "{'clientId': 1, 'projectId': 1, 'status': 1}")
@CompoundIndex(name = "thread", def = "{'clientId': 1, 'parentId': 1}")
public class CommentDocument {

    public static final int MAX_BODY = 5000;

    @Id
    private String id;
    private String clientId;
    private String projectId;
    private String deliverableId;
    private String versionId;
    private String parentId;
    private String authorId;
    private String authorName;
    private String body;
    private CommentVisibility visibility;
    private Anchor anchor;
    private CommentStatus status;
    private String assigneeId;
    private String assigneeName;
    private String resolvedBy;
    private Instant resolvedAt;
    private String idempotencyKey;
    private Instant createdAt;
    private Instant editedAt;
    private Instant deletedAt;

    protected CommentDocument() {
    }

    private CommentDocument(UUID clientId, UUID projectId, UUID deliverableId, UUID versionId, String parentId,
                            UUID authorId, String authorName, String body, CommentVisibility visibility,
                            Anchor anchor, CommentStatus status, Instant createdAt, String idempotencyKey) {
        if (body == null || body.isBlank() || body.length() > MAX_BODY) {
            throw new IllegalArgumentException("O texto do comentario deve ter de 1 a " + MAX_BODY + " caracteres");
        }
        if (visibility == null || anchor == null) {
            throw new IllegalArgumentException("Visibilidade e ancora sao obrigatorias");
        }
        this.id = UUID.randomUUID().toString();
        this.clientId = clientId.toString();
        this.projectId = projectId.toString();
        this.deliverableId = deliverableId.toString();
        this.versionId = versionId.toString();
        this.parentId = parentId;
        this.authorId = authorId.toString();
        this.authorName = authorName;
        this.body = body;
        this.visibility = visibility;
        this.anchor = anchor;
        this.status = status;
        this.createdAt = createdAt;
        this.idempotencyKey = idempotencyKey;
    }

    /** Novo comentario raiz. Visivel ao cliente = pedido de ajuste (OPEN); nota interna nao tem status. */
    public static CommentDocument root(UUID clientId, UUID projectId, UUID deliverableId, UUID versionId,
                                       UUID authorId, String body, CommentVisibility visibility, Anchor anchor,
                                       Instant now) {
        return root(clientId, projectId, deliverableId, versionId, authorId, null, body, visibility, anchor, now,
                null);
    }

    public static CommentDocument root(UUID clientId, UUID projectId, UUID deliverableId, UUID versionId,
                                       UUID authorId, String authorName, String body, CommentVisibility visibility,
                                       Anchor anchor, Instant now, String idempotencyKey) {
        CommentStatus initial = visibility == CommentVisibility.CLIENT ? CommentStatus.OPEN : null;
        return new CommentDocument(clientId, projectId, deliverableId, versionId, null, authorId, authorName, body,
                visibility, anchor, initial, now, idempotencyKey);
    }

    /** Resposta numa thread: herda tenant, versao e ancora do comentario raiz. */
    public CommentDocument reply(UUID authorId, String replyBody, CommentVisibility replyVisibility, Instant now) {
        return reply(authorId, null, replyBody, replyVisibility, now, null);
    }

    public CommentDocument reply(UUID authorId, String authorName, String replyBody,
                                 CommentVisibility replyVisibility, Instant now, String idempotencyKey) {
        if (parentId != null) {
            throw new IllegalArgumentException("Threads tem um nivel so");
        }
        // Resposta a uma nota interna continua interna.
        CommentVisibility effective = visibility == CommentVisibility.INTERNAL ? CommentVisibility.INTERNAL
                : replyVisibility;
        return new CommentDocument(UUID.fromString(clientId), UUID.fromString(projectId),
                UUID.fromString(deliverableId), UUID.fromString(versionId), id, authorId, authorName, replyBody,
                effective, anchor, null, now, idempotencyKey);
    }

    /** So pedidos de ajuste (raiz visivel ao cliente) tem status. */
    public boolean isChangeRequest() {
        return parentId == null && status != null;
    }

    public void changeStatus(CommentStatus newStatus, UUID actorId, Instant now) {
        if (!isChangeRequest()) {
            throw new IllegalStateException("So pedidos de ajuste tem status");
        }
        if (newStatus == CommentStatus.RESOLVED || newStatus == CommentStatus.WONT_FIX) {
            resolvedBy = actorId.toString();
            resolvedAt = now;
        } else {
            resolvedBy = null;
            resolvedAt = null;
        }
        this.status = newStatus;
    }

    public void assign(UUID assignee, String name) {
        this.assigneeId = assignee == null ? null : assignee.toString();
        this.assigneeName = assignee == null ? null : name;
    }

    public String getId() {
        return id;
    }

    public String getClientId() {
        return clientId;
    }

    public String getProjectId() {
        return projectId;
    }

    public String getDeliverableId() {
        return deliverableId;
    }

    public String getVersionId() {
        return versionId;
    }

    public String getParentId() {
        return parentId;
    }

    public String getAuthorId() {
        return authorId;
    }

    public String getAuthorName() {
        return authorName;
    }

    public String getBody() {
        return body;
    }

    public CommentVisibility getVisibility() {
        return visibility;
    }

    public Anchor getAnchor() {
        return anchor;
    }

    public CommentStatus getStatus() {
        return status;
    }

    public String getAssigneeId() {
        return assigneeId;
    }

    public String getAssigneeName() {
        return assigneeName;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}
