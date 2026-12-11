package br.com.qwerty.portal.identity;

import java.time.Clock;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.qwerty.portal.audit.AuditEvent;
import br.com.qwerty.portal.audit.AuditService;
import br.com.qwerty.portal.security.JwtTokenService;
import br.com.qwerty.portal.security.JwtTokenService.IssuedToken;
import br.com.qwerty.portal.shared.error.ApiException;

@Service
public class AuthService {

    /** Hash usado quando o e-mail nao existe, para o tempo de resposta nao revelar cadastros. */
    private final String dummyHash;

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService tokens;
    private final AuditService audit;
    private final Clock clock;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtTokenService tokens,
                       AuditService audit, Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
        this.audit = audit;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("senha-ficticia-para-tempo-constante");
    }

    @Transactional
    public IssuedToken login(String email, String password) {
        Optional<UserAccount> found = users.findByEmail(Emails.normalize(email));
        String hash = found.map(UserAccount::getPasswordHash).orElse(dummyHash);
        boolean passwordOk = passwordEncoder.matches(password, hash);
        UserAccount user = found.filter(u -> passwordOk && u.isActive())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "invalid_credentials",
                        "E-mail ou senha invalidos"));
        user.registerLogin(clock.instant());
        audit.record(AuditEvent.byUser(user.getId(), "user", user.getId(), "login")
                .withClient(user.getClientId()));
        return tokens.issue(user.toAuthenticatedUser());
    }
}
