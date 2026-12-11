package br.com.qwerty.portal.ai;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** portal.ai: limite de uso por usuario (em memoria), tamanho da pergunta e historico enviado ao modelo. */
@ConfigurationProperties("portal.ai")
public record AiProperties(RateLimit rateLimit, int maxMessageChars, int historyMessages) {

    public AiProperties {
        if (rateLimit == null) {
            rateLimit = new RateLimit(30, Duration.ofHours(1));
        }
        if (maxMessageChars <= 0) {
            maxMessageChars = 1000;
        }
        if (historyMessages < 0) {
            historyMessages = 10;
        }
    }

    public record RateLimit(int perUser, Duration window) {

        public RateLimit {
            if (perUser <= 0) {
                perUser = 30;
            }
            if (window == null) {
                window = Duration.ofHours(1);
            }
        }
    }
}
