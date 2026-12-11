package br.com.qwerty.portal.identity;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.qwerty.portal.project.ProjectAccessService;
import br.com.qwerty.portal.project.Membership;
import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.tenancy.ClientService;

@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final ClientService clients;
    private final ProjectAccessService projectAccess;

    public MeController(ClientService clients, ProjectAccessService projectAccess) {
        this.clients = clients;
        this.projectAccess = projectAccess;
    }

    @GetMapping
    public MeResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
        ClientRef client = user.clientId() == null ? null
                : clients.findActive(user.clientId()).map(c -> new ClientRef(c.getId(), c.getName())).orElse(null);
        List<ProjectRef> projects = projectAccess.membershipsOf(user).stream()
                .map(MeController::toRef)
                .toList();
        return new MeResponse(user.id(), user.email(), user.fullName(), user.role(), client,
                user.isAdmin(), projects);
    }

    private static ProjectRef toRef(Membership m) {
        return new ProjectRef(m.projectId(), m.clientId(), m.code(), m.name(), m.approver());
    }

    public record MeResponse(UUID id, String email, String fullName, UserRole role, ClientRef client,
                             boolean canSeeAllProjects, List<ProjectRef> projects) {
    }

    public record ClientRef(UUID id, String name) {
    }

    public record ProjectRef(UUID id, UUID clientId, String code, String name, boolean approver) {
    }
}
