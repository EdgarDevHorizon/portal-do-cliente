package br.com.qwerty.portal.stage;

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

/** Etapa de um projeto. client_visible = false marca etapa interna (o cliente nao ve). */
@Entity
@Table(name = "project_stages")
public class ProjectStage {

    @Id
    private UUID id;

    @Column(name = "client_id", nullable = false, updatable = false)
    private UUID clientId;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private int position;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private StageStatus status = StageStatus.PENDING;

    @Column(name = "owner_id")
    private UUID ownerId;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "client_visible", nullable = false)
    private boolean clientVisible = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected ProjectStage() {
    }

    public ProjectStage(UUID clientId, UUID projectId, String name, int position, boolean clientVisible,
                        UUID createdBy) {
        this.id = UUID.randomUUID();
        this.clientId = clientId;
        this.projectId = projectId;
        this.name = name.trim();
        this.position = position;
        this.clientVisible = clientVisible;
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

    public void rename(String newName) {
        this.name = newName.trim();
    }

    public void moveTo(int newPosition) {
        this.position = newPosition;
    }

    /** Ao concluir, registra o horario; ao reabrir, limpa. */
    public void changeStatus(StageStatus newStatus, Instant now) {
        if (newStatus == StageStatus.DONE && status != StageStatus.DONE) {
            completedAt = now;
        } else if (newStatus != StageStatus.DONE) {
            completedAt = null;
        }
        this.status = newStatus;
    }

    public void assignOwner(UUID owner) {
        this.ownerId = owner;
    }

    public void schedule(LocalDate start, LocalDate due) {
        this.startDate = start;
        this.dueDate = due;
    }

    public void setClientVisible(boolean visible) {
        this.clientVisible = visible;
    }

    public void softDelete(Instant now) {
        this.deletedAt = now;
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

    public String getName() {
        return name;
    }

    public int getPosition() {
        return position;
    }

    public StageStatus getStatus() {
        return status;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public boolean isClientVisible() {
        return clientVisible;
    }
}
