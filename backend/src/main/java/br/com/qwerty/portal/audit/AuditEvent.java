package br.com.qwerty.portal.audit;

import java.util.Map;
import java.util.UUID;

/** Evento da trilha de auditoria (imutavel; use os metodos with* para compor). */
public record AuditEvent(UUID actorId, ActorType actorType, UUID clientId, UUID projectId, String entityType,
                         UUID entityId, String action, Map<String, Object> before, Map<String, Object> after,
                         boolean clientVisible) {

    public enum ActorType { USER, SYSTEM, WEBHOOK }

    public static AuditEvent byUser(UUID actorId, String entityType, UUID entityId, String action) {
        return new AuditEvent(actorId, ActorType.USER, null, null, entityType, entityId, action, null, null, false);
    }

    public static AuditEvent bySystem(String entityType, UUID entityId, String action) {
        return new AuditEvent(null, ActorType.SYSTEM, null, null, entityType, entityId, action, null, null, false);
    }

    public static AuditEvent byWebhook(String entityType, UUID entityId, String action) {
        return new AuditEvent(null, ActorType.WEBHOOK, null, null, entityType, entityId, action, null, null, false);
    }

    public AuditEvent withClient(UUID client) {
        return new AuditEvent(actorId, actorType, client, projectId, entityType, entityId, action, before, after,
                clientVisible);
    }

    public AuditEvent withProject(UUID project) {
        return new AuditEvent(actorId, actorType, clientId, project, entityType, entityId, action, before, after,
                clientVisible);
    }

    public AuditEvent withBefore(Map<String, Object> data) {
        return new AuditEvent(actorId, actorType, clientId, projectId, entityType, entityId, action, data, after,
                clientVisible);
    }

    public AuditEvent withAfter(Map<String, Object> data) {
        return new AuditEvent(actorId, actorType, clientId, projectId, entityType, entityId, action, before, data,
                clientVisible);
    }

    /** Aparece no feed de atividades do projeto para o cliente. */
    public AuditEvent visibleToClient() {
        return visibleToClientIf(true);
    }

    public AuditEvent visibleToClientIf(boolean visible) {
        return new AuditEvent(actorId, actorType, clientId, projectId, entityType, entityId, action, before, after,
                visible);
    }
}
