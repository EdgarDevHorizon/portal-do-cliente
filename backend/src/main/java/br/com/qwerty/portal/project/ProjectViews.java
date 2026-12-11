package br.com.qwerty.portal.project;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import br.com.qwerty.portal.identity.UserRepository;
import br.com.qwerty.portal.project.ProjectController.ProjectResponse;
import br.com.qwerty.portal.stage.StageRepository;
import br.com.qwerty.portal.tenancy.ClientRepository;

/**
 * Monta a resposta de projeto com nome do responsavel, nome do cliente e progresso.
 * Recebe apenas projetos ja liberados pelo ProjectAccessService e busca os dados em lote.
 * O progresso e a fracao de etapas concluidas (todas as etapas ativas, internas inclusive,
 * para o numero ser o mesmo para a equipe e para o cliente). Sem etapas, fica null.
 */
@Component
public class ProjectViews {

    private final UserRepository users;
    private final ClientRepository clients;
    private final StageRepository stages;

    public ProjectViews(UserRepository users, ClientRepository clients, StageRepository stages) {
        this.users = users;
        this.clients = clients;
        this.stages = stages;
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> toResponses(List<Project> projects) {
        if (projects.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> pmNames = new HashMap<>();
        users.findAllById(projects.stream().map(Project::getPmId).filter(Objects::nonNull).distinct().toList())
                .forEach(u -> pmNames.put(u.getId(), u.getFullName()));
        Map<UUID, String> clientNames = new HashMap<>();
        clients.findAllById(projects.stream().map(Project::getClientId).distinct().toList())
                .forEach(c -> clientNames.put(c.getId(), c.getName()));
        Map<UUID, Integer> progress = new HashMap<>();
        for (Object[] row : stages.countProgress(projects.stream().map(Project::getId).toList())) {
            long total = ((Number) row[1]).longValue();
            long done = row[2] == null ? 0 : ((Number) row[2]).longValue();
            if (total > 0) {
                progress.put((UUID) row[0], (int) Math.round(done * 100.0 / total));
            }
        }
        return projects.stream()
                .map(p -> ProjectResponse.of(p, pmNames.get(p.getPmId()), clientNames.get(p.getClientId()),
                        progress.get(p.getId())))
                .toList();
    }

    public ProjectResponse toResponse(Project project) {
        return toResponses(List.of(project)).getFirst();
    }
}
