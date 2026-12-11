package br.com.qwerty.portal.deliverable;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** DTOs de entregaveis e versoes (espelhados em mobile/src/api/types.ts). */
public final class DeliverableViews {

    private DeliverableViews() {
    }

    /**
     * latestVersion*: ultima versao, inclusive rascunho. So a equipe recebe; para o cliente sao null.
     */
    public record DeliverableView(UUID id, UUID projectId, UUID stageId, String title, String description,
                                  MediaKind mediaKind, DeliverableReviewStatus reviewStatus, UUID currentVersionId,
                                  Integer currentVersionNumber, UUID approvedVersionId, LocalDate dueDate,
                                  UUID latestVersionId, Integer latestVersionNumber,
                                  VersionReviewStatus latestVersionStatus) {
    }

    public record VersionView(UUID id, UUID projectId, UUID deliverableId, String deliverableTitle,
                              MediaKind mediaKind, int versionNumber, VersionReviewStatus reviewStatus,
                              ProcessingStatus processingStatus, boolean current, Long durationMs, Double fps,
                              Integer width, Integer height, int openCommentsCount, String sha256, long sizeBytes,
                              String mimeType, String originalFilename, String changeNotes, Instant publishedAt,
                              Instant createdAt) {
    }

    /** kind = VIDEO (hlsUrl: HLS no Stream, MP4 assinado no modo local) ou IMAGE. */
    public record PlaybackView(String kind, String hlsUrl, String imageUrl, Integer width, Integer height,
                               Instant expiresAt) {

        public static PlaybackView video(String url, Instant expiresAt) {
            return new PlaybackView("VIDEO", url, null, null, null, expiresAt);
        }

        public static PlaybackView image(String url, int width, int height, Instant expiresAt) {
            return new PlaybackView("IMAGE", null, url, width, height, expiresAt);
        }
    }
}
