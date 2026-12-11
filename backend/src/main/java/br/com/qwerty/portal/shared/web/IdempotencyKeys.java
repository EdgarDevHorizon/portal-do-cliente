package br.com.qwerty.portal.shared.web;

import java.util.regex.Pattern;

import br.com.qwerty.portal.shared.error.ApiException;

/** Validacao do header Idempotency-Key (o app envia um UUID v4). */
public final class IdempotencyKeys {

    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9_-]{8,100}");

    private IdempotencyKeys() {
    }

    public static String validate(String key) {
        if (key == null || key.isBlank()) {
            throw ApiException.badRequest("idempotency_key_required", "Envie o header Idempotency-Key");
        }
        String trimmed = key.trim();
        if (!VALID.matcher(trimmed).matches()) {
            throw ApiException.badRequest("validation_error", "Idempotency-Key invalida");
        }
        return trimmed;
    }
}
