package br.com.qwerty.portal.activity;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Item do feed de atividades do projeto (MongoDB), otimizado para leitura no app.
 * A fonte de verdade juridica continua sendo audit_log no PostgreSQL.
 * O campo data so pode conter informacao que o publico do evento pode ver
 * (eventos visiveis ao cliente nunca levam texto de nota interna).
 */
@Document("activity_feed")
@CompoundIndex(name = "project_feed", def = "{'clientId': 1, 'projectId': 1, 'occurredAt': -1}")
public class ActivityEventDocument {

    @Id
    private String id;
    private String clientId;
    private String projectId;
    private String actorId;
    private String actorName;
    private String type;
    private String summary;
    private Map<String, Object> data;
    private boolean clientVisible;
    private Instant occurredAt;

    protected ActivityEventDocument() {
    }

    public ActivityEventDocument(UUID clientId, UUID projectId, UUID actorId, String type, String summary,
                                 Map<String, Object> data, boolean clientVisible, Instant occurredAt) {
        this(clientId, projectId, actorId, null, type, summary, data, clientVisible, occurredAt);
    }

    public ActivityEventDocument(UUID clientId, UUID projectId, UUID actorId, String actorName, String type,
                                 String summary, Map<String, Object> data, boolean clientVisible,
                                 Instant occurredAt) {
        this.clientId = clientId.toString();
        this.projectId = projectId.toString();
        this.actorId = actorId == null ? null : actorId.toString();
        this.actorName = actorName;
        this.type = type;
        this.summary = summary;
        this.data = data;
        this.clientVisible = clientVisible;
        this.occurredAt = occurredAt;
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

    public String getActorId() {
        return actorId;
    }

    public String getActorName() {
        return actorName;
    }

    public String getType() {
        return type;
    }

    public String getSummary() {
        return summary;
    }

    public Map<String, Object> getData() {
        return data;
    }

    public boolean isClientVisible() {
        return clientVisible;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
