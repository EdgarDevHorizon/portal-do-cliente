package br.com.qwerty.portal.stage;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.qwerty.portal.activity.ActivityFeedService;
import br.com.qwerty.portal.audit.AuditEvent;
import br.com.qwerty.portal.audit.AuditService;
import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.identity.UserRepository;
import br.com.qwerty.portal.identity.UserRole;
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.project.ProjectAccessService;
import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.shared.error.ApiException;

/**
 * Etapas do projeto. Leitura: todos com acesso ao projeto (o cliente so ve as etapas client_visible).
 * Escrita: ADMIN e STAFF com acesso ao projeto.
 */
@Service
public class StageService {

    public static final int MAX_STAGES = 50;

    private final StageRepository stages;
    private final ProjectAccessService access;
    private final UserRepository users;
    private final AuditService audit;
    private final ActivityFeedService feed;
    private final Clock clock;

    public StageService(StageRepository stages, ProjectAccessService access, UserRepository users,
                        AuditService audit, ActivityFeedService feed, Clock clock) {
        this.stages = stages;
        this.access = access;
        this.users = users;
        this.audit = audit;
        this.feed = feed;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<StageView> list(AuthenticatedUser user, UUID projectId) {
        Project project = access.requireVisible(user, projectId);
        List<ProjectStage> found = user.isClientUser()
                ? stages.findClientVisible(project.getClientId(), project.getId())
                : stages.findActive(project.getClientId(), project.getId());
        return toViews(found);
    }

    @Transactional
    public StageView create(AuthenticatedUser user, UUID projectId, StageInput input) {
        Project project = requireStaffAccess(user, projectId);
        List<ProjectStage> existing = stages.findActive(project.getClientId(), project.getId());
        if (existing.size() >= MAX_STAGES) {
            throw ApiException.unprocessable("too_many_stages", "Limite de " + MAX_STAGES + " etapas por projeto");
        }
        ProjectStage stage = new ProjectStage(project.getClientId(), project.getId(), requireName(input.name()),
                existing.size() + 1, input.clientVisible() == null || input.clientVisible(), user.id());
        applyChanges(stage, input);
        stages.save(stage);
        audit.record(AuditEvent.byUser(user.id(), "stage", stage.getId(), "created")
                .withClient(project.getClientId()).withProject(project.getId())
                .withAfter(Map.of("name", stage.getName())));
        if (stage.isClientVisible()) {
            feed.publishForClient(project, user, "stage_created", "Nova etapa: " + stage.getName(),
                    ActivityFeedService.ids("stageId", stage.getId()));
        }
        return toViews(List.of(stage)).getFirst();
    }

    /** Cria as etapas do template do tipo de servico. So vale para projeto ainda sem etapas. */
    @Transactional
    public List<StageView> applyTemplate(AuthenticatedUser user, Project project) {
        if (!stages.findActive(project.getClientId(), project.getId()).isEmpty()) {
            throw ApiException.conflict("stages_already_defined", "O projeto ja tem etapas");
        }
        List<String> names = StageTemplates.forService(project.getServiceType());
        List<ProjectStage> created = new java.util.ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            created.add(stages.save(new ProjectStage(project.getClientId(), project.getId(), names.get(i), i + 1,
                    true, user.id())));
        }
        audit.record(AuditEvent.byUser(user.id(), "project", project.getId(), "stages_from_template")
                .withClient(project.getClientId()).withProject(project.getId())
                .withAfter(Map.of("serviceType", project.getServiceType().name(), "count", names.size())));
        return toViews(created);
    }

    @Transactional
    public List<StageView> applyTemplate(AuthenticatedUser user, UUID projectId) {
        return applyTemplate(user, requireStaffAccess(user, projectId));
    }

    @Transactional
    public StageView update(AuthenticatedUser user, UUID stageId, StageInput input) {
        StageAndProject sp = requireStage(user, stageId);
        requireStaff(user);
        ProjectStage stage = sp.stage();
        StageStatus before = stage.getStatus();
        Map<String, Object> changed = applyChanges(stage, input);
        if (input.name() != null) {
            stage.rename(requireName(input.name()));
            changed.put("name", stage.getName());
        }
        if (changed.isEmpty()) {
            return toViews(List.of(stage)).getFirst();
        }
        audit.record(AuditEvent.byUser(user.id(), "stage", stage.getId(),
                        before != stage.getStatus() ? "status_changed" : "updated")
                .withClient(stage.getClientId()).withProject(stage.getProjectId())
                .withBefore(Map.of("status", before.name()))
                .withAfter(stringify(changed))
                .visibleToClientIf(stage.isClientVisible()));
        if (before != stage.getStatus() && stage.isClientVisible()) {
            feed.publishForClient(sp.project(), user, "stage_status_changed",
                    "Etapa " + stage.getName() + ": " + StageLabels.of(stage.getStatus()),
                    Map.of("stageId", stage.getId().toString(), "status", stage.getStatus().name()));
        }
        return toViews(List.of(stage)).getFirst();
    }

