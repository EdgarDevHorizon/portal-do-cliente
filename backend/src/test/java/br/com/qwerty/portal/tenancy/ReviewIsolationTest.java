package br.com.qwerty.portal.tenancy;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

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
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;

/**
 * Isolamento em todas as rotas das fases S2 a S5.
 * Cenario: cliente A com projeto A1 (usuario A incluido) e A2 (usuario A fora); cliente B com projeto B1.
 * Cada projeto tem etapa, entregavel com versao publicada, comentario e nota interna.
 * Para recurso fora do alcance a resposta e 404, identica a de recurso inexistente.
 */
@IntegrationTest
class ReviewIsolationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;
    @Autowired
    StageRepository stages;
    @Autowired
    CommentRepository comments;

    UserAccount staffA1;
    String tokenA;
    String staffA1Token;
    Fixture a1;
    Fixture a2;
    Fixture b1;

    @BeforeEach
    void setUp() throws Exception {
        Client clientA = data.client("Iso A");
        Client clientB = data.client("Iso B");
        staffA1 = data.staff();
        UserAccount userA = data.clientUser(clientA);
        a1 = fixture(data.project(clientA));
        a2 = fixture(data.project(clientA));
        b1 = fixture(data.project(clientB));
        data.link(a1.project, userA, true);
        data.link(a1.project, staffA1, false);
        tokenA = data.tokenFor(userA);
        staffA1Token = data.tokenFor(staffA1);
    }

    @Test
    void clienteARecebe404EmTodasAsRotasDoClienteB() throws Exception {
        assertAll404(tokenA, b1);
    }

    @Test
    void usuarioForaDoProjetoRecebe404MesmoNoProprioCliente() throws Exception {
        assertAll404(tokenA, a2);
    }

    @Test
    void equipeForaDoProjetoRecebe404() throws Exception {
        assertAll404(staffA1Token, b1);
        assertAll404(staffA1Token, a2);
    }

    @Test
    void controleOUsuarioIncluidoAcessaOProprioProjeto() throws Exception {
        mvc.perform(get("/api/v1/projects/{id}/stages", a1.project.getId()).header("Authorization", bearer(tokenA)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/versions/{id}", a1.published.getId()).header("Authorization", bearer(tokenA)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/versions/{id}/comments", a1.published.getId()).header("Authorization", bearer(tokenA)))
                .andExpect(status().isOk());
    }

    @Test
    void respostaParaVersaoDeOutroClienteEIgualAParaVersaoInexistente() throws Exception {
        String other = mvc.perform(get("/api/v1/versions/{id}", b1.published.getId())
                        .header("Authorization", bearer(tokenA)))
                .andReturn().getResponse().getContentAsString();
        String missing = mvc.perform(get("/api/v1/versions/{id}", UUID.randomUUID())
                        .header("Authorization", bearer(tokenA)))
                .andReturn().getResponse().getContentAsString();
        assertThat(other).isEqualTo(missing);
    }

    @Test
    void clienteNaoVeRascunhoNemNotaInterna() throws Exception {
        // Rascunho no proprio projeto: invisivel em todas as rotas.
        for (RequestBuilder r : List.of(
                get("/api/v1/versions/{id}", a1.draft.getId()),
                get("/api/v1/versions/{id}/playback", a1.draft.getId()),
                get("/api/v1/versions/{id}/comments", a1.draft.getId()),
                post("/api/v1/versions/{id}/comments", a1.draft.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"x\"}"),
                post("/api/v1/versions/{id}/decision", a1.draft.getId()).contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .content("{\"decision\":\"APPROVED\"}"),
                get("/api/v1/deliverables/{id}/versions", a1.draftOnly.getId()))) {
            mvc.perform(with(r, tokenA)).andExpect(status().isNotFound());
        }
        mvc.perform(get("/api/v1/projects/{id}/deliverables", a1.project.getId())
                        .header("Authorization", bearer(tokenA)))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(a1.deliverable.getId().toString()))
                .andExpect(jsonPath("$[0].latestVersionId").isEmpty());
        mvc.perform(get("/api/v1/deliverables/{id}/versions", a1.deliverable.getId())
                        .header("Authorization", bearer(tokenA)))
                .andExpect(jsonPath("$", hasSize(1)));
        // Nota interna: fora da lista, sem resposta e sem mudanca de status.
        mvc.perform(get("/api/v1/versions/{id}/comments", a1.published.getId()).header("Authorization", bearer(tokenA)))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].visibility").value("CLIENT"));
        mvc.perform(post("/api/v1/versions/{id}/comments", a1.published.getId()).header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"oi\",\"parentId\":\"" + a1.internalNote.getId() + "\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/v1/comments/{id}/status", a1.internalNote.getId()).header("Authorization", bearer(tokenA))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isNotFound());
        // A equipe do projeto ve tudo.
        mvc.perform(get("/api/v1/versions/{id}/comments", a1.published.getId())
                        .header("Authorization", bearer(staffA1Token)))
                .andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/v1/versions/{id}", a1.draft.getId()).header("Authorization", bearer(staffA1Token)))
                .andExpect(status().isOk());
    }

    /** Todas as rotas novas, com recursos do projeto informado, devem responder 404 para o token. */
    private void assertAll404(String token, Fixture f) throws Exception {
        UUID p = f.project.getId();
        UUID v = f.published.getId();
        List<RequestBuilder> requests = new ArrayList<>(List.of(
                get("/api/v1/projects/{id}/stages", p),
                post("/api/v1/projects/{id}/stages", p).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Invasao\"}"),
                post("/api/v1/projects/{id}/stages/template", p),
                put("/api/v1/projects/{id}/stages/order", p).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stageIds\":[\"" + f.stage.getId() + "\"]}"),
                patch("/api/v1/stages/{id}", f.stage.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DONE\"}"),
                delete("/api/v1/stages/{id}", f.stage.getId()),
                get("/api/v1/projects/{id}/activity", p),
                get("/api/v1/projects/{id}/deliverables", p),
                post("/api/v1/projects/{id}/deliverables", p).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"X\",\"mediaKind\":\"IMAGE\"}"),
                get("/api/v1/deliverables/{id}/versions", f.deliverable.getId()),
                get("/api/v1/deliverables/{id}/approvals", f.deliverable.getId()),
                multipart("/api/v1/deliverables/{id}/versions", f.deliverable.getId())
                        .file(new MockMultipartFile("file", "a.mp4", "video/mp4", new byte[] {0, 0, 0, 0})),
                get("/api/v1/versions/{id}", v),
                get("/api/v1/versions/{id}/playback", v),
                post("/api/v1/versions/{id}/publish", f.draft.getId()),
                get("/api/v1/versions/{id}/comments", v),
                post("/api/v1/versions/{id}/comments", v).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Invasao\"}"),
                patch("/api/v1/comments/{id}/status", f.clientComment.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}"),
                post("/api/v1/versions/{id}/decision", v).contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .content("{\"decision\":\"APPROVED\"}")));
        for (RequestBuilder r : requests) {
            var result = mvc.perform(with(r, token)).andReturn();
            assertThat(result.getResponse().getStatus())
                    .as("%s %s", result.getRequest().getMethod(), result.getRequest().getRequestURI())
                    .isEqualTo(404);
        }
        // Nada foi alterado.
        assertThat(stages.findActive(f.project.getClientId(), p)).hasSize(1)
                .allSatisfy(s -> assertThat(s.getName()).isEqualTo("Etapa"));
        assertThat(comments.findByIdAndClientIdAndDeletedAtIsNull(f.clientComment.getId(),
                f.project.getClientId().toString())).hasValueSatisfying(c ->
                assertThat(c.getStatus().name()).isEqualTo("OPEN"));
    }

    private static RequestBuilder with(RequestBuilder r, String token) {
        return ((org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<?>) r)
                .header("Authorization", bearer(token));
    }

    private Fixture fixture(Project project) {
        UserAccount uploader = data.staff();
        ProjectStage stage = stages.save(new ProjectStage(project.getClientId(), project.getId(), "Etapa", 1, true,
                null));
        Deliverable deliverable = data.deliverable(project, MediaKind.VIDEO);
        DeliverableVersion published = data.version(deliverable, uploader, true);
        DeliverableVersion draft = data.version(deliverable, uploader, false);
        Deliverable draftOnly = data.deliverable(project, MediaKind.IMAGE);
        data.version(draftOnly, uploader, false);
        CommentDocument clientComment = comments.save(CommentDocument.root(project.getClientId(), project.getId(),
                deliverable.getId(), published.getId(), uploader.getId(), "Ajuste", CommentVisibility.CLIENT,
                Anchor.timecode(1000), Instant.now()));
        CommentDocument internal = comments.save(CommentDocument.root(project.getClientId(), project.getId(),
                deliverable.getId(), published.getId(), uploader.getId(), "Nota interna", CommentVisibility.INTERNAL,
                Anchor.none(), Instant.now()));
        return new Fixture(project, stage, deliverable, published, draft, draftOnly, clientComment, internal);
    }

    private record Fixture(Project project, ProjectStage stage, Deliverable deliverable, DeliverableVersion published,
                           DeliverableVersion draft, Deliverable draftOnly, CommentDocument clientComment,
                           CommentDocument internalNote) {
    }
}
