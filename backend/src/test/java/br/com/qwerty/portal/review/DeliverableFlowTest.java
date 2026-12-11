package br.com.qwerty.portal.review;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;
import br.com.qwerty.portal.tenancy.Client;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Criterios de aceite da S3 testaveis sem servico externo: a equipe cria o entregavel e sobe a versao,
 * o servidor calcula o SHA-256, o cliente nao ve o rascunho, a publicacao libera a versao e a URL de
 * reproducao e assinada, de vida curta, e nao funciona adulterada.
 */
@IntegrationTest
class DeliverableFlowTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;
    @Autowired
    ObjectMapper json;

    Project project;
    String staffToken;
    String clientToken;

    @BeforeEach
    void setUp() throws Exception {
        Client client = data.client("Entregas");
        project = data.project(client);
        UserAccount staff = data.staff();
        UserAccount clientUser = data.clientUser(client);
        data.link(project, staff, false);
        data.link(project, clientUser, true);
        staffToken = data.tokenFor(staff);
        clientToken = data.tokenFor(clientUser);
    }

    @Test
    void uploadCalculaHashRascunhoFicaOcultoEPublicacaoLiberaParaOCliente() throws Exception {
        String deliverableId = createDeliverable("Layout da home", "IMAGE");
        byte[] png = Uploads.png(40, 30);

        JsonNode v1 = read(mvc.perform(multipart("/api/v1/deliverables/{id}/versions", deliverableId)
                        .file(new MockMultipartFile("file", "home.png", "image/png", png))
                        .param("changeNotes", "Primeira versao")
                        .header("Authorization", bearer(staffToken)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionNumber").value(1))
                .andExpect(jsonPath("$.reviewStatus").value("DRAFT"))
                .andExpect(jsonPath("$.width").value(40))
                .andExpect(jsonPath("$.height").value(30))
                .andExpect(jsonPath("$.sizeBytes").value(png.length))
                .andReturn().getResponse().getContentAsString());
        assertThat(v1.get("sha256").asString()).isEqualTo(Uploads.sha256(png));
        String v1Id = v1.get("id").asString();

        // Rascunho: o cliente nao ve o entregavel, a versao, o playback nem os comentarios.
        mvc.perform(get("/api/v1/projects/{id}/deliverables", project.getId())
                        .header("Authorization", bearer(clientToken)))
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/v1/versions/{id}", v1Id).header("Authorization", bearer(clientToken)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/versions/{id}/playback", v1Id).header("Authorization", bearer(clientToken)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/deliverables/{id}/versions", deliverableId)
                        .header("Authorization", bearer(clientToken)))
                .andExpect(status().isNotFound());
        // A equipe ve o rascunho como ultima versao.
        mvc.perform(get("/api/v1/projects/{id}/deliverables", project.getId())
                        .header("Authorization", bearer(staffToken)))
                .andExpect(jsonPath("$[0].latestVersionId").value(v1Id))
                .andExpect(jsonPath("$[0].latestVersionStatus").value("DRAFT"))
                .andExpect(jsonPath("$[0].currentVersionId").isEmpty());

        mvc.perform(post("/api/v1/versions/{id}/publish", v1Id).header("Authorization", bearer(clientToken)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/versions/{id}/publish", v1Id).header("Authorization", bearer(staffToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("IN_REVIEW"))
                .andExpect(jsonPath("$.current").value(true));
        mvc.perform(post("/api/v1/versions/{id}/publish", v1Id).header("Authorization", bearer(staffToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("already_published"));

        mvc.perform(get("/api/v1/projects/{id}/deliverables", project.getId())
                        .header("Authorization", bearer(clientToken)))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].currentVersionId").value(v1Id))
                .andExpect(jsonPath("$[0].currentVersionNumber").value(1))
                .andExpect(jsonPath("$[0].reviewStatus").value("IN_REVIEW"))
                .andExpect(jsonPath("$[0].latestVersionId").isEmpty());
        mvc.perform(get("/api/v1/versions/{id}", v1Id).header("Authorization", bearer(clientToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sha256").value(Uploads.sha256(png)))
                .andExpect(jsonPath("$.openCommentsCount").value(0));

        // Playback: URL assinada servida pela API, com o mesmo arquivo (hash confere) e suporte a Range.
        JsonNode playback = read(mvc.perform(get("/api/v1/versions/{id}/playback", v1Id)
                        .header("Authorization", bearer(clientToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("IMAGE"))
                .andExpect(jsonPath("$.width").value(40))
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString());
        String url = playback.get("imageUrl").asString();
        byte[] served = mvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(Uploads.sha256(served)).isEqualTo(Uploads.sha256(png));
        mvc.perform(get(url).header("Range", "bytes=0-3"))
                .andExpect(status().isPartialContent());

        // Assinatura adulterada, tipo trocado ou expiracao alterada: 404.
        mvc.perform(get(url.replaceAll("s=[^&]+", "s=AAAA"))).andExpect(status().isNotFound());
        mvc.perform(get(url.replaceAll("e=\\d+", "e=9999999999"))).andExpect(status().isNotFound());
        mvc.perform(get(url.replaceAll("e=\\d+", "e=1"))).andExpect(status().isNotFound());
    }

    @Test
    void novaVersaoPublicadaSubstituiAAnteriorEVideoExigeDuracao() throws Exception {
        String deliverableId = createDeliverable("Filme 60s", "VIDEO");
        mvc.perform(multipart("/api/v1/deliverables/{id}/versions", deliverableId)
                        .file(new MockMultipartFile("file", "filme.mp4", "video/mp4", Uploads.mp4()))
                        .header("Authorization", bearer(staffToken)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("invalid_duration"));

        String v1 = upload(deliverableId, Uploads.mp4());
        mvc.perform(post("/api/v1/versions/{id}/publish", v1).header("Authorization", bearer(staffToken)))
                .andExpect(status().isOk());
        String v2 = upload(deliverableId, Uploads.mp4());
        mvc.perform(post("/api/v1/versions/{id}/publish", v2).header("Authorization", bearer(staffToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versionNumber").value(2));

        mvc.perform(get("/api/v1/versions/{id}", v1).header("Authorization", bearer(clientToken)))
                .andExpect(jsonPath("$.reviewStatus").value("SUPERSEDED"))
                .andExpect(jsonPath("$.current").value(false));
        mvc.perform(get("/api/v1/versions/{id}", v2).header("Authorization", bearer(clientToken)))
                .andExpect(jsonPath("$.current").value(true))
                .andExpect(jsonPath("$.durationMs").value(90_000))
                .andExpect(jsonPath("$.fps").value(25.0));
        mvc.perform(get("/api/v1/versions/{id}/playback", v2).header("Authorization", bearer(clientToken)))
                .andExpect(jsonPath("$.kind").value("VIDEO"))
                .andExpect(jsonPath("$.hlsUrl").isNotEmpty());
        mvc.perform(get("/api/v1/deliverables/{id}/versions", deliverableId)
                        .header("Authorization", bearer(clientToken)))
                .andExpect(jsonPath("$", hasSize(2)));

        // Feed: o cliente ve a publicacao, mas nao o upload do rascunho.
        mvc.perform(get("/api/v1/projects/{id}/activity", project.getId())
                        .header("Authorization", bearer(clientToken)))
                .andExpect(jsonPath("$[*].type", hasItem("version_published")))
                .andExpect(jsonPath("$[*].type", not(hasItem("version_uploaded"))));
        mvc.perform(get("/api/v1/projects/{id}/activity", project.getId())
                        .header("Authorization", bearer(staffToken)))
                .andExpect(jsonPath("$[*].type", hasItem("version_uploaded")));
    }

    @Test
    void uploadRecusaTipoErradoConteudoFalsoEClienteNaoSobeArquivo() throws Exception {
        String deliverableId = createDeliverable("Thumb", "IMAGE");
        mvc.perform(multipart("/api/v1/deliverables/{id}/versions", deliverableId)
                        .file(new MockMultipartFile("file", "x.mp4", "video/mp4", Uploads.mp4()))
                        .header("Authorization", bearer(staffToken)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("unsupported_file_type"));
        mvc.perform(multipart("/api/v1/deliverables/{id}/versions", deliverableId)
                        .file(new MockMultipartFile("file", "x.png", "image/png", "<html>oi</html>".getBytes()))
                        .header("Authorization", bearer(staffToken)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("invalid_file"));
        mvc.perform(post("/api/v1/projects/{id}/deliverables", project.getId())
                        .header("Authorization", bearer(clientToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"X\",\"mediaKind\":\"IMAGE\"}"))
                .andExpect(status().isForbidden());
    }

    private String createDeliverable(String title, String kind) throws Exception {
        return read(mvc.perform(post("/api/v1/projects/{id}/deliverables", project.getId())
                        .header("Authorization", bearer(staffToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"%s\",\"mediaKind\":\"%s\"}".formatted(title, kind)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reviewStatus").value("AWAITING_UPLOAD"))
                .andReturn().getResponse().getContentAsString()).get("id").asString();
    }

    private String upload(String deliverableId, byte[] mp4) throws Exception {
        return read(mvc.perform(multipart("/api/v1/deliverables/{id}/versions", deliverableId)
                        .file(new MockMultipartFile("file", "filme.mp4", "video/mp4", mp4))
                        .param("durationMs", "90000").param("fps", "25")
                        .header("Authorization", bearer(staffToken)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asString();
    }

    private JsonNode read(String body) {
        return json.readTree(body);
    }
}
