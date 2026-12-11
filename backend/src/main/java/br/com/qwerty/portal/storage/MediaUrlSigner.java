package br.com.qwerty.portal.storage;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.util.UriComponentsBuilder;

import br.com.qwerty.portal.security.JwtProperties;

/**
 * Assina e confere URLs de midia servidas pela propria API (/api/v1/media).
 * A assinatura HMAC-SHA256 cobre a chave do arquivo, o tipo de conteudo e a expiracao.
 * A chave HMAC e derivada (dominio separado) para nunca ser a mesma usada no JWT.
 */
@Component
public class MediaUrlSigner {

    static final String PATH = "/api/v1/media";
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64D = Base64.getUrlDecoder();

    private final byte[] key;
    private final String publicBaseUrl;
    private final Clock clock;

    public MediaUrlSigner(StorageProperties properties, JwtProperties jwt, Clock clock) {
        String secret = properties.signingSecret() == null || properties.signingSecret().isBlank()
                ? jwt.secret() : properties.signingSecret();
        this.key = hmac(secret.getBytes(StandardCharsets.UTF_8), "portal-media-url-v1".getBytes(StandardCharsets.UTF_8));
        this.publicBaseUrl = properties.publicBaseUrl();
        this.clock = clock;
    }

    public SignedUrl sign(String storageKey, String contentType, Duration ttl) {
        Instant expiresAt = clock.instant().plus(ttl);
        long exp = expiresAt.getEpochSecond();
        String k = B64.encodeToString(storageKey.getBytes(StandardCharsets.UTF_8));
        String t = B64.encodeToString(contentType.getBytes(StandardCharsets.UTF_8));
        String s = signature(k, t, exp);
        UriComponentsBuilder base = publicBaseUrl == null || publicBaseUrl.isBlank()
                ? ServletUriComponentsBuilder.fromCurrentContextPath()
                : UriComponentsBuilder.fromUriString(publicBaseUrl);
        String url = base.path(PATH).queryParam("k", k).queryParam("t", t).queryParam("e", exp)
                .queryParam("s", s).build().toUriString();
        return new SignedUrl(url, expiresAt);
    }

    /** Devolve a chave e o tipo se a assinatura confere e a URL nao expirou. */
    public Optional<Verified> verify(String k, String t, long exp, String s) {
        if (k == null || t == null || s == null || exp < clock.instant().getEpochSecond()) {
            return Optional.empty();
        }
        byte[] expected = signature(k, t, exp).getBytes(StandardCharsets.US_ASCII);
        if (!MessageDigest.isEqual(expected, s.getBytes(StandardCharsets.US_ASCII))) {
            return Optional.empty();
        }
        try {
            return Optional.of(new Verified(new String(B64D.decode(k), StandardCharsets.UTF_8),
                    new String(B64D.decode(t), StandardCharsets.UTF_8)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private String signature(String k, String t, long exp) {
        byte[] data = (k + "\n" + t + "\n" + exp).getBytes(StandardCharsets.UTF_8);
        return B64.encodeToString(hmac(key, data));
    }

    private static byte[] hmac(byte[] secret, byte[] data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(data);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC indisponivel", e);
        }
    }

    public record Verified(String storageKey, String contentType) {
    }
}
