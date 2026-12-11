package br.com.qwerty.portal.identity;

import br.com.qwerty.portal.audit.AuditEvent;
import br.com.qwerty.portal.audit.AuditService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Cria o primeiro admin a partir de variaveis de ambiente, apenas se ainda nao houver nenhum. */
@Component
public class BootstrapAdmin implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdmin.class);
    static final int MIN_PASSWORD_LENGTH = 12;

    private final BootstrapAdminProperties properties;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;

    public BootstrapAdmin(BootstrapAdminProperties properties, UserRepository users,
                          PasswordEncoder passwordEncoder, AuditService audit) {
        this.audit = audit;
        this.properties = properties;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.isConfigured()) {
            return;
        }
        if (properties.resetPassword()) {
            resetAdminPassword();
            return;
        }
        if (users.existsByRole(UserRole.ADMIN)) {
            return;
        }
        if (properties.password().length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("PORTAL_BOOTSTRAP_ADMIN_PASSWORD precisa de pelo menos "
                    + MIN_PASSWORD_LENGTH + " caracteres");
        }
        String name = properties.fullName() == null || properties.fullName().isBlank()
                ? "Administrador" : properties.fullName();
        users.save(UserAccount.staff(properties.email(), name,
                passwordEncoder.encode(properties.password()), UserRole.ADMIN));
        log.info("Admin inicial criado");
    }

    /** Recuperacao de acesso: so age com PORTAL_BOOTSTRAP_ADMIN_RESET_PASSWORD=true e so sobre um ADMIN. */
    private void resetAdminPassword() {
        if (properties.password().length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("PORTAL_BOOTSTRAP_ADMIN_PASSWORD precisa de pelo menos "
                    + MIN_PASSWORD_LENGTH + " caracteres para redefinir a senha do admin");
        }
        UserAccount admin = users.findByEmail(Emails.normalize(properties.email()))
                .filter(u -> u.getRole() == UserRole.ADMIN)
                .orElse(null);
        if (admin == null) {
            log.warn("Redefinicao de senha ignorada: nenhum admin com o e-mail de PORTAL_BOOTSTRAP_ADMIN_EMAIL");
            return;
        }
        admin.changePasswordHash(passwordEncoder.encode(properties.password()));
        users.save(admin);
        audit.record(AuditEvent.bySystem("user", admin.getId(), "password_reset_by_env"));
        log.warn("Senha do admin redefinida pelo .env. Volte PORTAL_BOOTSTRAP_ADMIN_RESET_PASSWORD para false.");
    }
}
