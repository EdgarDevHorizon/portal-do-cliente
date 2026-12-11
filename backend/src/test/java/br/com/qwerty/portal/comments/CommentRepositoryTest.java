package br.com.qwerty.portal.comments;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import br.com.qwerty.portal.support.IntegrationTest;

/** Usa o MongoDB embutido (flapdoodle). */
@IntegrationTest
class CommentRepositoryTest {

    @Autowired
    CommentRepository comments;

    @Test
    void timelineFiltraPorClienteOrdenaPorTempoEEscondeNotasInternasDoCliente() {
        UUID clientA = UUID.randomUUID();
        UUID clientB = UUID.randomUUID();
        UUID project = UUID.randomUUID();
        UUID deliverable = UUID.randomUUID();
        UUID version = UUID.randomUUID();
        UUID author = UUID.randomUUID();
        Instant now = Instant.now();

        comments.save(CommentDocument.root(clientA, project, deliverable, version, author, "Trocar a trilha",
                CommentVisibility.CLIENT, Anchor.timecode(83_420), now));
        CommentDocument first = comments.save(CommentDocument.root(clientA, project, deliverable, version, author,
                "Cortar a abertura", CommentVisibility.CLIENT, Anchor.timecode(1_000), now));
        comments.save(CommentDocument.root(clientA, project, deliverable, version, author, "Nota interna",
                CommentVisibility.INTERNAL, Anchor.timecode(5_000), now));
        // mesmo versionId com outro cliente: nunca deve aparecer para o cliente A
        comments.save(CommentDocument.root(clientB, project, deliverable, version, author, "Outro cliente",
                CommentVisibility.CLIENT, Anchor.timecode(2_000), now));

        List<CommentDocument> staffView = comments
                .findByClientIdAndVersionIdAndDeletedAtIsNullOrderByAnchorTimeMsAscCreatedAtAsc(
                        clientA.toString(), version.toString());
        assertThat(staffView).extracting(CommentDocument::getBody)
                .containsExactly("Cortar a abertura", "Nota interna", "Trocar a trilha");

        List<CommentDocument> clientView = comments
                .findByClientIdAndVersionIdAndVisibilityAndDeletedAtIsNullOrderByAnchorTimeMsAscCreatedAtAsc(
                        clientA.toString(), version.toString(), CommentVisibility.CLIENT);
        assertThat(clientView).extracting(CommentDocument::getBody)
                .containsExactly("Cortar a abertura", "Trocar a trilha");

        assertThat(comments.findByIdAndClientIdAndDeletedAtIsNull(first.getId(), clientB.toString())).isEmpty();
        assertThat(comments.findByIdAndClientIdAndDeletedAtIsNull(first.getId(), clientA.toString())).isPresent();
    }

    @Test
    void respostaHerdaTenantEVersaoENaoTemStatus() {
        UUID client = UUID.randomUUID();
        CommentDocument root = comments.save(CommentDocument.root(client, UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), "Pin no logo", CommentVisibility.CLIENT,
                Anchor.point(0.731, 0.284), Instant.now()));
        CommentDocument reply = comments.save(root.reply(UUID.randomUUID(), "Ajustado na v2",
                CommentVisibility.CLIENT, Instant.now()));

        assertThat(reply.getClientId()).isEqualTo(root.getClientId());
        assertThat(reply.getVersionId()).isEqualTo(root.getVersionId());
        assertThat(reply.getStatus()).isNull();
        assertThat(root.getStatus()).isEqualTo(CommentStatus.OPEN);
        assertThat(comments.findByClientIdAndParentIdAndDeletedAtIsNullOrderByCreatedAtAsc(client.toString(),
                root.getId())).hasSize(1);
    }
}
