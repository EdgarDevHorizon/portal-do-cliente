package br.com.qwerty.portal.project;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;
import br.com.qwerty.portal.tenancy.Client;

/** Exclusao de projeto: so ADMIN, logica (some para todos). */
@IntegrationTest
class ProjectDeleteTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;

    @Test
    void adminExcluiEOProjetoSomeParaTodos() throws Exception {
        Client client = data.client("Excluir");
        Project project = data.project(client);
        UserAccount member = data.clientUser(client);
        data.link(project, member, true);
        UserAccount staffUser = data.staff();
        data.link(project, staffUser, false);
        String admin = data.tokenFor(data.admin());
        String clientToken = data.tokenFor(member);
        String staff = data.tokenFor(staffUser);

        mvc.perform(delete("/api/v1/projects/{id}", project.getId()).header("Authorization", bearer(clientToken)))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/projects/{id}", project.getId()).header("Authorization", bearer(staff)))
                .andExpect(status().isForbidden());

        mvc.perform(delete("/api/v1/projects/{id}", project.getId()).header("Authorization", bearer(admin)))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/projects/{id}", project.getId()).header("Authorization", bearer(admin)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/projects/{id}", project.getId()).header("Authorization", bearer(clientToken)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/projects").header("Authorization", bearer(clientToken)))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(delete("/api/v1/projects/{id}", project.getId()).header("Authorization", bearer(admin)))
                .andExpect(status().isNotFound());
    }
}
