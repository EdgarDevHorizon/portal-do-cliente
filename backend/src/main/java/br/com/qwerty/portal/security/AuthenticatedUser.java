package br.com.qwerty.portal.security;

import java.util.UUID;

import br.com.qwerty.portal.identity.UserRole;

/**
 * Usuario autenticado, carregado do banco a cada requisicao (nunca so do token).
 * clientId e o cliente do usuario; null para a equipe QWERTY.
 */
public record AuthenticatedUser(UUID id, String email, String fullName, UserRole role, UUID clientId) {

    public boolean isAdmin() {
        return role == UserRole.ADMIN;
    }

    public boolean isClientUser() {
        return role == UserRole.CLIENT;
    }
}
