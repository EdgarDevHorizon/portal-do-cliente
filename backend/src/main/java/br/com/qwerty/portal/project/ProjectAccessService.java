package br.com.qwerty.portal.project;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.shared.error.ApiException;

/**
 * Ponto unico de decisao sobre quais projetos um usuario enxerga.
 * ADMIN: todos. STAFF e CLIENT: so os projetos em que foram incluidos
 * (CLIENT tambem restrito ao proprio cliente). Fora disso, 404.
 * Todo recurso filho de projeto (entregaveis, comentarios, aprovacoes) deve passar por aqui.
 */
@Service
@Transactional(readOnly = true)
public class ProjectAccessService {

    private final ProjectRepository projects;

    public ProjectAccessService(ProjectRepository projects) {
        this.projects = projects;
    }

    public List<Project> listVisible(AuthenticatedUser user) {
        return switch (user.role()) {
            case ADMIN -> projects.findAllActive();
            case STAFF -> projects.findAllOfMember(user.id());
            case CLIENT -> projects.findAllOfClientMember(user.id(), user.clientId());
        };
    }

    public Project requireVisible(AuthenticatedUser user, UUID projectId) {
        return (switch (user.role()) {
            case ADMIN -> projects.findByIdAndDeletedAtIsNull(projectId);
            case STAFF -> projects.findOfMember(projectId, user.id());
            case CLIENT -> projects.findOfClientMember(projectId, user.id(), user.clientId());
        }).orElseThrow(ApiException::notFound);
    }

    public List<Membership> membershipsOf(AuthenticatedUser user) {
        return projects.findMembershipsOf(user.id()).stream()
                .filter(m -> !user.isClientUser() || m.clientId().equals(user.clientId()))
                .toList();
    }
}
