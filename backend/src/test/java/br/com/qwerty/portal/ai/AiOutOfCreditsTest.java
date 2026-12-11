package br.com.qwerty.portal.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Reconhece conta do provedor sem creditos (para avisar em vez do erro generico). */
class AiOutOfCreditsTest {

    @Test
    void reconheceFaltaDeCreditoNaOpenAiENaAnthropic() {
        assertThat(AiAssistantService.isOutOfCredits(new RuntimeException("HTTP 429 - {\"error\":{\"code\":\"credit_balance_exhausted\",\"type\":\"insufficient_quota\"}}"))).isTrue();
        assertThat(AiAssistantService.isOutOfCredits(new RuntimeException("x", new IllegalStateException("Your credit balance is too low")))).isTrue();
        assertThat(AiAssistantService.isOutOfCredits(new RuntimeException("HTTP 500 internal error"))).isFalse();
        assertThat(AiAssistantService.isOutOfCredits(new RuntimeException((String) null))).isFalse();
    }
}
