package br.com.qwerty.portal.deliverable;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** Item logico entregue ao cliente (ex.: "Video institucional 60s"). Cada arquivo e uma versao. */
@Entity
@Table(name = "deliverables")
public class Deliverable {

    @Id
    private UUID id;

    @Column(name = "client_id", nullable = false, updatable = false)
    private UUID clientId;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "stage_id")
    private UUID stageId;

    @Column(nullable = false)
    private String title;

    private String description;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "media_kind", nullable = false, updatable = false)
    private MediaKind mediaKind;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "review_status", nullable = false)
    private DeliverableReviewStatus reviewStatus = DeliverableReviewStatus.AWAITING_UPLOAD;

    /** Ultima versao publicada (o que o cliente revisa). */
    @Column(name = "current_version_id")
    private UUID currentVersionId;

    @Column(name = "approved_version_id")
    private UUID approvedVersionId;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Deliverable() {
    }

    public Deliverable(UUID clientId, UUID projectId, UUID stageId, String title, String description,
                       MediaKind mediaKind, LocalDate dueDate, UUID createdBy) {
        this.id = UUID.randomUUID();
        this.clientId = clientId;
        this.projectId = projectId;
        this.stageId = stageId;
        this.title = title.trim();
        this.description = description;
        this.mediaKind = mediaKind;
        this.dueDate = dueDate;
        this.createdBy = createdBy;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    /** Nova versao publicada: vira a atual e volta para revisao. */
    public void publish(UUID versionId) {
        this.currentVersionId = versionId;
        this.reviewStatus = DeliverableReviewStatus.IN_REVIEW;
    }

    public void approve(UUID versionId) {
        this.approvedVersionId = versionId;
        this.reviewStatus = DeliverableReviewStatus.APPROVED;
    }

    public void requestChanges() {
        this.reviewStatus = DeliverableReviewStatus.CHANGES_REQUESTED;
    }

    public UUID getId() {
        return id;
    }

    public UUID getClientId() {
        return clientId;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public UUID getStageId() {
        return stageId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public MediaKind getMediaKind() {
        return mediaKind;
    }

    public DeliverableReviewStatus getReviewStatus() {
        return reviewStatus;
    }

    public UUID getCurrentVersionId() {
        return currentVersionId;
    }

    public UUID getApprovedVersionId() {
        return approvedVersionId;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
