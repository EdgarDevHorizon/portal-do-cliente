package br.com.qwerty.portal.identity;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;
import br.com.qwerty.portal.tenancy.Client;

@IntegrationTest
class AuthAndMeTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;
    @Autowired
    UserRepository users;

    @Test
    void loginDevolveTokenEMeMostraClienteEProjetos() throws Exception {
        Client client = data.client("Empresa");
        Project project = data.project(client);
        UserAccount user = data.clientUser(client);
        data.link(project, user, true);

        String token = data.tokenFor(user);

        mvc.perform(get("/api/v1/me").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.getId().toString()))
                .andExpect(jsonPath("$.email").value(user.getEmail()))
                .andExpect(jsonPath("$.role").value("CLIENT"))
                .andExpect(jsonPath("$.client.id").value(client.getId().toString()))
                .andExpect(jsonPath("$.canSeeAllProjects").value(false))
                .andExpect(jsonPath("$.projects", hasSize(1)))
                .andExpect(jsonPath("$.projects[0].id").value(project.getId().toString()))
                .andExpect(jsonPath("$.projects[0].approver").value(true));
    }

    @Test
    void adminPodeVerTodosOsProjetos() throws Exception {
        String token = data.tokenFor(data.admin());
        mvc.perform(get("/api/v1/me").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.client").doesNotExist())
                .andExpect(jsonPath("$.canSeeAllProjects").value(true));
    }

    @Test
    void senhaErradaDevolve401SemRevelarSeOEmailExiste() throws Exception {
        UserAccount user = data.admin();
        String wrong = "{\"email\":\"" + user.getEmail() + "\",\"password\":\"senha-errada-123\"}";
        String unknown = "{\"email\":\"ninguem@x.test\",\"password\":\"senha-errada-123\"}";
        for (String body : new String[] {wrong, unknown}) {
            mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("invalid_credentials"));
        }
    }

    @Test
    void loginComPayloadInvalidoDevolve400() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nao-e-email\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_error"));
    }

    @Test
    void semTokenOuComTokenInvalidoDevolve401() throws Exception {
        mvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer abc.def.ghi"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void usuarioDesativadoPerdeOAcessoImediatamente() throws Exception {
        UserAccount user = data.admin();
        String token = data.tokenFor(user);
        UserAccount stored = users.findById(user.getId()).orElseThrow();
        stored.deactivate();
        users.save(stored);

        mvc.perform(get("/api/v1/me").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized());
    }
}
