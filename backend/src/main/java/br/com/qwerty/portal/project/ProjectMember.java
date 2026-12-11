package br.com.qwerty.portal.project;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.identity.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/**
 * Vinculo usuario-projeto. clientId e o cliente do projeto; userClientId e o cliente do usuario
 * (null para a equipe). As FKs compostas no banco impedem vincular usuario de outro cliente.
 */
@Entity
@Table(name = "project_members")
@IdClass(ProjectMemberId.class)
public class ProjectMember {

    @Id
    @Column(name = "project_id")
    private UUID projectId;

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "client_id", nullable = false, updatable = false)
    private UUID clientId;

    @Column(name = "user_client_id", updatable = false)
    private UUID userClientId;

    /** Papel do usuario, conferido no banco por FK (user_id, user_role) -> users (id, role). */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "user_role", nullable = false, updatable = false)
    private UserRole userRole;

    @Column(name = "is_approver", nullable = false)
    private boolean approver;

    @Column(name = "added_by")
    private UUID addedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ProjectMember() {
    }

    public ProjectMember(Project project, UserAccount user, boolean approver, UUID addedBy) {
        this.projectId = project.getId();
        this.clientId = project.getClientId();
        this.userId = user.getId();
        this.userClientId = user.getClientId();
        this.userRole = user.getRole();
        this.approver = approver;
        this.addedBy = addedBy;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public void setApprover(boolean approver) {
        this.approver = approver;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getClientId() {
        return clientId;
    }

    public boolean isApprover() {
        return approver;
    }
}
