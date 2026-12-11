package br.com.qwerty.portal.project;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.qwerty.portal.project.ProjectService.NewProject;
import br.com.qwerty.portal.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/v1/projects")
public class ProjectController {

    private final ProjectAccessService access;
    private final ProjectService service;
    private final ProjectViews views;

    public ProjectController(ProjectAccessService access, ProjectService service, ProjectViews views) {
        this.access = access;
        this.service = service;
        this.views = views;
    }

    @GetMapping
    public List<ProjectResponse> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return views.toResponses(access.listVisible(user));
    }

    @GetMapping("/{id}")
    public ProjectResponse get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return views.toResponse(access.requireVisible(user, id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectResponse create(@AuthenticationPrincipal AuthenticatedUser user,
                                  @Valid @RequestBody CreateProjectRequest r) {
        return views.toResponse(service.create(user, new NewProject(r.clientId(), r.code(), r.name(),
                r.description(), r.serviceType(), r.pmId(), r.startDate(), r.dueDate(),
                r.applyTemplate() == null || r.applyTemplate())));
    }

    /** Exclusao logica do projeto (so ADMIN). */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        service.delete(user, id);
    }

    @GetMapping("/{id}/members")
    public List<MemberView> members(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return service.listMembers(user, id);
    }

    @PutMapping("/{id}/members/{userId}")
    public MemberView putMember(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id,
                                @PathVariable UUID userId, @Valid @RequestBody PutMemberRequest r) {
        return service.putMember(user, id, userId, r.approver());
    }

    @DeleteMapping("/{id}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id,
                             @PathVariable UUID userId) {
        service.removeMember(user, id, userId);
    }

    public record CreateProjectRequest(
            @NotNull UUID clientId,
            @NotBlank @Size(max = 40) @Pattern(regexp = "[A-Za-z0-9-]+", message = "use letras, numeros e hifen")
            String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 4000) String description,
            @NotNull ServiceType serviceType,
            UUID pmId,
            LocalDate startDate,
            LocalDate dueDate,
            /** Cria as etapas do template do tipo de servico (padrao: true). */
            Boolean applyTemplate) {
    }

    public record PutMemberRequest(boolean approver) {
    }

    public record ProjectResponse(UUID id, UUID clientId, String clientName, String code, String name,
                                  String description, ServiceType serviceType, ProjectStatus status, UUID pmId,
                                  String pmName, LocalDate startDate, LocalDate dueDate, Integer progressPct,
                                  Instant createdAt) {
        static ProjectResponse of(Project p, String pmName, String clientName, Integer progressPct) {
            return new ProjectResponse(p.getId(), p.getClientId(), clientName, p.getCode(), p.getName(),
                    p.getDescription(), p.getServiceType(), p.getStatus(), p.getPmId(), pmName, p.getStartDate(),
                    p.getDueDate(), progressPct, p.getCreatedAt());
        }
    }
}
