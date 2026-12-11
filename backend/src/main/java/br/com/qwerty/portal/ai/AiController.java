package br.com.qwerty.portal.ai;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.qwerty.portal.ai.AiFeatureService.ChatMessageView;
import br.com.qwerty.portal.ai.AiFeatureService.ChatReply;
import br.com.qwerty.portal.ai.AiFeatureService.SummaryView;
import br.com.qwerty.portal.security.AuthenticatedUser;

@RestController
@RequestMapping("/api/v1")
public class AiController {

    private final AiAssistantService service;
    private final AiFeatureService features;

    public AiController(AiAssistantService service, AiFeatureService features) {
        this.service = service;
        this.features = features;
    }

    @GetMapping("/ai/status")
    public AiStatus status() {
        return new AiStatus(service.isEnabled(), service.provider());
    }

    /** Resumo dos ajustes abertos da versao (so ADMIN e STAFF). */
    @PostMapping("/versions/{versionId}/ai/summary")
    public SummaryView summary(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID versionId) {
        return features.summarize(user, versionId);
    }

    /** Pergunta ao assistente do projeto. Corpo: {"message": "..."}. */
    @PostMapping("/projects/{projectId}/ai/chat")
    public ChatReply chat(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID projectId,
                          @RequestBody ChatRequest request) {
        return features.chat(user, projectId, request == null ? null : request.message());
    }

    /** Historico da conversa do proprio usuario neste projeto. */
    @GetMapping("/projects/{projectId}/ai/chat")
    public List<ChatMessageView> history(@AuthenticationPrincipal AuthenticatedUser user,
                                         @PathVariable UUID projectId) {
        return features.history(user, projectId);
    }

    public record AiStatus(boolean enabled, String provider) {
    }

    public record ChatRequest(String message) {
    }
}
