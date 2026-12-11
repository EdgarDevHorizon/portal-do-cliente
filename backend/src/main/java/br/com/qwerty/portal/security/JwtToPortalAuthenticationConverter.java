package br.com.qwerty.portal.security;

import java.util.UUID;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

import br.com.qwerty.portal.identity.UserRepository;

/**
 * Converte o JWT validado no usuario atual, relendo o banco: um usuario desativado
 * perde o acesso imediatamente, e papel e cliente nunca sao confiados a partir do token.
 */
@Component
public class JwtToPortalAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserRepository users;

    public JwtToPortalAuthenticationConverter(UserRepository users) {
        this.users = users;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        UUID userId;
        try {
            userId = UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new InvalidBearerTokenException("Token invalido");
        }
        return users.findById(userId)
                .filter(u -> u.isActive())
                .map(u -> new PortalAuthentication(u.toAuthenticatedUser(), jwt))
                .orElseThrow(() -> new InvalidBearerTokenException("Token invalido"));
    }
}
