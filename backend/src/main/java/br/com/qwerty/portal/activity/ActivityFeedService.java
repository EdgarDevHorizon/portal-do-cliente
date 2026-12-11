package br.com.qwerty.portal.activity;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.security.AuthenticatedUser;

/**
 * Feed de atividades do projeto (MongoDB). E uma visao derivada: a trilha oficial e audit_log.
 * Dentro de uma transacao do PostgreSQL, o evento so e gravado depois do commit, para o feed
 * nunca mostrar algo que foi desfeito. Falha ao gravar o feed e registrada em log e nao
 * desfaz a operacao de negocio (que ja esta no audit_log).
 */
@Service
public class ActivityFeedService {

    public static final int MAX_LIMIT = 100;
    private static final Logger log = LoggerFactory.getLogger(ActivityFeedService.class);

    private final ActivityEventRepository repository;
    private final Clock clock;

    public ActivityFeedService(ActivityEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Evento que o cliente tambem ve. Nunca coloque texto de nota interna em summary ou data. */
    public void publishForClient(Project project, AuthenticatedUser actor, String type, String summary,
                                 Map<String, Object> data) {
        publish(project, actor, type, summary, data, true);
    }

    /** Evento so da equipe (ex.: upload de rascunho, nota interna). */
    public void publishInternal(Project project, AuthenticatedUser actor, String type, String summary,
                                Map<String, Object> data) {
        publish(project, actor, type, summary, data, false);
    }

    private void publish(Project project, AuthenticatedUser actor, String type, String summary,
                         Map<String, Object> data, boolean clientVisible) {
        ActivityEventDocument event = new ActivityEventDocument(project.getClientId(), project.getId(),
                actor == null ? null : actor.id(), actor == null ? null : actor.fullName(), type, summary,
                data == null ? Map.of() : data, clientVisible, clock.instant());
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    save(event);
                }
            });
        } else {
            save(event);
        }
    }

    private void save(ActivityEventDocument event) {
        try {
            repository.save(event);
        } catch (RuntimeException e) {
            log.warn("Falha ao gravar evento '{}' no feed do projeto {}", event.getType(), event.getProjectId(), e);
        }
    }

    /** Feed de um projeto ja validado pelo ProjectAccessService. O cliente ve so os eventos visiveis a ele. */
    public List<ActivityEventDocument> list(Project project, boolean clientView, int limit) {
        PageRequest page = PageRequest.of(0, Math.clamp(limit, 1, MAX_LIMIT));
        String clientId = project.getClientId().toString();
        String projectId = project.getId().toString();
        return clientView
                ? repository.findByClientIdAndProjectIdAndClientVisibleTrueOrderByOccurredAtDesc(clientId, projectId,
                        page)
                : repository.findByClientIdAndProjectIdOrderByOccurredAtDesc(clientId, projectId, page);
    }

    public static Map<String, Object> ids(String key, UUID id) {
        return Map.of(key, id.toString());
    }
}
