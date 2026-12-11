package br.com.qwerty.portal.ai;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import br.com.qwerty.portal.comments.Anchor;
import br.com.qwerty.portal.comments.CommentDocument;
import br.com.qwerty.portal.comments.CommentRepository;
import br.com.qwerty.portal.comments.CommentVisibility;
import br.com.qwerty.portal.deliverable.Deliverable;
import br.com.qwerty.portal.deliverable.DeliverableVersion;
import br.com.qwerty.portal.deliverable.MediaKind;
import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.stage.ProjectStage;
import br.com.qwerty.portal.stage.StageRepository;
import br.com.qwerty.portal.support.FakeExternalServices;
import br.com.qwerty.portal.support.FakeExternalServices.RecordingChatModel;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;
import br.com.qwerty.portal.tenancy.Client;

/**
 * IA com um ChatModel falso que grava os prompts: confere o que realmente seria enviado ao provedor.
 * Cenario: cliente A com projetos A1 (usuario A e equipe incluidos) e A2 (usuario A fora); cliente B com B1.
 * Cada projeto tem etapa visivel, etapa interna, versao publicada, rascunho, ajuste visivel, nota interna
 * e ajuste num rascunho, todos com marcadores unicos.
 */
@IntegrationTest
@Import(FakeExternalServices.class)
class AiFeaturesTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;
    @Autowired
    RecordingChatModel model;
    @Autowired
    StageRepository stages;
    @Autowired
    CommentRepository comments;

    Client clientA;
    UserAccount admin;
    UserAccount staff;
    UserAccount userA;
    Fixture a1;
    Fixture a2;
    Fixture b1;
    String tokenA;
    String staffToken;
    String suffix;

    @BeforeEach
    void setUp() throws Exception {
        suffix = UUID.randomUUID().toString().substring(0, 6);
        clientA = data.client("IA A");
        Client clientB = data.client("IA B");
        admin = data.admin();
        staff = data.staff();
        userA = data.clientUser(clientA);
        a1 = fixture(data.project(clientA), "A1");
        a2 = fixture(data.project(clientA), "A2");
        b1 = fixture(data.project(clientB), "B1");
        data.link(a1.project, userA, true);
        data.link(a1.project, staff, false);
        tokenA = data.tokenFor(userA);
        staffToken = data.tokenFor(staff);
    }

    @Test
    void contextoDoClienteNaoTemNotaInternaNemDadosDeOutroProjeto() throws Exception {
        chat(tokenA, a1.project.getId(), "Quais ajustes estao em aberto?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer.role").value("ASSISTANT"))
                .andExpect(jsonPath("$.answer.content").isNotEmpty());
        String prompt = model.lastText();

        // o que o cliente pode ver
        assertThat(prompt).contains(a1.project.getName(), "ROTEIRO-A1-" + suffix, "AJUSTE-VISIVEL-A1-" + suffix,
                "Quais ajustes estao em aberto?");
        // nunca: nota interna, etapa interna, ajuste em rascunho
        assertThat(prompt).doesNotContain("NOTA-INTERNA-A1-" + suffix, "ETAPA-INTERNA-A1-" + suffix,
                "AJUSTE-RASCUNHO-A1-" + suffix);
        // nunca: outro projeto do mesmo cliente nem projeto de outro cliente
        for (String other : new String[] {"A2", "B1"}) {
            assertThat(prompt).doesNotContain("-" + other + "-" + suffix);
        }
        assertThat(prompt).doesNotContain(a2.project.getName(), b1.project.getName());
        // regras do system prompt
        assertThat(model.last().getSystemMessage().getText()).contains("Nunca invente", "DADOS DO PROJETO");
    }

    @Test
    void contextoDaEquipeTemNotaInternaMasNaoDeOutroCliente() throws Exception {
        chat(staffToken, a1.project.getId(), "Resumo do projeto").andExpect(status().isOk());
        String prompt = model.lastText();
        assertThat(prompt).contains("NOTA-INTERNA-A1-" + suffix, "ETAPA-INTERNA-A1-" + suffix);
        assertThat(prompt).doesNotContain("NOTA-INTERNA-B1-" + suffix);
    }

    @Test
    void historicoEPorUsuarioEProjeto() throws Exception {
        chat(tokenA, a1.project.getId(), "PRIMEIRA-PERGUNTA-" + suffix).andExpect(status().isOk());
        chat(tokenA, a1.project.getId(), "Segunda pergunta").andExpect(status().isOk());
        assertThat(model.lastText()).contains("PRIMEIRA-PERGUNTA-" + suffix);
        mvc.perform(get("/api/v1/projects/{id}/ai/chat", a1.project.getId()).header("Authorization", bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].content").value("PRIMEIRA-PERGUNTA-" + suffix))
                .andExpect(jsonPath("$[1].role").value("ASSISTANT"));

        // outro usuario do mesmo cliente e projeto nao ve a conversa do usuario A
        UserAccount colleague = data.clientUser(clientA);
        data.link(a1.project, colleague, false);
        String colleagueToken = data.tokenFor(colleague);
        mvc.perform(get("/api/v1/projects/{id}/ai/chat", a1.project.getId())
                        .header("Authorization", bearer(colleagueToken)))
                .andExpect(jsonPath("$", hasSize(0)));
        chat(colleagueToken, a1.project.getId(), "Oi").andExpect(status().isOk());
        assertThat(model.lastText()).doesNotContain("PRIMEIRA-PERGUNTA-" + suffix);
    }

    @Test
    void projetoForaDoAlcanceResponde404SemChamarOModelo() throws Exception {
        int before = model.calls();
        chat(tokenA, a2.project.getId(), "x").andExpect(status().isNotFound());
        chat(tokenA, b1.project.getId(), "x").andExpect(status().isNotFound());
        chat(staffToken, b1.project.getId(), "x").andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/projects/{id}/ai/chat", b1.project.getId()).header("Authorization", bearer(tokenA)))
                .andExpect(status().isNotFound());
        assertThat(model.calls()).isEqualTo(before);
    }

    @Test
    void mensagemGrandeERecusadaELimitePorUsuarioDa429() throws Exception {
        chat(tokenA, a1.project.getId(), "a".repeat(1001))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("message_too_long"));
        chat(tokenA, a1.project.getId(), "   ").andExpect(status().isBadRequest());
        // limite de teste: 5 chamadas por usuario na janela
        UserAccount heavy = data.clientUser(clientA);
        data.link(a1.project, heavy, false);
        String heavyToken = data.tokenFor(heavy);
        for (int i = 0; i < 5; i++) {
            chat(heavyToken, a1.project.getId(), "pergunta " + i).andExpect(status().isOk());
        }
        chat(heavyToken, a1.project.getId(), "mais uma")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("rate_limited"));
    }

    @Test
    void resumoDeAjustesSoParaAEquipeEIncluiNotasInternas() throws Exception {
        model.reply("- Ajustar a cor do logo\n- Trocar a trilha sonora");
        mvc.perform(post("/api/v1/versions/{id}/ai/summary", a1.published.getId())
                        .header("Authorization", bearer(staffToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commentCount").value(2))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0]").value("Ajustar a cor do logo"));
        String prompt = model.lastText();
        assertThat(prompt).contains("AJUSTE-VISIVEL-A1-" + suffix, "NOTA-INTERNA-A1-" + suffix, "0:12");
        assertThat(prompt).doesNotContain("AJUSTE-VISIVEL-B1-" + suffix);

        mvc.perform(post("/api/v1/versions/{id}/ai/summary", a1.published.getId())
                        .header("Authorization", bearer(tokenA)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/versions/{id}/ai/summary", b1.published.getId())
                        .header("Authorization", bearer(staffToken)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/versions/{id}/ai/summary", a1.published.getId())
                        .header("Authorization", bearer(data.tokenFor(admin))))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ apoio

    private ResultActions chat(String token, UUID projectId, String message) throws Exception {
        String body = "{\"message\":\"" + message + "\"}";
        return mvc.perform(post("/api/v1/projects/{id}/ai/chat", projectId).header("Authorization", bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private Fixture fixture(Project project, String label) {
        String tag = "-" + label + "-" + suffix;
        stages.save(new ProjectStage(project.getClientId(), project.getId(), "ROTEIRO" + tag, 1, true, null));
        stages.save(new ProjectStage(project.getClientId(), project.getId(), "ETAPA-INTERNA" + tag, 2, false, null));
        Deliverable d = data.deliverable(project, MediaKind.VIDEO);
        DeliverableVersion published = data.version(d, staff, true);
        DeliverableVersion draft = data.version(d, staff, false);
        Instant now = Instant.now();
        comments.save(CommentDocument.root(project.getClientId(), project.getId(), d.getId(), published.getId(),
                staff.getId(), "AJUSTE-VISIVEL" + tag, CommentVisibility.CLIENT,
                new Anchor(br.com.qwerty.portal.comments.AnchorType.TIMECODE, 12_000L, null, null, null, null, null),
                now));
        comments.save(CommentDocument.root(project.getClientId(), project.getId(), d.getId(), published.getId(),
                staff.getId(), "NOTA-INTERNA" + tag, CommentVisibility.INTERNAL, Anchor.none(), now));
        comments.save(CommentDocument.root(project.getClientId(), project.getId(), d.getId(), draft.getId(),
                staff.getId(), "AJUSTE-RASCUNHO" + tag, CommentVisibility.CLIENT, Anchor.none(), now));
        return new Fixture(project, published);
    }

    record Fixture(Project project, DeliverableVersion published) {
    }
}
