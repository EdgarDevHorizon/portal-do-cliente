package br.com.qwerty.portal.deliverable;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.qwerty.portal.activity.ActivityFeedService;
import br.com.qwerty.portal.audit.AuditEvent;
import br.com.qwerty.portal.audit.AuditService;
import br.com.qwerty.portal.comments.CommentCounts;
import br.com.qwerty.portal.deliverable.DeliverableAccess.VersionContext;
import br.com.qwerty.portal.deliverable.DeliverableViews.DeliverableView;
import br.com.qwerty.portal.deliverable.DeliverableViews.VersionView;
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.project.ProjectAccessService;
import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.shared.error.ApiException;
import br.com.qwerty.portal.stage.StageRepository;

@Service
public class DeliverableService {

    private final ProjectAccessService access;
    private final DeliverableAccess deliverableAccess;
    private final DeliverableRepository deliverables;
    private final VersionRepository versions;
    private final StageRepository stages;
    private final CommentCounts commentCounts;
    private final AuditService audit;
    private final ActivityFeedService feed;

    public DeliverableService(ProjectAccessService access, DeliverableAccess deliverableAccess,
                              DeliverableRepository deliverables, VersionRepository versions,
                              StageRepository stages, CommentCounts commentCounts, AuditService audit,
                              ActivityFeedService feed) {
        this.access = access;
        this.deliverableAccess = deliverableAccess;
        this.deliverables = deliverables;
        this.versions = versions;
        this.stages = stages;
        this.commentCounts = commentCounts;
        this.audit = audit;
        this.feed = feed;
    }

    /** O cliente ve so entregaveis com versao publicada e nunca recebe dados de rascunho. */
    @Transactional(readOnly = true)
    public List<DeliverableView> list(AuthenticatedUser user, UUID projectId) {
        Project project = access.requireVisible(user, projectId);
        List<Deliverable> found = user.isClientUser()
                ? deliverables.findPublished(project.getClientId(), project.getId())
                : deliverables.findActive(project.getClientId(), project.getId());
        if (found.isEmpty()) {
            return List.of();
        }
        Map<UUID, Integer> numbers = new HashMap<>();
        versions.findAllById(found.stream().map(Deliverable::getCurrentVersionId).filter(Objects::nonNull).toList())
                .forEach(v -> numbers.put(v.getId(), v.getVersionNumber()));
        Map<UUID, DeliverableVersion> latest = new HashMap<>();
        if (!user.isClientUser()) {
            versions.findLatestOf(found.stream().map(Deliverable::getId).toList())
                    .forEach(v -> latest.put(v.getDeliverableId(), v));
        }
        return found.stream().map(d -> {
            DeliverableVersion l = latest.get(d.getId());
            return new DeliverableView(d.getId(), d.getProjectId(), d.getStageId(), d.getTitle(),
                    d.getDescription(), d.getMediaKind(), d.getReviewStatus(), d.getCurrentVersionId(),
                    numbers.get(d.getCurrentVersionId()), d.getApprovedVersionId(), d.getDueDate(),
                    l == null ? null : l.getId(), l == null ? null : l.getVersionNumber(),
                    l == null ? null : l.getReviewStatus());
        }).toList();
    }

    @Transactional
    public DeliverableView create(AuthenticatedUser user, UUID projectId, NewDeliverable input) {
        Project project = access.requireVisible(user, projectId);
        DeliverableAccess.requireStaff(user);
        if (input.mediaKind() == MediaKind.PDF) {
            throw ApiException.unprocessable("pdf_not_supported_yet",
                    "Entregaveis em PDF entram junto com os comentarios por pagina");
        }
        if (input.stageId() != null) {
            stages.findActiveById(input.stageId())
                    .filter(s -> s.getProjectId().equals(project.getId()))
                    .orElseThrow(() -> ApiException.unprocessable("invalid_stage", "Etapa de outro projeto"));
        }
        Deliverable d = deliverables.save(new Deliverable(project.getClientId(), project.getId(), input.stageId(),
                input.title(), input.description(), input.mediaKind(), input.dueDate(), user.id()));
        audit.record(AuditEvent.byUser(user.id(), "deliverable", d.getId(), "created")
                .withClient(project.getClientId()).withProject(project.getId())
                .withAfter(Map.of("title", d.getTitle(), "mediaKind", d.getMediaKind().name())));
        feed.publishInternal(project, user, "deliverable_created", "Entregavel criado: " + d.getTitle(),
                ActivityFeedService.ids("deliverableId", d.getId()));
        return new DeliverableView(d.getId(), d.getProjectId(), d.getStageId(), d.getTitle(), d.getDescription(),
                d.getMediaKind(), d.getReviewStatus(), null, null, null, d.getDueDate(), null, null, null);
    }

    @Transactional(readOnly = true)
    public List<VersionView> listVersions(AuthenticatedUser user, UUID deliverableId) {
        Deliverable d = deliverableAccess.requireDeliverable(user, deliverableId).deliverable();
        List<DeliverableVersion> list = user.isClientUser()
                ? versions.findPublishedByDeliverable(d.getClientId(), d.getId())
                : versions.findByDeliverable(d.getClientId(), d.getId());
        return list.stream().map(v -> toView(d, v)).toList();
    }

    @Transactional(readOnly = true)
    public VersionView getVersion(AuthenticatedUser user, UUID versionId) {
        VersionContext ctx = deliverableAccess.requireVersion(user, versionId);
        return toView(ctx.deliverable(), ctx.version());
    }

    VersionView toView(Deliverable d, DeliverableVersion v) {
        return new VersionView(v.getId(), v.getProjectId(), v.getDeliverableId(), d.getTitle(), d.getMediaKind(),
                v.getVersionNumber(), v.getReviewStatus(), v.getProcessingStatus(),
                v.getId().equals(d.getCurrentVersionId()), v.getDurationMs(), v.getFps(), v.getWidth(),
                v.getHeight(), commentCounts.openChangeRequests(v.getClientId(), v.getId()), v.getSha256(),
                v.getSizeBytes(), v.getMimeType(), v.getOriginalFilename(), v.getChangeNotes(), v.getPublishedAt(),
                v.getCreatedAt());
    }

    public record NewDeliverable(String title, String description, MediaKind mediaKind, UUID stageId,
                                 LocalDate dueDate) {
    }
}
