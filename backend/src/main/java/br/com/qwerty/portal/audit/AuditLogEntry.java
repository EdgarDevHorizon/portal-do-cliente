package br.com.qwerty.portal.audit;

import java.time.Instant;
import java.util.UUID;

/** Linha lida de audit_log. before/after chegam como JSON em texto. */
public record AuditLogEntry(long id, Instant occurredAt, UUID actorId, String actorType, UUID clientId,
                            UUID projectId, String entityType, UUID entityId, String action, String before,
                            String after, boolean clientVisible, String ip) {
}
