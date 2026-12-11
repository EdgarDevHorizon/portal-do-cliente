package br.com.qwerty.portal.invitation;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import br.com.qwerty.portal.identity.Emails;
import br.com.qwerty.portal.identity.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "invitations")
public class Invitation {

    @Id
    private UUID id;

    @Column(name = "client_id", updatable = false)
    private UUID clientId;

    @Column(nullable = false, updatable = false)
    private String email;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, updatable = false)
    private UserRole role;

    @Column(name = "token_hash", nullable = false, updatable = false)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "invited_by", updatable = false)
    private UUID invitedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Projeto em que a pessoa entra ao aceitar (so convite de cliente; opcional). */
    @Column(name = "project_id", updatable = false)
    private UUID projectId;

    @Column(name = "is_approver", nullable = false, updatable = false)
    private boolean approver;

    protected Invitation() {
    }

    Invitation(UUID clientId, String email, UserRole role, String tokenHash, Instant expiresAt, UUID invitedBy) {
        if ((role == UserRole.CLIENT) != (clientId != null)) {
            throw new IllegalArgumentException("Convite de cliente exige clientId; convite de equipe nao pode ter");
        }
        this.id = UUID.randomUUID();
        this.clientId = clientId;
        this.email = Emails.normalize(email);
        this.role = role;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.invitedBy = invitedBy;
    }

    /** Convite de cliente ja ligado a um projeto do mesmo cliente. */
    Invitation(UUID clientId, String email, String tokenHash, Instant expiresAt, UUID invitedBy, UUID projectId,
               boolean approver) {
        this(clientId, email, UserRole.CLIENT, tokenHash, expiresAt, invitedBy);
        if (approver && projectId == null) {
            throw new IllegalArgumentException("Aprovador exige projeto");
        }
        this.projectId = projectId;
        this.approver = approver;
    }

    public UUID getInvitedBy() {
        return invitedBy;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public boolean isApprover() {
        return approver;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public boolean isUsableAt(Instant now) {
        return acceptedAt == null && now.isBefore(expiresAt);
    }

    public UUID getId() {
        return id;
    }

    public UUID getClientId() {
        return clientId;
    }

    public String getEmail() {
        return email;
    }

    public UserRole getRole() {
        return role;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getAcceptedAt() {
        return acceptedAt;
    }
}
