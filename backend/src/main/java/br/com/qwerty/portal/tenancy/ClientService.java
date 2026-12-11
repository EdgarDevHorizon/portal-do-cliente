package br.com.qwerty.portal.tenancy;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.qwerty.portal.audit.AuditEvent;
import br.com.qwerty.portal.audit.AuditService;
import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.shared.error.ApiException;

/**
 * Regras de acesso a clientes:
 * ADMIN ve todos; CLIENT ve so o proprio; STAFF ve os clientes dos projetos em que foi incluido.
 * Cliente fora do alcance do usuario responde 404.
 */
@Service
@Transactional(readOnly = true)
public class ClientService {

    private final ClientRepository clients;
    private final AuditService audit;

    public ClientService(ClientRepository clients, AuditService audit) {
        this.clients = clients;
        this.audit = audit;
    }

    public Optional<Client> findActive(UUID id) {
        return clients.findByIdAndDeletedAtIsNull(id);
    }

    public List<Client> listVisible(AuthenticatedUser user) {
        return switch (user.role()) {
            case ADMIN -> clients.findAllByDeletedAtIsNullOrderByNameAsc();
            case CLIENT -> clients.findByIdAndDeletedAtIsNull(user.clientId()).stream().toList();
            case STAFF -> clients.findAllWithProjectsOfMember(user.id());
        };
    }

    public Client requireVisible(AuthenticatedUser user, UUID clientId) {
        boolean allowed = switch (user.role()) {
            case ADMIN -> true;
            case CLIENT -> clientId.equals(user.clientId());
            case STAFF -> clients.memberHasProjectOfClient(user.id(), clientId);
        };
        if (!allowed) {
            throw ApiException.notFound();
        }
        return clients.findByIdAndDeletedAtIsNull(clientId).orElseThrow(ApiException::notFound);
    }

    @Transactional
    public Client create(AuthenticatedUser user, String name, String legalName, String cnpj, String billingEmail) {
        requireAdmin(user);
        if (cnpj != null && clients.existsByCnpj(Client.normalizeCnpj(cnpj))) {
            throw ApiException.conflict("cnpj_in_use", "Ja existe um cliente com este CNPJ");
        }
        Client client = clients.save(new Client(name, legalName, cnpj, billingEmail, user.id()));
        audit.record(AuditEvent.byUser(user.id(), "client", client.getId(), "created").withClient(client.getId()));
        return client;
    }

    static void requireAdmin(AuthenticatedUser user) {
        if (!user.isAdmin()) {
            throw ApiException.forbidden();
        }
    }
}
