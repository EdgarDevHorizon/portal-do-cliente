package br.com.qwerty.portal.review;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import br.com.qwerty.portal.deliverable.Deliverable;
import br.com.qwerty.portal.deliverable.DeliverableVersion;
import br.com.qwerty.portal.deliverable.MediaKind;
import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;
import br.com.qwerty.portal.tenancy.Client;
import tools.jackson.databind.ObjectMapper;

/**
 * Criterios de aceite da S4: comentario por timecode reabre no mesmo tempo, pin normalizado,
 * threads de 1 nivel, status e responsavel do ajuste, e o cliente nunca recebe nota interna.
 */
@IntegrationTest
class CommentFlowTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;
    @Autowired
    ObjectMapper json;

    UserAccount staff;
    String staffToken;
    String clientToken;
    DeliverableVersion video;
    DeliverableVersion image;
    Deliverable imageDeliverable;

    @BeforeEach
    void setUp() throws Exception {
        Client client = data.client("Comentarios");
        Project project = data.project(client);
        staff = data.staff();
        UserAccount clientUser = data.clientUser(client);
        data.link(project, staff, false);
        data.link(project, clientUser, false);
        staffToken = data.tokenFor(staff);
        clientToken = data.tokenFor(clientUser);
        video = data.version(data.deliverable(project, MediaKind.VIDEO), staff, true); // 60 s
        imageDeliverable = data.deliverable(project, MediaKind.IMAGE);
        image = data.version(imageDeliverable, staff, true);
    }

    @Test
    void comentarioPorTimecodeVoltaComOMesmoTempoEValidaADuracao() throws Exception {
        comment(clientToken, video, "{\"body\":\"Trilha alta\",\"anchor\":{\"type\":\"TIMECODE\",\"timeMs\":43420}}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.anchor.timeMs").value(43420))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.visibility").value("CLIENT"));
        mvc.perform(get("/api/v1/versions/{id}/comments", video.getId()).header("Authorization", bearer(clientToken)))
                .andExpect(jsonPath("$[0].anchor.type").value("TIMECODE"))
                .andExpect(jsonPath("$[0].anchor.timeMs").value(43420));

        comment(clientToken, video, "{\"body\":\"Fora\",\"anchor\":{\"type\":\"TIMECODE\",\"timeMs\":60001}}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_anchor"));
        comment(clientToken, video, "{\"body\":\"Negativo\",\"anchor\":{\"type\":\"TIMECODE\",\"timeMs\":-1}}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_anchor"));
        comment(clientToken, video, "{\"body\":\"Ponto\",\"anchor\":{\"type\":\"POINT\",\"x\":0.5,\"y\":0.5}}")
                .andExpect(status().isBadRequest());
        // Timecode com ponto no frame continua valido.
        comment(clientToken, video,
                "{\"body\":\"Logo\",\"anchor\":{\"type\":\"TIMECODE\",\"timeMs\":60000,\"x\":0.1,\"y\":0.9}}")
                .andExpect(status().isCreated());
    }

    @Test
    void pinNormalizadoEValidadoEntreZeroEUm() throws Exception {
        comment(clientToken, image, "{\"body\":\"Contraste\",\"anchor\":{\"type\":\"POINT\",\"x\":0.731,\"y\":0.284}}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.anchor.x").value(0.731))
                .andExpect(jsonPath("$.anchor.y").value(0.284));
        comment(clientToken, image, "{\"body\":\"Fora\",\"anchor\":{\"type\":\"POINT\",\"x\":1.2,\"y\":0.5}}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_anchor"));
        comment(clientToken, image, "{\"body\":\"Fora\",\"anchor\":{\"type\":\"POINT\",\"x\":0.5,\"y\":-0.1}}")
                .andExpect(status().isBadRequest());
        comment(clientToken, image, "{\"body\":\"Tempo\",\"anchor\":{\"type\":\"TIMECODE\",\"timeMs\":10}}")
                .andExpect(status().isBadRequest());
        comment(clientToken, image,
                "{\"body\":\"Regiao\",\"anchor\":{\"type\":\"REGION\",\"x\":0.5,\"y\":0.5,\"w\":0.6,\"h\":0.1}}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void threadDeUmNivelStatusEResponsavelSoPelaEquipe() throws Exception {
        String root = id(comment(clientToken, image,
                "{\"body\":\"Botao acima da dobra\",\"anchor\":{\"type\":\"POINT\",\"x\":0.5,\"y\":0.7}}"));
        String reply = id(comment(staffToken, image, "{\"body\":\"Vamos ajustar\",\"parentId\":\"" + root + "\"}")
                .andExpect(jsonPath("$.parentId").value(root))
                .andExpect(jsonPath("$.status").isEmpty())
                .andExpect(jsonPath("$.anchor.x").value(0.5)));
        comment(clientToken, image, "{\"body\":\"Resposta da resposta\",\"parentId\":\"" + reply + "\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("thread_depth"));
        comment(clientToken, image, "{\"body\":\"x\",\"parentId\":\"" + UUID.randomUUID() + "\"}")
                .andExpect(status().isNotFound());

        // O cliente nao muda status (403: ele ve o comentario, mas o papel nao permite).
        changeStatus(clientToken, root, "{\"status\":\"RESOLVED\"}").andExpect(status().isForbidden());

        // A equipe comeca o ajuste: sem responsavel informado, quem comecou assume.
        changeStatus(staffToken, root, "{\"status\":\"IN_PROGRESS\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.assigneeId").value(staff.getId().toString()));
        mvc.perform(get("/api/v1/versions/{id}", image.getId()).header("Authorization", bearer(clientToken)))
                .andExpect(jsonPath("$.openCommentsCount").value(1));
        UserAccount other = data.staff();
        changeStatus(staffToken, root, "{\"status\":\"RESOLVED\",\"assigneeId\":\"" + other.getId() + "\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("invalid_assignee"));
        changeStatus(staffToken, root, "{\"status\":\"RESOLVED\"}")
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolvedAt").isNotEmpty());
        mvc.perform(get("/api/v1/versions/{id}", image.getId()).header("Authorization", bearer(clientToken)))
                .andExpect(jsonPath("$.openCommentsCount").value(0));
        changeStatus(staffToken, root, "{\"status\":\"OPEN\"}")
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.resolvedAt").isEmpty());
        // Resposta nao tem status.
        changeStatus(staffToken, reply, "{\"status\":\"RESOLVED\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("not_a_change_request"));
    }

    @Test
    void clienteNuncaRecebeNotaInternaNemPelaApi() throws Exception {
        String root = id(comment(clientToken, video,
                "{\"body\":\"Corte aqui\",\"anchor\":{\"type\":\"TIMECODE\",\"timeMs\":1000}}"));
        String note = id(comment(staffToken, video,
                "{\"body\":\"SEGREDO-NOTA\",\"visibility\":\"INTERNAL\",\"anchor\":{\"type\":\"TIMECODE\",\"timeMs\":2000}}")
                .andExpect(jsonPath("$.status").isEmpty()));
        comment(staffToken, video, "{\"body\":\"SEGREDO-RESPOSTA\",\"visibility\":\"INTERNAL\",\"parentId\":\"" + root + "\"}")
                .andExpect(status().isCreated());
        // Resposta a nota interna continua interna, mesmo pedindo CLIENT.
        comment(staffToken, video, "{\"body\":\"SEGREDO-HERDADO\",\"visibility\":\"CLIENT\",\"parentId\":\"" + note + "\"}")
                .andExpect(jsonPath("$.visibility").value("INTERNAL"));

        mvc.perform(get("/api/v1/versions/{id}/comments", video.getId()).header("Authorization", bearer(clientToken)))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[*].body", not(hasItem("SEGREDO-NOTA"))))
                .andExpect(jsonPath("$[*].visibility", not(hasItem("INTERNAL"))));
        mvc.perform(get("/api/v1/versions/{id}/comments", video.getId()).header("Authorization", bearer(staffToken)))
                .andExpect(jsonPath("$", hasSize(4)));
        // O cliente nao responde, nao muda status e nao cria nota interna.
        comment(clientToken, video, "{\"body\":\"oi\",\"parentId\":\"" + note + "\"}").andExpect(status().isNotFound());
        changeStatus(clientToken, note, "{\"status\":\"RESOLVED\"}").andExpect(status().isNotFound());
        comment(clientToken, video, "{\"body\":\"x\",\"visibility\":\"INTERNAL\"}").andExpect(status().isForbidden());
        // O feed do cliente nao traz eventos de nota interna (nem o texto).
        String feed = mvc.perform(get("/api/v1/projects/{id}/activity", video.getProjectId())
                        .header("Authorization", bearer(clientToken)))
                .andExpect(jsonPath("$[*].type", not(hasItem("internal_note_created"))))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(feed).doesNotContain("SEGREDO");
    }

    @Test
    void mesmaIdempotencyKeyNaoDuplicaComentario() throws Exception {
        String key = UUID.randomUUID().toString();
        String body = "{\"body\":\"Uma vez so\",\"anchor\":{\"type\":\"TIMECODE\",\"timeMs\":500}}";
        String first = id(mvc.perform(post("/api/v1/versions/{id}/comments", video.getId())
                .header("Authorization", bearer(clientToken)).header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(body)));
        String second = id(mvc.perform(post("/api/v1/versions/{id}/comments", video.getId())
                .header("Authorization", bearer(clientToken)).header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(body)));
        org.assertj.core.api.Assertions.assertThat(second).isEqualTo(first);
        mvc.perform(get("/api/v1/versions/{id}/comments", video.getId()).header("Authorization", bearer(clientToken)))
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void versaoSubstituidaNaoRecebeNovoAjuste() throws Exception {
        // Nova versao publicada substitui a imagem atual.
        DeliverableVersion next = data.version(imageDeliverable, staff, true);
        comment(clientToken, image, "{\"body\":\"Tarde\",\"anchor\":{\"type\":\"POINT\",\"x\":0.1,\"y\":0.1}}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("version_locked"));
        comment(clientToken, next, "{\"body\":\"Na nova\",\"anchor\":{\"type\":\"POINT\",\"x\":0.1,\"y\":0.1}}")
                .andExpect(status().isCreated());
    }

    private ResultActions comment(String token, DeliverableVersion v, String body) throws Exception {
        return mvc.perform(post("/api/v1/versions/{id}/comments", v.getId()).header("Authorization", bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions changeStatus(String token, String commentId, String body) throws Exception {
        return mvc.perform(patch("/api/v1/comments/{id}/status", commentId).header("Authorization", bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String id(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asString();
    }
}
