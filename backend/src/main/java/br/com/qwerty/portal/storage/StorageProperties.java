package br.com.qwerty.portal.storage;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * portal.storage: onde os arquivos ficam e por quanto tempo as URLs assinadas valem.
 * signingSecret: STORAGE_SIGNING_SECRET; sem ele, uma chave e derivada do JWT_SECRET.
 * publicBaseUrl: base das URLs geradas (ex.: http://192.168.0.10:8080). Vazio = host da requisicao.
 */
@ConfigurationProperties("portal.storage")
public record StorageProperties(String localRoot, String signingSecret, String publicBaseUrl,
                                Duration imageUrlTtl, Duration videoUrlTtl) {

    public StorageProperties {
        if (localRoot == null || localRoot.isBlank()) {
            localRoot = "./var/storage";
        }
        if (imageUrlTtl == null) {
            imageUrlTtl = Duration.ofMinutes(5);
        }
        if (videoUrlTtl == null) {
            videoUrlTtl = Duration.ofHours(2);
        }
    }
}
