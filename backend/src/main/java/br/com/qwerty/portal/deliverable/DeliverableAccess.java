package br.com.qwerty.portal.deliverable;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.project.ProjectAccessService;
import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.shared.error.ApiException;

/**
 * Carrega entregaveis e versoes sempre a partir de um projeto liberado pelo ProjectAccessService.
 * Regras extras para o cliente: rascunho e entregavel sem versao publicada respondem 404.
 */
@Component
@Transactional(readOnly = true)
public class DeliverableAccess {

    private final ProjectAccessService access;
    private final DeliverableRepository deliverables;
    private final VersionRepository versions;

    public DeliverableAccess(ProjectAccessService access, DeliverableRepository deliverables,
                             VersionRepository versions) {
        this.access = access;
        this.deliverables = deliverables;
        this.versions = versions;
    }

    public DeliverableContext requireDeliverable(AuthenticatedUser user, UUID deliverableId) {
        Deliverable d = deliverables.findActiveById(deliverableId).orElseThrow(ApiException::notFound);
        Project project = access.requireVisible(user, d.getProjectId());
        if (!project.getClientId().equals(d.getClientId())
                || (user.isClientUser() && d.getCurrentVersionId() == null)) {
            throw ApiException.notFound();
        }
        return new DeliverableContext(project, d);
    }

    public VersionContext requireVersion(AuthenticatedUser user, UUID versionId) {
        DeliverableVersion v = versions.findById(versionId).orElseThrow(ApiException::notFound);
        Project project = access.requireVisible(user, v.getProjectId());
        Deliverable d = deliverables.findActiveById(v.getDeliverableId())
                .filter(x -> x.getClientId().equals(project.getClientId()))
                .orElseThrow(ApiException::notFound);
        if (!v.getClientId().equals(project.getClientId()) || (user.isClientUser() && v.isDraft())) {
            throw ApiException.notFound();
        }
        return new VersionContext(project, d, v);
    }

    /** Escrita (criar entregavel, subir e publicar versao) e so da equipe. */
    public static void requireStaff(AuthenticatedUser user) {
        if (user.isClientUser()) {
            throw ApiException.forbidden();
        }
    }

    public record DeliverableContext(Project project, Deliverable deliverable) {
    }

    public record VersionContext(Project project, Deliverable deliverable, DeliverableVersion version) {

        public boolean isCurrent() {
            return version.getId().equals(deliverable.getCurrentVersionId());
        }
    }
}
