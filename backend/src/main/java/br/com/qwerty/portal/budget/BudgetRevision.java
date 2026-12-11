package br.com.qwerty.portal.budget;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.hibernate.annotations.Immutable;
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
 * Revisao do orcamento de um projeto. Imutavel: toda mudanca grava uma nova revisao
 * (no PostgreSQL a tabela e append-only). O orcamento vigente e a revisao de maior numero.
 */
@Entity
@Immutable
@Table(name = "project_budget_revisions")
public class BudgetRevision {

    @Id
    private UUID id;

    @Column(name = "client_id", nullable = false, updatable = false)
    private UUID clientId;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(nullable = false, updatable = false)
    private int revision;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, updatable = false)
    private BudgetRevisionKind kind;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, updatable = false)
    private BudgetStatus status;

    @Column(name = "amount_cents", nullable = false, updatable = false)
    private long amountCents;

    @Column(nullable = false, updatable = false)
    private String currency = "BRL";

    @Column(nullable = false, updatable = false)
    private String description;

    @Column(name = "approved_on", updatable = false)
    private LocalDate approvedOn;

    @Column(updatable = false)
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    protected BudgetRevision() {
    }

    BudgetRevision(UUID clientId, UUID projectId, int revision, BudgetRevisionKind kind, BudgetStatus status,
                   long amountCents, String description, LocalDate approvedOn, String note, UUID createdBy) {
        if (amountCents <= 0) {
            throw new IllegalArgumentException("Valor deve ser positivo");
        }
        if (status == BudgetStatus.APROVADO && approvedOn == null) {
            throw new IllegalArgumentException("Orcamento aprovado precisa da data de aprovacao");
        }
        this.id = UUID.randomUUID();
        this.clientId = clientId;
        this.projectId = projectId;
        this.revision = revision;
        this.kind = kind;
        this.status = status;
        this.amountCents = amountCents;
        this.description = description.trim();
        this.approvedOn = status == BudgetStatus.APROVADO ? approvedOn : null;
        this.note = note;
        this.createdBy = createdBy;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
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

    public int getRevision() {
        return revision;
    }

    public BudgetRevisionKind getKind() {
        return kind;
    }

    public BudgetStatus getStatus() {
        return status;
    }

    public boolean isApproved() {
        return status == BudgetStatus.APROVADO;
    }

    public long getAmountCents() {
        return amountCents;
    }

    public String getCurrency() {
        return currency;
    }

    public String getDescription() {
        return description;
    }

    public LocalDate getApprovedOn() {
        return approvedOn;
    }

    public String getNote() {
        return note;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
