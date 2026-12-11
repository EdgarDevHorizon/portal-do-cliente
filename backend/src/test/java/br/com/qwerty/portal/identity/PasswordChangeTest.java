package br.com.qwerty.portal.identity;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import br.com.qwerty.portal.audit.AuditService;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;

/** Troca de senha pelo usuario e redefinicao da senha do admin pelo .env (recuperacao de acesso). */
@IntegrationTest
class PasswordChangeTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;
    @Autowired
    UserRepository users;
    @Autowired
    PasswordEncoder encoder;
    @Autowired
    AuditService audit;

    private void login(String email, String password, int expected) throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().is(expected));
    }

    private void change(String token, String current, String next, int expected) throws Exception {
        mvc.perform(post("/api/v1/me/password").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + current + "\",\"newPassword\":\"" + next + "\"}"))
                .andExpect(status().is(expected));
    }

    @Test
    void usuarioTrocaASenhaComASenhaAtual() throws Exception {
        UserAccount user = data.clientUser(data.client("Senha"));
        String token = data.tokenFor(user);

        mvc.perform(post("/api/v1/me/password").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"errada-123456\",\"newPassword\":\"nova-senha-forte-1\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("wrong_password"));
        change(token, TestData.PASSWORD, "curta", 400);
        change(token, TestData.PASSWORD, TestData.PASSWORD, 422);
        change(token, TestData.PASSWORD, "nova-senha-forte-1", 204);

        login(user.getEmail(), "nova-senha-forte-1", 200);
        login(user.getEmail(), TestData.PASSWORD, 401);
        mvc.perform(post("/api/v1/me/password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"a\",\"newPassword\":\"bbbbbbbbbbbb\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void resetPeloEnvTrocaSoASenhaDoAdminEExigeSenhaForte() throws Exception {
        UserAccount admin = data.admin();
        String nova = "senha-recuperada-2026";

        new BootstrapAdmin(new BootstrapAdminProperties(admin.getEmail(), nova, "Admin", true), users, encoder, audit)
                .run(null);
        login(admin.getEmail(), nova, 200);
        login(admin.getEmail(), TestData.PASSWORD, 401);

        // Senha curta: recusa e nao muda nada.
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                new BootstrapAdmin(new BootstrapAdminProperties(admin.getEmail(), "curta", "Admin", true), users,
                        encoder, audit).run(null))
                .isInstanceOf(IllegalStateException.class);
        login(admin.getEmail(), nova, 200);

        // E-mail de um cliente: nao e admin, entao nao mexe.
        UserAccount client = data.clientUser(data.client("Nao admin"));
        new BootstrapAdmin(new BootstrapAdminProperties(client.getEmail(), "outra-senha-forte-9", "X", true), users,
                encoder, audit).run(null);
        login(client.getEmail(), TestData.PASSWORD, 200);
    }
}
