package br.com.qwerty.portal.storage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.qwerty.portal.shared.error.ApiException;

/**
 * Serve arquivos do disco local por URL assinada (sem Bearer: o player de video e a imagem do app
 * fazem a requisicao direto). Assinatura invalida ou expirada responde 404, como recurso inexistente.
 * Suporta Range (o Spring MVC trata Resource com requisicoes parciais), necessario para video.
 */
@RestController
@RequestMapping(MediaUrlSigner.PATH)
public class MediaController {

    /** So tipos de midia conhecidos: nunca servir HTML ou script na origem da API. */
    static final Set<String> SERVABLE = Set.of("video/mp4", "video/quicktime", "video/webm", "image/png",
            "image/jpeg", "image/webp", "application/pdf");

    private final MediaUrlSigner signer;
    private final LocalDiskStorageProvider storage;

    public MediaController(MediaUrlSigner signer, LocalDiskStorageProvider storage) {
        this.signer = signer;
        this.storage = storage;
    }

    @GetMapping
    public ResponseEntity<Resource> get(@RequestParam("k") String k, @RequestParam("t") String t,
                                        @RequestParam("e") long e, @RequestParam("s") String s) {
        MediaUrlSigner.Verified v = signer.verify(k, t, e, s).orElseThrow(ApiException::notFound);
        if (!SERVABLE.contains(v.contentType())) {
            throw ApiException.notFound();
        }
        Path path;
        try {
            path = storage.resolve(v.storageKey());
        } catch (IllegalArgumentException ex) {
            throw ApiException.notFound();
        }
        if (!Files.isRegularFile(path)) {
            throw ApiException.notFound();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(v.contentType()))
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .body(new FileSystemResource(path));
    }
}
