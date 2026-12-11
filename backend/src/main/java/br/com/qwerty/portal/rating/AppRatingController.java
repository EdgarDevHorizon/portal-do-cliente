package br.com.qwerty.portal.rating;

import java.time.Clock;
import java.time.Instant;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.shared.error.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Avaliacao do app pelo proprio usuario (qualquer papel). Cada usuario ve e altera so a sua.
 * O agregado (media, distribuicao, comentarios) so aparece no painel do admin (/admin/metrics).
 */
@RestController
@RequestMapping("/api/v1/app-rating")
public class AppRatingController {

    private final AppRatingRepository ratings;
    private final Clock clock;

    public AppRatingController(AppRatingRepository ratings, Clock clock) {
        this.ratings = ratings;
        this.clock = clock;
    }

    /** Avaliacao do usuario; score null quando ainda nao avaliou. */
    @GetMapping
    @Transactional(readOnly = true)
    public MyRating mine(@AuthenticationPrincipal AuthenticatedUser user) {
        return ratings.findByUserId(user.id())
                .map(r -> new MyRating(r.score(), r.comment(), r.updatedAt()))
                .orElse(new MyRating(null, null, null));
    }

    @PutMapping
    @Transactional
    public MyRating rate(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody RateRequest r) {
        Instant now = clock.instant();
        String comment = r.comment() == null || r.comment().isBlank() ? null : r.comment().strip();
        AppRating rating = ratings.findByUserId(user.id()).orElseGet(() -> new AppRating(user.id(), user.clientId(), now));
        rating.update(r.score(), comment, user.clientId(), now);
        try {
            ratings.saveAndFlush(rating);
        } catch (DataIntegrityViolationException e) {
            // Dois envios simultaneos do mesmo usuario: o segundo pede para tentar de novo.
            throw ApiException.conflict("conflict", "Avaliacao enviada ao mesmo tempo em outro aparelho; tente de novo");
        }
        return new MyRating(rating.score(), rating.comment(), rating.updatedAt());
    }

    public record RateRequest(@NotNull @Min(1) @Max(5) Integer score, @Size(max = 1000) String comment) {
    }

    public record MyRating(Integer score, String comment, Instant updatedAt) {
    }
}
