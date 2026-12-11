package br.com.qwerty.portal.ai;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import br.com.qwerty.portal.deliverable.DeliverableVersion;
import br.com.qwerty.portal.deliverable.MediaKind;
import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;
import br.com.qwerty.portal.tenancy.Client;

/** Sem provedor (AI_PROVIDER=none), os recursos de IA respondem 503 ai_disabled e a API continua de pe. */
@IntegrationTest
class AiDisabledTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;

    @Test
    void endpointsDeIaRespondem503AiDisabled() throws Exception {
        Client client = data.client("Sem IA");
        Project project = data.project(client);
        UserAccount staff = data.staff();
        UserAccount user = data.clientUser(client);
        data.link(project, staff, false);
        data.link(project, user, false);
        DeliverableVersion v = data.version(data.deliverable(project, MediaKind.IMAGE), staff, true);

        mvc.perform(post("/api/v1/versions/{id}/ai/summary", v.getId())
                        .header("Authorization", bearer(data.tokenFor(staff))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("ai_disabled"));
        mvc.perform(post("/api/v1/projects/{id}/ai/chat", project.getId())
                        .header("Authorization", bearer(data.tokenFor(user)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"Oi\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("ai_disabled"));
    }
}
