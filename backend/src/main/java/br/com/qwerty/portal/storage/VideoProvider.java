package br.com.qwerty.portal.storage;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;

/**
 * Hospedagem e reproducao de video. Implementacoes: "local" (arquivo servido pela API, para dev)
 * e "cloudflare-stream" (esqueleto, ligado por VIDEO_PROVIDER=cloudflare-stream).
 */
public interface VideoProvider {

    String name();

    VideoUpload upload(String key, InputStream content, String contentType) throws IOException;

    /** URL de reproducao assinada e de vida curta. */
    SignedUrl playbackUrl(String storageKey, String streamUid, String contentType, Duration ttl);

    /**
     * Resultado do upload. READY quando ja pode ser publicado; PROCESSING quando o provedor
     * ainda vai transcodificar (o webhook do provedor atualiza depois).
     */
    record VideoUpload(String storageKey, String streamUid, long sizeBytes, String sha256, boolean ready) {
    }
}
