package br.com.qwerty.portal.project;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.qwerty.portal.activity.ActivityFeedService;
import br.com.qwerty.portal.audit.AuditEvent;
import br.com.qwerty.portal.audit.AuditService;
import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.identity.UserRepository;
import br.com.qwerty.portal.identity.UserRole;
import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.shared.error.ApiException;
import br.com.qwerty.portal.stage.StageService;
import br.com.qwerty.portal.tenancy.ClientRepository;

@Service
public class ProjectService {

    private final ProjectRepository projects;
    private final ProjectMemberRepository members;
    private final ProjectAccessService access;
    private final ClientRepository clients;
    private final UserRepository users;
    private final AuditService audit;
    private final StageService stages;
    private final ActivityFeedService feed;
    private final java.time.Clock clock;

    public ProjectService(ProjectRepository projects, ProjectMemberRepository members, ProjectAccessService access,
                          ClientRepository clients, UserRepository users, AuditService audit, StageService stages,
                          ActivityFeedService feed, java.time.Clock clock) {
        this.clock = clock;
        this.stages = stages;
        this.feed = feed;
        this.projects = projects;
        this.members = members;
        this.access = access;
        this.clients = clients;
        this.users = users;
        this.audit = audit;
    }

    @Transactional
    public Project create(AuthenticatedUser user, NewProject input) {
        requireAdmin(user);
        clients.findByIdAndDeletedAtIsNull(input.clientId())
                .orElseThrow(() -> ApiException.unprocessable("client_not_found", "Cliente inexistente"));
        if (projects.existsByCode(input.code().trim())) {
            throw ApiException.conflict("code_in_use", "Ja existe um projeto com este codigo");
        }
        if (input.pmId() != null) {
            users.findById(input.pmId())
                    .filter(u -> u.isActive() && u.getRole() != UserRole.CLIENT)
                    .orElseThrow(() -> ApiException.unprocessable("invalid_pm", "O responsavel deve ser da equipe"));
        }
        if (input.startDate() != null && input.dueDate() != null && input.dueDate().isBefore(input.startDate())) {
            throw ApiException.unprocessable("invalid_dates", "O prazo nao pode ser anterior ao inicio");
        }
        Project project = projects.save(new Project(input.clientId(), input.code(), input.name(),
                input.description(), input.serviceType(), input.pmId(), input.startDate(), input.dueDate(),
                user.id()));
        audit.record(AuditEvent.byUser(user.id(), "project", project.getId(), "created")
                .withClient(project.getClientId()).withProject(project.getId()).visibleToClient());
        if (input.applyTemplate()) {
            stages.applyTemplate(user, project);
        }
        feed.publishForClient(project, user, "project_created", "Projeto criado: " + project.getName(), null);
        return project;
    }

    @Transactional(readOnly = true)
    public List<MemberView> listMembers(AuthenticatedUser user, UUID projectId) {
        Project project = access.requireVisible(user, projectId);
        return members.findMembersOf(project.getId());
    }

    /** Inclui (ou atualiza) um usuario no projeto. Designar aprovador retira a flag do anterior. */
    @Transactional
    public MemberView putMember(AuthenticatedUser user, UUID projectId, UUID userId, boolean approver) {
        requireAdmin(user);
        Project project = access.requireVisible(user, projectId);
        UserAccount target = users.findById(userId).filter(UserAccount::isActive)
                .orElseThrow(() -> ApiException.unprocessable("user_not_found", "Usuario inexistente ou inativo"));
        if (target.getRole() == UserRole.CLIENT && !project.getClientId().equals(target.getClientId())) {
            throw ApiException.unprocessable("user_client_mismatch",
                    "O usuario pertence a outro cliente e nao pode ser incluido neste projeto");
        }
        if (approver && target.getRole() != UserRole.CLIENT) {
            throw ApiException.unprocessable("approver_must_be_client_user",
                    "Somente um usuario do cliente pode ser o aprovador");
        }
        if (approver) {
            members.clearOtherApprovers(project.getId(), target.getId());
        }
        ProjectMemberId id = new ProjectMemberId(project.getId(), target.getId());
        ProjectMember member = members.findById(id).orElse(null);
        String action;
        if (member == null) {
            member = new ProjectMember(project, target, approver, user.id());
            action = "member_added";
        } else {
            member.setApprover(approver);
            action = "member_updated";
        }
        members.save(member);
        audit.record(AuditEvent.byUser(user.id(), "project_member", target.getId(), action)
                .withClient(project.getClientId()).withProject(project.getId())
                .withAfter(java.util.Map.of("approver", approver)));
        return new MemberView(target.getId(), target.getFullName(), target.getEmail(), target.getRole(), approver);
    }

    /**
     * Exclui o projeto (so ADMIN), por exclusao logica: some para todos, mas aprovacoes, auditoria,
     * comentarios e etapas continuam guardados.
     */
    @Transactional
    public void delete(AuthenticatedUser user, UUID projectId) {
        requireAdmin(user);
        Project project = access.requireVisible(user, projectId);
        project.markDeleted(clock.instant());
        projects.save(project);
        audit.record(AuditEvent.byUser(user.id(), "project", project.getId(), "deleted")
                .withClient(project.getClientId()).withProject(project.getId())
                .withAfter(java.util.Map.of("code", project.getCode(), "name", project.getName())));
    }

    @Transactional
    public void removeMember(AuthenticatedUser user, UUID projectId, UUID userId) {
        requireAdmin(user);
        Project project = access.requireVisible(user, projectId);
        ProjectMemberId id = new ProjectMemberId(project.getId(), userId);
        ProjectMember member = members.findById(id).orElseThrow(ApiException::notFound);
        members.delete(member);
        audit.record(AuditEvent.byUser(user.id(), "project_member", userId, "member_removed")
                .withClient(project.getClientId()).withProject(project.getId()));
    }

    private static void requireAdmin(AuthenticatedUser user) {
        if (!user.isAdmin()) {
            throw ApiException.forbidden();
        }
    }

    public record NewProject(UUID clientId, String code, String name, String description, ServiceType serviceType,
                             UUID pmId, LocalDate startDate, LocalDate dueDate, boolean applyTemplate) {
    }
}
