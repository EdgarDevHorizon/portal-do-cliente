package br.com.qwerty.portal.storage;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Video guardado como arquivo comum e reproduzido por URL assinada da API (MP4 progressivo, sem HLS). */
@Component
@ConditionalOnProperty(name = "portal.video.provider", havingValue = "local", matchIfMissing = true)
public class LocalVideoProvider implements VideoProvider {

    private final StorageProvider storage;

    public LocalVideoProvider(StorageProvider storage) {
        this.storage = storage;
    }

    @Override
    public String name() {
        return "local";
    }

    @Override
    public VideoUpload upload(String key, InputStream content, String contentType) throws IOException {
        StoredObject stored = storage.put(key, content);
        return new VideoUpload(stored.key(), null, stored.sizeBytes(), stored.sha256(), true);
    }

    @Override
    public SignedUrl playbackUrl(String storageKey, String streamUid, String contentType, Duration ttl) {
        return storage.signedUrl(storageKey, contentType, ttl);
    }
}
