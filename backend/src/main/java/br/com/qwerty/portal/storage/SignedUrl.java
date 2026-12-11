package br.com.qwerty.portal.storage;

import java.time.Instant;

/** URL de acesso temporario, gerada pelo servidor so depois da checagem de permissao. */
public record SignedUrl(String url, Instant expiresAt) {
}
