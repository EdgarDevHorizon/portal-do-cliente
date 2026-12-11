package br.com.qwerty.portal.identity;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import br.com.qwerty.portal.security.AuthenticatedUser;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class UserAccount {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String email;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private UserRole role;

    @Column(name = "client_id")
    private UUID clientId;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserAccount() {
    }

    private UserAccount(String email, String fullName, String passwordHash, UserRole role, UUID clientId) {
        if ((role == UserRole.CLIENT) != (clientId != null)) {
            throw new IllegalArgumentException("Usuario do cliente exige clientId; equipe QWERTY nao pode ter");
        }
        this.id = UUID.randomUUID();
        this.email = Emails.normalize(email);
        this.fullName = fullName.trim();
        this.passwordHash = passwordHash;
        this.role = role;
        this.clientId = clientId;
    }

    public static UserAccount staff(String email, String fullName, String passwordHash, UserRole role) {
        if (role == UserRole.CLIENT) {
            throw new IllegalArgumentException("Use clientUser para usuarios do cliente");
        }
        return new UserAccount(email, fullName, passwordHash, role, null);
    }

    public static UserAccount clientUser(String email, String fullName, String passwordHash, UUID clientId) {
        return new UserAccount(email, fullName, passwordHash, UserRole.CLIENT, clientId);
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

    public void registerLogin(Instant when) {
        this.lastLoginAt = when;
    }

    /** Troca a senha (recebe o hash ja calculado). */
    public void changePasswordHash(String newHash) {
        this.passwordHash = newHash;
    }

    public void deactivate() {
        this.active = false;
    }

    public AuthenticatedUser toAuthenticatedUser() {
        return new AuthenticatedUser(id, email, fullName, role, clientId);
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public UserRole getRole() {
        return role;
    }

    public UUID getClientId() {
        return clientId;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }
}
