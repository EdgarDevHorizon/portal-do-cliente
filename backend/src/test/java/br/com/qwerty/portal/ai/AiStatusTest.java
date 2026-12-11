package br.com.qwerty.portal.ai;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;

/** Sem AI_PROVIDER, a aplicacao sobe normalmente e a IA aparece como desligada. */
@IntegrationTest
class AiStatusTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;
    @Autowired
    AiAssistantService ai;

    @Test
    void iaDesligadaSemProvedorConfigurado() throws Exception {
        mvc.perform(get("/api/v1/ai/status").header("Authorization", bearer(data.tokenFor(data.admin()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.provider").value("none"));
        assertThatThrownBy(() -> ai.complete(List.of(new UserMessage("x"))))
                .isInstanceOf(AiUnavailableException.class);
    }
}
