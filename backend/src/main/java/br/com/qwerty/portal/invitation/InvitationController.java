package br.com.qwerty.portal.invitation;

import java.time.Instant;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.identity.UserRole;
import br.com.qwerty.portal.invitation.InvitationService.CreatedInvitation;
import br.com.qwerty.portal.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
public class InvitationController {

    private final InvitationService service;

    public InvitationController(InvitationService service) {
        this.service = service;
    }

    @PostMapping("/api/v1/clients/{clientId}/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    public InvitationResponse inviteClientUser(@AuthenticationPrincipal AuthenticatedUser user,
                                               @PathVariable UUID clientId,
                                               @Valid @RequestBody ClientInvitationRequest request) {
        return InvitationResponse.of(service.inviteClientUser(user, clientId, request.email(), request.projectId(),
                Boolean.TRUE.equals(request.approver())));
    }

    @PostMapping("/api/v1/staff/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    public InvitationResponse inviteStaff(@AuthenticationPrincipal AuthenticatedUser user,
                                          @Valid @RequestBody StaffInvitationRequest request) {
        return InvitationResponse.of(service.inviteStaff(user, request.email(), request.role()));
    }

    /** Publico: o token vai no corpo (nao na URL) para nao aparecer em logs de acesso. */
    @PostMapping("/api/v1/invitations/accept")
    @ResponseStatus(HttpStatus.CREATED)
    public AcceptedResponse accept(@Valid @RequestBody AcceptInvitationRequest request) {
        UserAccount user = service.accept(request.token(), request.fullName(), request.password());
        return new AcceptedResponse(user.getId(), user.getEmail(), user.getFullName(), user.getRole(),
                user.getClientId());
    }

    /** projectId: a pessoa entra nesse projeto ao aceitar; approver: e vira a aprovadora dele. */
    public record ClientInvitationRequest(@NotBlank @Email @Size(max = 320) String email, UUID projectId,
                                          Boolean approver) {
    }

    public record StaffInvitationRequest(@NotBlank @Email @Size(max = 320) String email, @NotNull UserRole role) {
    }

    public record AcceptInvitationRequest(
            @NotBlank @Size(max = 2000) String token,
            @NotBlank @Size(max = 200) String fullName,
            @NotBlank @Size(min = 10, max = 200, message = "a senha precisa de 10 a 200 caracteres") String password) {
    }

    /** acceptToken so e devolvido aqui, na criacao. Provisorio ate o envio por e-mail existir. */
    public record InvitationResponse(UUID id, String email, UserRole role, UUID clientId, UUID projectId,
                                     boolean approver, Instant expiresAt, String acceptToken) {
        static InvitationResponse of(CreatedInvitation created) {
            Invitation i = created.invitation();
            return new InvitationResponse(i.getId(), i.getEmail(), i.getRole(), i.getClientId(), i.getProjectId(),
                    i.isApprover(), i.getExpiresAt(), created.token());
        }
    }

    public record AcceptedResponse(UUID id, String email, String fullName, UserRole role, UUID clientId) {
    }
}
