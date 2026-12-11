package br.com.qwerty.portal.storage;

import java.time.Instant;

/** Link temporario de download, entregue so depois da checagem de permissao. */
public record DownloadLink(String url, Instant expiresAt, String filename) {

    public static DownloadLink of(SignedUrl signed, String filename) {
        return new DownloadLink(signed.url(), signed.expiresAt(), filename);
    }
}
