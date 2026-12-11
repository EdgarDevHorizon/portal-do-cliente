package br.com.qwerty.portal.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;

/**
 * ESQUELETO (fase 4): Cloudflare Stream. Ainda nao foi validado contra uma conta real.
 * Ligado por VIDEO_PROVIDER=cloudflare-stream, com CLOUDFLARE_ACCOUNT_ID, CLOUDFLARE_STREAM_API_TOKEN
 * e CLOUDFLARE_STREAM_CUSTOMER_SUBDOMAIN.
 *
 * Pendencias antes de usar em producao:
 * - upload tus (retomavel) direto do app, em vez de passar o arquivo pela API;
 * - webhook do Stream (assinatura HMAC) para marcar a versao READY e gravar duracao e dimensoes;
 * - requireSignedURLs = true no video e chave de assinatura propria (sem chamar a API a cada playback).
 */
@Component
@ConditionalOnProperty(name = "portal.video.provider", havingValue = "cloudflare-stream")
public class CloudflareStreamVideoProvider implements VideoProvider {

    private static final String API = "https://api.cloudflare.com/client/v4/accounts/{account}/stream";

    private final CloudflareStreamProperties properties;
    private final RestClient http;
    private final Clock clock;

    public CloudflareStreamVideoProvider(CloudflareStreamProperties properties, Clock clock) {
        if (isBlank(properties.accountId()) || isBlank(properties.apiToken())
                || isBlank(properties.customerSubdomain())) {
            throw new IllegalStateException("VIDEO_PROVIDER=cloudflare-stream exige CLOUDFLARE_ACCOUNT_ID, "
                    + "CLOUDFLARE_STREAM_API_TOKEN e CLOUDFLARE_STREAM_CUSTOMER_SUBDOMAIN");
        }
        this.properties = properties;
        this.http = RestClient.builder().defaultHeader("Authorization", "Bearer " + properties.apiToken()).build();
        this.clock = clock;
    }

    @Override
    public String name() {
        return "cloudflare-stream";
    }

    @Override
    public VideoUpload upload(String key, InputStream content, String contentType) throws IOException {
        // O hash e calculado aqui, no caminho do arquivo; o Stream recebe uma copia temporaria.
        Path tmp = Files.createTempFile("stream-upload-", ".bin");
        try {
            HashingInputStream hashing = new HashingInputStream(content);
            try (OutputStream out = Files.newOutputStream(tmp)) {
                hashing.transferTo(out);
            }
            MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
            form.add("file", new FileSystemResource(tmp));
            JsonNode body = http.post().uri(API, properties.accountId())
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);
            String uid = body == null ? null : body.path("result").path("uid").asString(null);
            if (uid == null) {
                throw new IOException("Cloudflare Stream nao devolveu o uid do video");
            }
            // O Stream transcodifica de forma assincrona: a versao fica PROCESSING ate o webhook.
            return new VideoUpload(null, uid, hashing.count(), hashing.sha256Hex(), false);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    @Override
    public SignedUrl playbackUrl(String storageKey, String streamUid, String contentType, Duration ttl) {
        Instant expiresAt = clock.instant().plus(ttl);
        JsonNode body = http.post().uri(API + "/{uid}/token", properties.accountId(), streamUid)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("exp", expiresAt.getEpochSecond(), "downloadable", false))
                .retrieve()
                .body(JsonNode.class);
        String token = body == null ? null : body.path("result").path("token").asString(null);
        if (token == null) {
            throw new IllegalStateException("Cloudflare Stream nao devolveu o token de reproducao");
        }
        return new SignedUrl("https://" + properties.customerSubdomain() + "/" + token + "/manifest/video.m3u8",
                expiresAt);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
