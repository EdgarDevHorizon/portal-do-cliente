package br.com.qwerty.portal.rating;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AppRatingRepository extends JpaRepository<AppRating, UUID> {

    Optional<AppRating> findByUserId(UUID userId);
}
