package br.com.qwerty.portal.invitation;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    Optional<Invitation> findByTokenHash(String tokenHash);

    /** Marca o convite como usado de forma atomica: so um aceite concorrente vence. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Invitation i set i.acceptedAt = :now
            where i.id = :id and i.acceptedAt is null and i.expiresAt > :now
            """)
    int markAccepted(@Param("id") UUID id, @Param("now") Instant now);
}
