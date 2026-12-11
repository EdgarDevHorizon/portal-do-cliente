package br.com.qwerty.portal.audit;

import java.time.Clock;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import br.com.qwerty.portal.shared.web.RequestInfo;
import tools.jackson.databind.ObjectMapper;

/**
 * Grava eventos na trilha de auditoria. Participa da transacao do chamador:
 * se a operacao de negocio falhar, o evento tambem nao e gravado.
 */
@Service
public class AuditService {

    private final AuditLogRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AuditService(AuditLogRepository repository, ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public void record(AuditEvent event) {
        repository.insert(event, AuditLogRepository.utc(clock.instant()), toJson(event.before()),
                toJson(event.after()), RequestInfo.current());
    }

    private String toJson(Map<String, Object> data) {
        return data == null ? null : objectMapper.writeValueAsString(data);
    }
}
