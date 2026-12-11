package br.com.qwerty.portal.ai;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import br.com.qwerty.portal.shared.error.RateLimitedException;

/**
 * Limite de chamadas a IA por usuario, em memoria (janela fixa). Protege o custo do provedor.
 * Com varias instancias da API, mover para Redis.
 */
@Component
public class AiRateLimiter {

    private final AiProperties properties;
    private final Clock clock;
    private final Map<UUID, Window> windows = new ConcurrentHashMap<>();

    public AiRateLimiter(AiProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /** Conta uma chamada; lanca 429 rate_limited se o usuario passou do limite da janela. */
    public void acquire(UUID userId) {
        long now = clock.millis();
        long windowMs = properties.rateLimit().window().toMillis();
        int max = properties.rateLimit().perUser();
        if (windows.size() > 10_000) {
            windows.values().removeIf(w -> now >= w.start + windowMs);
        }
        Window w = windows.compute(userId, (k, cur) -> cur == null || now >= cur.start + windowMs
                ? new Window(now, 1) : new Window(cur.start, cur.count + 1));
        if (w.count > max) {
            throw new RateLimitedException((w.start + windowMs - now + 999) / 1000);
        }
    }

    private record Window(long start, int count) {
    }
}
