package br.com.qwerty.portal.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("portal.bootstrap-admin")
/**
 * resetPassword: true troca a senha do admin com este e-mail pela de PORTAL_BOOTSTRAP_ADMIN_PASSWORD
 * na proxima subida (recuperacao de acesso). Volte para false depois de entrar.
 */
public record BootstrapAdminProperties(String email, String password, String fullName, boolean resetPassword) {

    public boolean isConfigured() {
        return email != null && !email.isBlank() && password != null && !password.isBlank();
    }
}
