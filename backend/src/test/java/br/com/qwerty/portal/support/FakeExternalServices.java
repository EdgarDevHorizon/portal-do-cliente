package br.com.qwerty.portal.support;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Substitutos dos servicos externos: um ChatModel que grava os prompts (nunca chama a IA real).
 * Use com @Import nos testes.
 */
@TestConfiguration
public class FakeExternalServices {

    @Bean
    RecordingChatModel recordingChatModel() {
        return new RecordingChatModel();
    }

    public static class RecordingChatModel implements ChatModel {

        private final List<Prompt> prompts = new CopyOnWriteArrayList<>();
        private volatile String reply = "- Ajustar a cor do logo\n- Trocar a trilha";

        @Override
        public ChatResponse call(Prompt prompt) {
            prompts.add(prompt);
            return new ChatResponse(List.of(new Generation(new AssistantMessage(reply))));
        }

        public void reply(String text) {
            this.reply = text;
        }

        public Prompt last() {
            return prompts.getLast();
        }

        /** Todo o texto enviado ao modelo no ultimo prompt (system, historico e pergunta). */
        public String lastText() {
            return last().getInstructions().stream().map(Message::getText).reduce("", (a, b) -> a + "\n" + b);
        }

        public int calls() {
            return prompts.size();
        }
    }
}
