package br.com.qwerty.portal.ai;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import br.com.qwerty.portal.comments.CommentDocument;
import br.com.qwerty.portal.comments.CommentRepository;
import br.com.qwerty.portal.comments.CommentStatus;
import br.com.qwerty.portal.comments.CommentVisibility;
import br.com.qwerty.portal.deliverable.Deliverable;
import br.com.qwerty.portal.deliverable.DeliverableRepository;
import br.com.qwerty.portal.deliverable.DeliverableVersion;
import br.com.qwerty.portal.deliverable.VersionRepository;
import br.com.qwerty.portal.identity.UserRepository;
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.stage.ProjectStage;
import br.com.qwerty.portal.stage.StageRepository;

/**
 * Monta o texto de contexto que o assistente recebe, SOMENTE com dados que o usuario ja pode ver:
 * - recebe um projeto ja liberado pelo ProjectAccessService;
 * - cliente: so etapas visiveis, entregaveis com versao publicada, ajustes visiveis ao cliente em versoes
 *   publicadas, nunca notas internas nem rascunhos;
 * - equipe: tudo do projeto, inclusive notas internas;
 * Nada aqui consulta outro projeto: todas as buscas usam o clientId e o projectId do projeto liberado.
 */
@Component
@Transactional(readOnly = true)
public class AiProjectContext {

    static final int MAX_COMMENTS = 30;
    static final int MAX_BODY = 300;

    private final StageRepository stages;
    private final DeliverableRepository deliverables;
    private final VersionRepository versions;
    private final CommentRepository comments;
    private final UserRepository users;

    public AiProjectContext(StageRepository stages, DeliverableRepository deliverables, VersionRepository versions,
                            CommentRepository comments, UserRepository users) {
        this.stages = stages;
        this.deliverables = deliverables;
        this.versions = versions;
        this.comments = comments;
        this.users = users;
    }

    public String build(AuthenticatedUser user, Project project, LocalDate today) {
        boolean client = user.isClientUser();
        UUID clientId = project.getClientId();
        UUID projectId = project.getId();
        StringBuilder out = new StringBuilder();

        out.append("Hoje: ").append(today).append('\n');
        out.append("Projeto: ").append(project.getName()).append(" (codigo ").append(project.getCode()).append(")\n");
        out.append("Tipo de servico: ").append(project.getServiceType()).append('\n');
        out.append("Status do projeto: ").append(project.getStatus()).append('\n');
        out.append("Inicio: ").append(orUnknown(project.getStartDate())).append('\n');
        out.append("Prazo final: ").append(orUnknown(project.getDueDate())).append('\n');
        if (project.getPmId() != null) {
            users.findById(project.getPmId()).ifPresent(pm -> out.append("Gerente do projeto: ")
                    .append(pm.getFullName()).append('\n'));
        }

        List<ProjectStage> stageList = client ? stages.findClientVisible(clientId, projectId)
                : stages.findActive(clientId, projectId);
        out.append("\nEtapas (em ordem):\n");
        if (stageList.isEmpty()) {
            out.append("- nenhuma etapa cadastrada\n");
        }
        for (ProjectStage s : stageList) {
            out.append("- ").append(s.getPosition()).append(". ").append(s.getName()).append(": ")
                    .append(s.getStatus()).append(", prazo ").append(orUnknown(s.getDueDate()));
            if (!client && !s.isClientVisible()) {
                out.append(" (etapa interna)");
            }
            out.append('\n');
        }

        List<Deliverable> deliverableList = client ? deliverables.findPublished(clientId, projectId)
                : deliverables.findActive(clientId, projectId);
        Set<String> deliverableIds = deliverableList.stream().map(d -> d.getId().toString())
                .collect(Collectors.toSet());
        Map<UUID, DeliverableVersion> versionsById = new HashMap<>();
        for (DeliverableVersion v : versions.findByProject(clientId, projectId)) {
            if (!client || !v.isDraft()) {
                versionsById.put(v.getId(), v);
            }
        }
        Map<String, String> titles = new HashMap<>();
        out.append("\nEntregas:\n");
        if (deliverableList.isEmpty()) {
            out.append("- nenhuma entrega disponivel\n");
        }
        for (Deliverable d : deliverableList) {
            titles.put(d.getId().toString(), d.getTitle());
            out.append("- ").append(d.getTitle()).append(" (").append(d.getMediaKind()).append("): ")
                    .append(d.getReviewStatus());
            DeliverableVersion current = d.getCurrentVersionId() == null ? null
                    : versionsById.get(d.getCurrentVersionId());
            if (current != null) {
                out.append(", versao atual v").append(current.getVersionNumber()).append(' ')
                        .append(current.getReviewStatus());
            }
            out.append(", prazo ").append(orUnknown(d.getDueDate())).append('\n');
        }

        List<CommentDocument> roots = comments
                .findByClientIdAndProjectIdAndParentIdIsNullAndDeletedAtIsNullOrderByCreatedAtDesc(
                        clientId.toString(), projectId.toString())
                .stream()
                .filter(c -> deliverableIds.contains(c.getDeliverableId()))
                .filter(c -> versionsById.containsKey(UUID.fromString(c.getVersionId())))
                .toList();
        List<CommentDocument> open = roots.stream()
                .filter(c -> c.getVisibility() == CommentVisibility.CLIENT)
                .filter(c -> c.getStatus() == CommentStatus.OPEN || c.getStatus() == CommentStatus.IN_PROGRESS)
                .limit(MAX_COMMENTS).toList();
        out.append("\nAjustes em aberto pedidos pelo cliente:\n");
        if (open.isEmpty()) {
            out.append("- nenhum\n");
        }
        for (CommentDocument c : open) {
            appendComment(out, c, titles, versionsById);
        }
        if (!client) {
            List<CommentDocument> notes = roots.stream()
                    .filter(c -> c.getVisibility() == CommentVisibility.INTERNAL).limit(MAX_COMMENTS).toList();
            out.append("\nNotas internas da equipe (o cliente nao ve):\n");
            if (notes.isEmpty()) {
                out.append("- nenhuma\n");
            }
            for (CommentDocument c : notes) {
                appendComment(out, c, titles, versionsById);
            }
        }

        return out.toString();
    }

    private static void appendComment(StringBuilder out, CommentDocument c, Map<String, String> titles,
                                      Map<UUID, DeliverableVersion> versionsById) {
        DeliverableVersion v = versionsById.get(UUID.fromString(c.getVersionId()));
        out.append("- [").append(titles.getOrDefault(c.getDeliverableId(), "entrega"));
        if (v != null) {
            out.append(" v").append(v.getVersionNumber());
        }
        out.append(']');
        if (c.getStatus() != null) {
            out.append(" (").append(c.getStatus()).append(')');
        }
        out.append(' ').append(c.getAuthorName() == null ? "Usuario" : c.getAuthorName()).append(": ")
                .append(truncate(c.getBody())).append('\n');
    }

    static String truncate(String text) {
        String clean = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        return clean.length() > MAX_BODY ? clean.substring(0, MAX_BODY) + "..." : clean;
    }

    private static String orUnknown(LocalDate date) {
        return date == null ? "nao informado" : date.toString();
    }
}
