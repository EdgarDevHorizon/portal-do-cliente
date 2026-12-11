package br.com.qwerty.portal.identity;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.qwerty.portal.audit.AuditEvent;
import br.com.qwerty.portal.audit.AuditService;
import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.shared.error.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Troca de senha pelo proprio usuario (qualquer papel): exige a senha atual.
 * O JWT ja emitido continua valido ate expirar; a senha nova vale no proximo login.
 */
@RestController
public class PasswordController {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;

    public PasswordController(UserRepository users, PasswordEncoder passwordEncoder, AuditService audit) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
    }

    @PostMapping("/api/v1/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void change(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody ChangePasswordRequest r) {
        UserAccount account = users.findById(user.id()).orElseThrow(ApiException::notFound);
        if (!passwordEncoder.matches(r.currentPassword(), account.getPasswordHash())) {
            throw ApiException.unprocessable("wrong_password", "Senha atual incorreta");
        }
        if (r.currentPassword().equals(r.newPassword())) {
            throw ApiException.unprocessable("same_password", "A senha nova precisa ser diferente da atual");
        }
        account.changePasswordHash(passwordEncoder.encode(r.newPassword()));
        users.save(account);
        audit.record(AuditEvent.byUser(user.id(), "user", user.id(), "password_changed").withClient(user.clientId()));
    }

    public record ChangePasswordRequest(
            @NotBlank @Size(max = 200) String currentPassword,
            @NotBlank @Size(min = 10, max = 200, message = "a senha precisa de 10 a 200 caracteres") String newPassword) {
    }
}
