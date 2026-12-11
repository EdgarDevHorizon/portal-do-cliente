package br.com.qwerty.portal.shared.error;

import org.springframework.http.HttpStatus;

/** 429 com o header Retry-After. */
public class RateLimitedException extends ApiException {

    private final long retryAfterSeconds;

    public RateLimitedException(long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS, "rate_limited", "Muitas tentativas. Tente novamente mais tarde");
        this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
        with("retryAfterSeconds", this.retryAfterSeconds);
    }

    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
