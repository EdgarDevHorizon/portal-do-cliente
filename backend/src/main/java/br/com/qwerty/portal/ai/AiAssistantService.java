package br.com.qwerty.portal.ai;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import br.com.qwerty.portal.shared.error.ApiException;

/**
 * Ponto unico de chamada ao modelo (Spring AI). O provedor e escolhido por AI_PROVIDER
 * (openai | anthropic | none) e a chave por OPENAI_API_KEY / ANTHROPIC_API_KEY.
 *
 * Regra de seguranca: quem chama so monta mensagens com dados que o usuario atual pode ver
 * (ja filtrados por ProjectAccessService). A IA nunca consulta o banco sozinha.
 */
@Service
public class AiAssistantService {

    private static final Logger log = LoggerFactory.getLogger(AiAssistantService.class);

    private final ObjectProvider<ChatModel> chatModel;
    private final String provider;

    public AiAssistantService(ObjectProvider<ChatModel> chatModel,
                              @Value("${spring.ai.model.chat:none}") String provider) {
        this.chatModel = chatModel;
        this.provider = provider;
    }

    public boolean isEnabled() {
        return chatModel.getIfAvailable() != null;
    }

    public String provider() {
        return isEnabled() ? provider : "none";
    }

    public void requireEnabled() {
        if (!isEnabled()) {
            throw new AiUnavailableException();
        }
    }

    /** Conta do provedor sem saldo (OpenAI: 429 insufficient_quota; Anthropic: credit balance too low). */
    static boolean isOutOfCredits(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            String m = t.getMessage();
            if (m != null) {
                String lower = m.toLowerCase(java.util.Locale.ROOT);
                if (lower.contains("insufficient_quota") || lower.contains("credit_balance")
                        || lower.contains("credit balance") || lower.contains("no credits remaining")) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Envia as mensagens ao modelo e devolve o texto da resposta. Falha do provedor vira 502. */
    public String complete(List<Message> messages) {
        ChatModel model = chatModel.getIfAvailable();
        if (model == null) {
            throw new AiUnavailableException();
        }
        ChatResponse response;
        try {
            response = model.call(new Prompt(messages));
        } catch (RuntimeException e) {
            if (isOutOfCredits(e)) {
                log.warn("Provedor de IA sem creditos (insufficient_quota): adicione creditos na conta do provedor");
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "ai_quota_exhausted",
                        "O provedor de IA esta sem creditos");
            }
            log.warn("Falha no provedor de IA: {}", e.getClass().getSimpleName());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "ai_provider_error",
                    "O servico de IA nao respondeu. Tente novamente");
        }
        String text = response == null || response.getResult() == null ? null
                : response.getResult().getOutput().getText();
        if (text == null || text.isBlank()) {
            // Resposta vazia (ex.: recusa do modelo ou limite de tokens): nao grava uma resposta em branco.
            String reason = response == null || response.getResult() == null ? "sem_resultado"
                    : String.valueOf(response.getResult().getMetadata().getFinishReason());
            log.warn("Resposta vazia do provedor de IA (motivo: {})", reason);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "ai_provider_error",
                    "O servico de IA nao respondeu. Tente novamente");
        }
        return text.trim();
    }
}
