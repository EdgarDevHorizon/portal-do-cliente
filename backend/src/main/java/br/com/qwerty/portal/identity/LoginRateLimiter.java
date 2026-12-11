package br.com.qwerty.portal.identity;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import br.com.qwerty.portal.shared.error.RateLimitedException;

/**
 * Limite de tentativas de login em memoria, por IP e por e-mail (janela fixa).
 * Conta toda tentativa; um login bem-sucedido zera o contador do e-mail.
 * Em memoria basta para uma instancia; com varias instancias, mover para Redis ou para o banco.
 */
@Component
public class LoginRateLimiter {

    private static final int SWEEP_EVERY = 1_000;

    private final Limits limits;
    private final Clock clock;
    private final Map<String, Window> byIp = new ConcurrentHashMap<>();
    private final Map<String, Window> byEmail = new ConcurrentHashMap<>();
    private final AtomicInteger calls = new AtomicInteger();

    public LoginRateLimiter(Limits limits, Clock clock) {
        this.limits = limits;
        this.clock = clock;
    }

    /** Registra a tentativa; lanca 429 se o IP ou o e-mail passou do limite. */
    public void acquire(String ip, String normalizedEmail) {
        long now = clock.millis();
        if (calls.incrementAndGet() % SWEEP_EVERY == 0) {
            sweep(now);
        }
        long window = limits.window().toMillis();
        long ipWait = hit(byIp, ip == null ? "desconhecido" : ip, limits.perIp(), window, now);
        long emailWait = hit(byEmail, normalizedEmail == null ? "" : normalizedEmail, limits.perEmail(), window, now);
        long wait = Math.max(ipWait, emailWait);
        if (wait > 0) {
            throw new RateLimitedException((wait + 999) / 1000);
        }
    }

    public void succeeded(String normalizedEmail) {
        if (normalizedEmail != null) {
            byEmail.remove(normalizedEmail);
        }
    }

    /** Devolve 0 se a tentativa cabe na janela, ou quantos ms faltam para a janela reabrir. */
    private static long hit(Map<String, Window> map, String key, int max, long windowMs, long now) {
        Window w = map.compute(key, (k, current) -> current == null || now >= current.start + windowMs
                ? new Window(now, 1) : new Window(current.start, current.count + 1));
        return w.count > max ? w.start + windowMs - now : 0;
    }

    private void sweep(long now) {
        long window = limits.window().toMillis();
        byIp.values().removeIf(w -> now >= w.start + window);
        byEmail.values().removeIf(w -> now >= w.start + window);
    }

    private record Window(long start, int count) {
    }

    /** portal.security.login-rate-limit: tentativas por janela, por IP e por e-mail. */
    @ConfigurationProperties("portal.security.login-rate-limit")
    public record Limits(int perIp, int perEmail, Duration window) {

        public Limits {
            if (perIp <= 0) {
                perIp = 30;
            }
            if (perEmail <= 0) {
                perEmail = 10;
            }
            if (window == null) {
                window = Duration.ofMinutes(15);
            }
        }
    }
}
