package br.com.qwerty.portal.deliverable;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/**
 * Versao de um entregavel. O arquivo e imutavel: para corrigir, sobe-se uma nova versao.
 * Enquanto DRAFT, so a equipe ve. O sha256 e calculado pelo servidor no upload.
 */
@Entity
@Table(name = "deliverable_versions")
public class DeliverableVersion {

    @Id
    private UUID id;

    @Column(name = "client_id", nullable = false, updatable = false)
    private UUID clientId;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "deliverable_id", nullable = false, updatable = false)
    private UUID deliverableId;

    @Column(name = "version_number", nullable = false, updatable = false)
    private int versionNumber;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "processing_status", nullable = false)
    private ProcessingStatus processingStatus;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "review_status", nullable = false)
    private VersionReviewStatus reviewStatus = VersionReviewStatus.DRAFT;

    @Column(name = "storage_provider", nullable = false, updatable = false)
    private String storageProvider;

    @Column(name = "storage_key", updatable = false)
    private String storageKey;

    @Column(name = "stream_uid", updatable = false)
    private String streamUid;

    @Column(name = "original_filename", nullable = false, updatable = false)
    private String originalFilename;

    @Column(name = "mime_type", nullable = false, updatable = false)
    private String mimeType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;

    @Column(nullable = false, updatable = false)
    private String sha256;

    @Column(name = "duration_ms")
    private Long durationMs;

    private Double fps;

    private Integer width;

    private Integer height;

    @Column(name = "change_notes")
    private String changeNotes;

    @Column(name = "uploaded_by", nullable = false, updatable = false)
    private UUID uploadedBy;

    @Column(name = "published_by")
    private UUID publishedBy;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected DeliverableVersion() {
    }

    public DeliverableVersion(UUID id, Deliverable deliverable, int versionNumber, ProcessingStatus processingStatus,
                              String storageProvider, String storageKey, String streamUid, String originalFilename,
                              String mimeType, long sizeBytes, String sha256, Media media, String changeNotes,
                              UUID uploadedBy) {
        this.id = id;
        this.clientId = deliverable.getClientId();
        this.projectId = deliverable.getProjectId();
        this.deliverableId = deliverable.getId();
        this.versionNumber = versionNumber;
        this.processingStatus = processingStatus;
        this.storageProvider = storageProvider;
        this.storageKey = storageKey;
        this.streamUid = streamUid;
        this.originalFilename = originalFilename;
        this.mimeType = mimeType;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
        this.durationMs = media.durationMs();
        this.fps = media.fps();
        this.width = media.width();
        this.height = media.height();
        this.changeNotes = changeNotes;
        this.uploadedBy = uploadedBy;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public void publish(UUID by, Instant now) {
        this.reviewStatus = VersionReviewStatus.IN_REVIEW;
        this.publishedBy = by;
        this.publishedAt = now;
    }

    public void supersede() {
        this.reviewStatus = VersionReviewStatus.SUPERSEDED;
    }

    public void markApproved() {
        this.reviewStatus = VersionReviewStatus.APPROVED;
    }

    public void markChangesRequested() {
        this.reviewStatus = VersionReviewStatus.CHANGES_REQUESTED;
    }

    public boolean isDraft() {
        return reviewStatus == VersionReviewStatus.DRAFT;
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

    public UUID getDeliverableId() {
        return deliverableId;
    }

    public int getVersionNumber() {
        return versionNumber;
    }

    public ProcessingStatus getProcessingStatus() {
        return processingStatus;
    }

    public VersionReviewStatus getReviewStatus() {
        return reviewStatus;
    }

    public String getStorageProvider() {
        return storageProvider;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getStreamUid() {
        return streamUid;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public String getMimeType() {
        return mimeType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getSha256() {
        return sha256;
    }

    public Long getDurationMs() {
        return durationMs;
    }

    public Double getFps() {
        return fps;
    }

    public Integer getWidth() {
        return width;
    }

    public Integer getHeight() {
        return height;
    }

    public String getChangeNotes() {
        return changeNotes;
    }

    public UUID getUploadedBy() {
        return uploadedBy;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /** Metadados da midia usados para timecode (duracao, fps) e coordenadas (dimensoes). */
    public record Media(Long durationMs, Double fps, Integer width, Integer height) {
    }
}
