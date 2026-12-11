package br.com.qwerty.portal.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * portal.video.cloudflare: usado so com VIDEO_PROVIDER=cloudflare-stream.
 * customerSubdomain: ex. customer-abc123.cloudflarestream.com (painel do Stream).
 */
@ConfigurationProperties("portal.video.cloudflare")
public record CloudflareStreamProperties(String accountId, String apiToken, String customerSubdomain) {
}
