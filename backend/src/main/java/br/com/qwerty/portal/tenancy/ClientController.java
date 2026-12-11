package br.com.qwerty.portal.tenancy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.qwerty.portal.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/v1/clients")
public class ClientController {

    private final ClientService service;

    public ClientController(ClientService service) {
        this.service = service;
    }

    @GetMapping
    public List<ClientResponse> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return service.listVisible(user).stream().map(ClientResponse::of).toList();
    }

    @GetMapping("/{id}")
    public ClientResponse get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return ClientResponse.of(service.requireVisible(user, id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClientResponse create(@AuthenticationPrincipal AuthenticatedUser user,
                                 @Valid @RequestBody CreateClientRequest request) {
        return ClientResponse.of(service.create(user, request.name(), request.legalName(), request.cnpj(),
                request.billingEmail()));
    }

    public record CreateClientRequest(
            @NotBlank @Size(max = 200) String name,
            @Size(max = 300) String legalName,
            @Pattern(regexp = "\\d{2}\\.?\\d{3}\\.?\\d{3}/?\\d{4}-?\\d{2}", message = "CNPJ invalido") String cnpj,
            @Email @Size(max = 320) String billingEmail) {
    }

    public record ClientResponse(UUID id, String name, String legalName, String cnpj, String billingEmail,
                                 ClientStatus status, Instant createdAt) {
        static ClientResponse of(Client c) {
            return new ClientResponse(c.getId(), c.getName(), c.getLegalName(), c.getCnpj(), c.getBillingEmail(),
                    c.getStatus(), c.getCreatedAt());
        }
    }
}
