package br.com.qwerty.portal.ai;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Mensagem do assistente de IA (MongoDB). A conversa e por usuario e projeto; toda consulta filtra
 * por clientId (cliente dono do projeto), projectId e userId, entao ninguem le a conversa de outro.
 */
@Document("ai_chat_messages")
@CompoundIndex(name = "conversation", def = "{'clientId': 1, 'projectId': 1, 'userId': 1, 'createdAt': -1}")
public class AiChatMessageDocument {

    public enum Role { USER, ASSISTANT }

    @Id
    private String id;
    private String clientId;
    private String projectId;
    private String userId;
    private Role role;
    private String content;
    private Instant createdAt;

    protected AiChatMessageDocument() {
    }

    public AiChatMessageDocument(UUID clientId, UUID projectId, UUID userId, Role role, String content,
                                 Instant createdAt) {
        this.id = UUID.randomUUID().toString();
        this.clientId = clientId.toString();
        this.projectId = projectId.toString();
        this.userId = userId.toString();
        this.role = role;
        this.content = content;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public String getClientId() {
        return clientId;
    }

    public String getProjectId() {
        return projectId;
    }

    public String getUserId() {
        return userId;
    }

    public Role getRole() {
        return role;
    }

    public String getContent() {
        return content;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
