package br.com.qwerty.portal.rating;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Avaliacao do app por um usuario (uma por usuario; avaliar de novo substitui). */
@Entity
@Table(name = "app_ratings")
public class AppRating {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "client_id")
    private UUID clientId;

    @Column(nullable = false)
    private short score;

    @Column
    private String comment;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected AppRating() {
    }

    public AppRating(UUID userId, UUID clientId, Instant now) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.clientId = clientId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(int score, String comment, UUID clientId, Instant now) {
        this.score = (short) score;
        this.comment = comment;
        this.clientId = clientId;
        this.updatedAt = now;
    }

    public UUID id() { return id; }
    public UUID userId() { return userId; }
    public int score() { return score; }
    public String comment() { return comment; }
    public Instant updatedAt() { return updatedAt; }
}
