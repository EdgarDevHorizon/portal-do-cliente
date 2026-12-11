package br.com.qwerty.portal.invitation;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.qwerty.portal.audit.AuditEvent;
import br.com.qwerty.portal.audit.AuditService;
import br.com.qwerty.portal.identity.Emails;
import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.identity.UserRepository;
import br.com.qwerty.portal.identity.UserRole;
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.project.ProjectMember;
import br.com.qwerty.portal.project.ProjectMemberRepository;
import br.com.qwerty.portal.project.ProjectRepository;
import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.shared.error.ApiException;
import br.com.qwerty.portal.tenancy.ClientRepository;

/**
 * Convites de uso unico com validade (7 dias por padrao). Enquanto o envio de e-mail (Resend)
 * nao existe, o token em claro e devolvido uma unica vez ao admin que criou o convite.
 */
@Service
public class InvitationService {

    private final InvitationRepository invitations;
    private final UserRepository users;
    private final ClientRepository clients;
    private final PasswordEncoder passwordEncoder;
    private final InvitationProperties properties;
    private final AuditService audit;
    private final Clock clock;
    private final ProjectRepository projects;
    private final ProjectMemberRepository members;

    public InvitationService(InvitationRepository invitations, UserRepository users, ClientRepository clients,
                             PasswordEncoder passwordEncoder, InvitationProperties properties, AuditService audit,
                             Clock clock, ProjectRepository projects, ProjectMemberRepository members) {
        this.projects = projects;
        this.members = members;
        this.invitations = invitations;
        this.users = users;
        this.clients = clients;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public CreatedInvitation inviteClientUser(AuthenticatedUser admin, UUID clientId, String email) {
        return inviteClientUser(admin, clientId, email, null, false);
    }

    /**
     * Convite de cliente, opcionalmente ja ligado a um projeto do mesmo cliente (e como aprovador).
     * Ao aceitar, a pessoa entra no projeto sozinha; o admin nao precisa inclui-la depois.
     */
    @Transactional
    public CreatedInvitation inviteClientUser(AuthenticatedUser admin, UUID clientId, String email, UUID projectId,
                                              boolean approver) {
        requireAdmin(admin);
        clients.findByIdAndDeletedAtIsNull(clientId).orElseThrow(ApiException::notFound);
        if (approver && projectId == null) {
            throw ApiException.unprocessable("approver_requires_project", "Escolha o projeto do aprovador");
        }
        if (projectId != null) {
            projects.findByIdAndDeletedAtIsNull(projectId)
                    .filter(p -> p.getClientId().equals(clientId))
                    .orElseThrow(() -> ApiException.unprocessable("invalid_project", "Projeto inexistente ou de outro cliente"));
        }
        String normalized = Emails.normalize(email);
        if (users.existsByEmail(normalized)) {
            throw ApiException.conflict("email_in_use", "Ja existe um usuario com este e-mail");
        }
        String token = InvitationTokens.newToken();
        Instant expiresAt = clock.instant().plus(properties.ttl());
        Invitation invitation = invitations.save(new Invitation(clientId, normalized,
                InvitationTokens.hash(InvitationTokens.normalize(token)),
                expiresAt, admin.id(), projectId, approver));
        audit.record(AuditEvent.byUser(admin.id(), "invitation", invitation.getId(), "invited").withClient(clientId));
        return new CreatedInvitation(invitation, token);
    }

    @Transactional
    public CreatedInvitation inviteStaff(AuthenticatedUser admin, String email, UserRole role) {
        requireAdmin(admin);
        if (role == UserRole.CLIENT) {
            throw ApiException.unprocessable("invalid_role", "Use o convite de cliente para usuarios do cliente");
        }
        return create(admin, null, email, role);
    }

    @Transactional
    public UserAccount accept(String token, String fullName, String password) {
        Instant now = clock.instant();
        Invitation invitation = findByCode(token)
                .filter(i -> i.isUsableAt(now))
                .orElseThrow(InvitationService::invalid);
        if (users.existsByEmail(invitation.getEmail())) {
            throw ApiException.conflict("email_in_use", "Ja existe um usuario com este e-mail");
        }
        if (invitations.markAccepted(invitation.getId(), now) != 1) {
            throw invalid();
        }
        String hash = passwordEncoder.encode(password);
        UserAccount user = invitation.getRole() == UserRole.CLIENT
                ? UserAccount.clientUser(invitation.getEmail(), fullName, hash, invitation.getClientId())
                : UserAccount.staff(invitation.getEmail(), fullName, hash, invitation.getRole());
        user = users.save(user);
        audit.record(AuditEvent.byUser(user.getId(), "invitation", invitation.getId(), "accepted")
                .withClient(invitation.getClientId()));
        joinInvitedProject(invitation, user);
        return user;
    }

    private CreatedInvitation create(AuthenticatedUser admin, UUID clientId, String email, UserRole role) {
        String normalized = Emails.normalize(email);
        if (users.existsByEmail(normalized)) {
            throw ApiException.conflict("email_in_use", "Ja existe um usuario com este e-mail");
        }
        String token = InvitationTokens.newToken();
        Instant expiresAt = clock.instant().plus(properties.ttl());
        Invitation invitation = invitations.save(new Invitation(clientId, normalized, role,
                InvitationTokens.hash(InvitationTokens.normalize(token)), expiresAt, admin.id()));
        audit.record(AuditEvent.byUser(admin.id(), "invitation", invitation.getId(), "invited").withClient(clientId));
        return new CreatedInvitation(invitation, token);
    }

    /** Procura pelo codigo normalizado (formato atual) e, se nao achar, pelo texto exato (convites antigos). */
    private java.util.Optional<Invitation> findByCode(String code) {
        String normalized = InvitationTokens.normalize(code);
        if (normalized != null) {
            java.util.Optional<Invitation> found = invitations.findByTokenHash(InvitationTokens.hash(normalized));
            if (found.isPresent()) {
                return found;
            }
        }
        return code == null ? java.util.Optional.empty()
                : invitations.findByTokenHash(InvitationTokens.hash(code.strip()));
    }

    /** Convite ligado a projeto: inclui a pessoa (se o projeto ainda existe e e do mesmo cliente). */
    private void joinInvitedProject(Invitation invitation, UserAccount user) {
        if (invitation.getProjectId() == null) {
            return;
        }
        Project project = projects.findByIdAndDeletedAtIsNull(invitation.getProjectId())
                .filter(p -> p.getClientId().equals(user.getClientId()))
                .orElse(null);
        if (project == null) {
            return; // projeto excluido depois do convite: a conta e criada, sem vinculo
        }
        if (invitation.isApprover()) {
            members.clearOtherApprovers(project.getId(), user.getId());
        }
        members.save(new ProjectMember(project, user, invitation.isApprover(), invitation.getInvitedBy()));
        audit.record(AuditEvent.byUser(user.getId(), "project_member", user.getId(), "member_added")
                .withClient(project.getClientId()).withProject(project.getId())
                .withAfter(java.util.Map.of("approver", invitation.isApprover(), "via", "invitation")));
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.NOT_FOUND, "invitation_invalid", "Convite invalido, expirado ou ja usado");
    }

    private static void requireAdmin(AuthenticatedUser user) {
        if (!user.isAdmin()) {
            throw ApiException.forbidden();
        }
    }

    public record CreatedInvitation(Invitation invitation, String token) {
    }
}