    @Transactional
    public void delete(AuthenticatedUser user, UUID stageId) {
        StageAndProject sp = requireStage(user, stageId);
        requireStaff(user);
        ProjectStage stage = sp.stage();
        stage.softDelete(clock.instant());
        // Mantem as posicoes sem buracos.
        List<ProjectStage> remaining = stages.findActive(stage.getClientId(), stage.getProjectId()).stream()
                .filter(s -> !s.getId().equals(stage.getId())).toList();
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).moveTo(i + 1);
        }
        audit.record(AuditEvent.byUser(user.id(), "stage", stage.getId(), "deleted")
                .withClient(stage.getClientId()).withProject(stage.getProjectId()));
    }

    /** Reordena: a lista precisa conter exatamente as etapas ativas do projeto. */
    @Transactional
    public List<StageView> reorder(AuthenticatedUser user, UUID projectId, List<UUID> stageIds) {
        Project project = requireStaffAccess(user, projectId);
        List<ProjectStage> active = stages.findActive(project.getClientId(), project.getId());
        Map<UUID, ProjectStage> byId = new LinkedHashMap<>();
        active.forEach(s -> byId.put(s.getId(), s));
        if (stageIds.size() != active.size() || !byId.keySet().equals(new HashSet<>(stageIds))) {
            throw ApiException.unprocessable("invalid_stage_order",
                    "Envie todas as etapas do projeto, cada uma uma vez");
        }
        for (int i = 0; i < stageIds.size(); i++) {
            byId.get(stageIds.get(i)).moveTo(i + 1);
        }
        audit.record(AuditEvent.byUser(user.id(), "project", project.getId(), "stages_reordered")
                .withClient(project.getClientId()).withProject(project.getId()));
        return toViews(stageIds.stream().map(byId::get).toList());
    }

    private Map<String, Object> applyChanges(ProjectStage stage, StageInput input) {
        Map<String, Object> changed = new LinkedHashMap<>();
        if (input.status() != null && input.status() != stage.getStatus()) {
            stage.changeStatus(input.status(), clock.instant());
            changed.put("status", input.status().name());
        }
        if (input.ownerId() != null && !input.ownerId().equals(stage.getOwnerId())) {
            UserAccount owner = users.findById(input.ownerId())
                    .filter(u -> u.isActive() && u.getRole() != UserRole.CLIENT)
                    .orElseThrow(() -> ApiException.unprocessable("invalid_owner",
                            "O responsavel pela etapa deve ser da equipe"));
            stage.assignOwner(owner.getId());
            changed.put("ownerId", owner.getId().toString());
        }
        LocalDate start = input.startDate() != null ? input.startDate() : stage.getStartDate();
        LocalDate due = input.dueDate() != null ? input.dueDate() : stage.getDueDate();
        if (start != null && due != null && due.isBefore(start)) {
            throw ApiException.unprocessable("invalid_dates", "O prazo nao pode ser anterior ao inicio");
        }
        if (input.startDate() != null || input.dueDate() != null) {
            stage.schedule(start, due);
            changed.put("dueDate", due == null ? "" : due.toString());
        }
        if (input.clientVisible() != null && input.clientVisible() != stage.isClientVisible()) {
            stage.setClientVisible(input.clientVisible());
            changed.put("clientVisible", input.clientVisible());
        }
        return changed;
    }

    private StageAndProject requireStage(AuthenticatedUser user, UUID stageId) {
        ProjectStage stage = stages.findActiveById(stageId).orElseThrow(ApiException::notFound);
        Project project = access.requireVisible(user, stage.getProjectId());
        if (user.isClientUser() && !stage.isClientVisible()) {
            throw ApiException.notFound();
        }
        return new StageAndProject(stage, project);
    }

    private Project requireStaffAccess(AuthenticatedUser user, UUID projectId) {
        Project project = access.requireVisible(user, projectId);
        requireStaff(user);
        return project;
    }

    private static void requireStaff(AuthenticatedUser user) {
        if (user.isClientUser()) {
            throw ApiException.forbidden();
        }
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank() || name.trim().length() > 120) {
            throw ApiException.unprocessable("invalid_name", "Informe um nome de 1 a 120 caracteres");
        }
        return name;
    }

    private static Map<String, Object> stringify(Map<String, Object> changed) {
        Map<String, Object> out = new LinkedHashMap<>();
        changed.forEach((k, v) -> out.put(k, String.valueOf(v)));
        return out;
    }

    private List<StageView> toViews(List<ProjectStage> list) {
        Map<UUID, String> names = new java.util.HashMap<>();
        users.findAllById(list.stream().map(ProjectStage::getOwnerId).filter(java.util.Objects::nonNull)
                .distinct().toList()).forEach(u -> names.put(u.getId(), u.getFullName()));
        return list.stream().map(s -> StageView.of(s, names.get(s.getOwnerId()))).toList();
    }

    private record StageAndProject(ProjectStage stage, Project project) {
    }

    public record StageInput(String name, StageStatus status, UUID ownerId, LocalDate startDate, LocalDate dueDate,
                             Boolean clientVisible) {
    }

    public record StageView(UUID id, UUID projectId, String name, int position, StageStatus status, UUID ownerId,
                            String ownerName, LocalDate startDate, LocalDate dueDate,
                            java.time.Instant completedAt, boolean clientVisible) {
        static StageView of(ProjectStage s, String ownerName) {
            return new StageView(s.getId(), s.getProjectId(), s.getName(), s.getPosition(), s.getStatus(),
                    s.getOwnerId(), ownerName, s.getStartDate(), s.getDueDate(), s.getCompletedAt(),
                    s.isClientVisible());
        }
    }
}
