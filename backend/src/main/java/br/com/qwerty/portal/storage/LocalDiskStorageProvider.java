package br.com.qwerty.portal.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Arquivos em disco local, servidos pela propria API por URL assinada (MediaController).
 * Pensado para desenvolvimento e para um servidor unico; em producao com varias instancias,
 * troque por um storage de objetos atras da mesma interface.
 */
@Component
public class LocalDiskStorageProvider implements StorageProvider {

    private static final Logger log = LoggerFactory.getLogger(LocalDiskStorageProvider.class);
    /** Chaves geradas pelo servidor: segmentos simples, sem "..", sem barra invertida. */
    private static final Pattern SAFE_KEY = Pattern.compile("[A-Za-z0-9._-]+(/[A-Za-z0-9._-]+)*");

    private final Path root;
    private final MediaUrlSigner signer;

    public LocalDiskStorageProvider(StorageProperties properties, MediaUrlSigner signer) {
        this.root = Path.of(properties.localRoot()).toAbsolutePath().normalize();
        this.signer = signer;
    }

    @Override
    public String name() {
        return "local";
    }

    @Override
    public StoredObject put(String key, InputStream content) throws IOException {
        Path target = resolve(key);
        Files.createDirectories(target.getParent());
        Path tmp = Files.createTempFile(target.getParent(), ".upload-", ".part");
        try {
            HashingInputStream hashing = new HashingInputStream(content);
            try (OutputStream out = Files.newOutputStream(tmp)) {
                hashing.transferTo(out);
            }
            // Sem REPLACE_EXISTING: uma versao gravada nunca e substituida.
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
            return new StoredObject(key, hashing.count(), hashing.sha256Hex());
        } catch (FileAlreadyExistsException e) {
            throw new IOException("Arquivo ja existe para esta chave", e);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    @Override
    public SignedUrl signedUrl(String key, String contentType, Duration ttl) {
        resolve(key);
        return signer.sign(key, contentType, ttl);
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            log.warn("Nao foi possivel apagar o arquivo orfao {}", key, e);
        }
    }

    /** Caminho no disco de uma chave valida, sempre dentro da raiz. */
    public Path resolve(String key) {
        if (key == null || !SAFE_KEY.matcher(key).matches() || key.contains("..")) {
            throw new IllegalArgumentException("Chave de armazenamento invalida");
        }
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("Chave fora da raiz de armazenamento");
        }
        return path;
    }
}
