package br.com.qwerty.portal.deliverable;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import br.com.qwerty.portal.activity.ActivityFeedService;
import br.com.qwerty.portal.audit.AuditEvent;
import br.com.qwerty.portal.audit.AuditService;
import br.com.qwerty.portal.deliverable.DeliverableAccess.DeliverableContext;
import br.com.qwerty.portal.deliverable.DeliverableAccess.VersionContext;
import br.com.qwerty.portal.deliverable.DeliverableVersion.Media;
import br.com.qwerty.portal.deliverable.DeliverableViews.PlaybackView;
import br.com.qwerty.portal.deliverable.DeliverableViews.VersionView;
import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.shared.error.ApiException;
import br.com.qwerty.portal.storage.DownloadLink;
import br.com.qwerty.portal.storage.SignedUrl;
import br.com.qwerty.portal.storage.StorageProperties;
import br.com.qwerty.portal.storage.StorageProvider;
import br.com.qwerty.portal.storage.StoredObject;
import br.com.qwerty.portal.storage.VideoProvider;
import br.com.qwerty.portal.storage.VideoProvider.VideoUpload;

/**
 * Upload, publicacao e reproducao de versoes.
 * O arquivo e gravado antes da transacao (uploads grandes nao seguram trava no banco); se a
 * transacao falhar, o arquivo orfao e apagado. O SHA-256 e calculado pelo servidor durante a gravacao.
 */
@Service
public class VersionService {

    static final long MAX_DURATION_MS = 24L * 3600 * 1000;

    private final DeliverableAccess access;
    private final DeliverableRepository deliverables;
    private final VersionRepository versions;
    private final DeliverableService deliverableService;
    private final StorageProvider storage;
    private final VideoProvider video;
    private final StorageProperties storageProperties;
    private final AuditService audit;
    private final ActivityFeedService feed;
    private final TransactionTemplate tx;
    private final Clock clock;

    public VersionService(DeliverableAccess access, DeliverableRepository deliverables, VersionRepository versions,
                          DeliverableService deliverableService, StorageProvider storage, VideoProvider video,
                          StorageProperties storageProperties, AuditService audit, ActivityFeedService feed,
                          PlatformTransactionManager txManager, Clock clock) {
        this.access = access;
        this.deliverables = deliverables;
        this.versions = versions;
        this.deliverableService = deliverableService;
        this.storage = storage;
        this.video = video;
        this.storageProperties = storageProperties;
        this.audit = audit;
        this.feed = feed;
        this.tx = new TransactionTemplate(txManager);
        this.clock = clock;
    }

    public VersionView upload(AuthenticatedUser user, UUID deliverableId, MultipartFile file, UploadMeta meta) {
        DeliverableContext ctx = access.requireDeliverable(user, deliverableId);
        DeliverableAccess.requireStaff(user);
        Deliverable d = ctx.deliverable();
        if (meta.changeNotes() != null && meta.changeNotes().length() > 2000) {
            throw ApiException.unprocessable("invalid_change_notes", "changeNotes aceita ate 2000 caracteres");
        }
        if (file == null || file.isEmpty()) {
            throw ApiException.unprocessable("empty_file", "Envie um arquivo nao vazio");
        }
        String mime = normalizeMime(file.getContentType());
        if (!d.getMediaKind().accepts(mime)) {
            throw ApiException.unprocessable("unsupported_file_type",
                    "Tipos aceitos para este entregavel: " + String.join(", ", d.getMediaKind().mimeTypes()));
        }
        Media media = inspect(d.getMediaKind(), mime, file, meta);

        UUID versionId = UUID.randomUUID();
        String key = "clients/%s/projects/%s/deliverables/%s/%s.%s".formatted(d.getClientId(), d.getProjectId(),
                d.getId(), versionId, extension(mime));
        String provider;
        String storageKey;
        String streamUid;
        long size;
        String sha256;
        boolean ready;
        try (InputStream in = file.getInputStream()) {
            if (d.getMediaKind() == MediaKind.VIDEO) {
                VideoUpload up = video.upload(key, in, mime);
                provider = video.name();
                storageKey = up.storageKey();
                streamUid = up.streamUid();
                size = up.sizeBytes();
                sha256 = up.sha256();
                ready = up.ready();
            } else {
                StoredObject stored = storage.put(key, in);
                provider = storage.name();
                storageKey = stored.key();
                streamUid = null;
                size = stored.sizeBytes();
                sha256 = stored.sha256();
                ready = true;
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao gravar o arquivo da versao", e);
        }

        try {
            return tx.execute(status -> {
                Deliverable locked = deliverables.lockById(d.getId(), d.getClientId())
                        .orElseThrow(ApiException::notFound);
                int number = versions.maxVersionNumber(locked.getId()) + 1;
                DeliverableVersion v = versions.save(new DeliverableVersion(versionId, locked, number,
                        ready ? ProcessingStatus.READY : ProcessingStatus.PROCESSING, provider, storageKey, streamUid,
                        safeFilename(file.getOriginalFilename()), mime, size, sha256, media,
                        blankToNull(meta.changeNotes()), user.id()));
                audit.record(AuditEvent.byUser(user.id(), "version", v.getId(), "uploaded")
                        .withClient(v.getClientId()).withProject(v.getProjectId())
                        .withAfter(Map.of("versionNumber", number, "sha256", sha256, "sizeBytes", size)));
                feed.publishInternal(ctx.project(), user, "version_uploaded",
                        "Rascunho v" + number + " de " + locked.getTitle() + " enviado",
                        Map.of("deliverableId", locked.getId().toString(), "versionId", v.getId().toString()));
                return deliverableService.toView(locked, v);
            });
        } catch (RuntimeException e) {
            if (storageKey != null) {
                storage.delete(storageKey);
            }
            throw e;
        }
    }

    /**
     * Envia o rascunho para revisao do cliente: vira a versao atual e a anterior fica SUPERSEDED
     * (uma versao ja aprovada continua APPROVED; a aprovacao antiga segue valida e ligada a ela).
     */
    @Transactional
    public VersionView publish(AuthenticatedUser user, UUID versionId) {
        VersionContext ctx = access.requireVersion(user, versionId);
        DeliverableAccess.requireStaff(user);
        Deliverable d = deliverables.lockById(ctx.deliverable().getId(), ctx.project().getClientId())
                .orElseThrow(ApiException::notFound);
        DeliverableVersion v = versions.findByIdAndClientId(versionId, d.getClientId())
                .orElseThrow(ApiException::notFound);
        if (!v.isDraft()) {
            throw ApiException.conflict("already_published", "Esta versao ja foi publicada");
        }
        if (v.getProcessingStatus() != ProcessingStatus.READY) {
            throw ApiException.unprocessable("version_not_ready", "O arquivo ainda esta sendo processado");
        }
        if (d.getCurrentVersionId() != null) {
            DeliverableVersion previous = versions.findByIdAndClientId(d.getCurrentVersionId(), d.getClientId())
                    .orElseThrow(() -> new IllegalStateException("Versao atual inexistente"));
            if (previous.getVersionNumber() > v.getVersionNumber()) {
                throw ApiException.conflict("version_outdated", "Ja existe uma versao mais nova publicada");
            }
            if (previous.getReviewStatus() != VersionReviewStatus.APPROVED) {
                previous.supersede();
            }
        }
        v.publish(user.id(), clock.instant());
        d.publish(v.getId());
        audit.record(AuditEvent.byUser(user.id(), "version", v.getId(), "published")
                .withClient(d.getClientId()).withProject(d.getProjectId())
                .withAfter(Map.of("versionNumber", v.getVersionNumber(), "sha256", v.getSha256()))
                .visibleToClient());
        feed.publishForClient(ctx.project(), user, "version_published",
                "Nova versao para revisar: " + d.getTitle() + " v" + v.getVersionNumber(),
                Map.of("deliverableId", d.getId().toString(), "versionId", v.getId().toString(),
                        "versionNumber", v.getVersionNumber()));
        return deliverableService.toView(d, v);
    }

    @Transactional(readOnly = true)
    public PlaybackView playback(AuthenticatedUser user, UUID versionId) {
        VersionContext ctx = access.requireVersion(user, versionId);
        DeliverableVersion v = ctx.version();
        if (v.getProcessingStatus() != ProcessingStatus.READY) {
            throw ApiException.unprocessable("version_not_ready", "O arquivo ainda esta sendo processado");
        }
        if (ctx.deliverable().getMediaKind() == MediaKind.VIDEO) {
            SignedUrl url = v.getStreamUid() != null
                    ? video.playbackUrl(v.getStorageKey(), v.getStreamUid(), v.getMimeType(),
                            storageProperties.videoUrlTtl())
                    : storage.signedUrl(v.getStorageKey(), v.getMimeType(), storageProperties.videoUrlTtl());
            return PlaybackView.video(url.url(), url.expiresAt());
        }
        SignedUrl url = storage.signedUrl(v.getStorageKey(), v.getMimeType(), storageProperties.imageUrlTtl());
        return PlaybackView.image(url.url(), v.getWidth(), v.getHeight(), url.expiresAt());
    }

    /**
     * Download do arquivo original da versao aprovada (cliente do projeto e equipe com acesso).
     * Antes da aprovacao: 409 version_not_approved. Cada link gerado entra na auditoria.
     */
    @Transactional
    public DownloadLink download(AuthenticatedUser user, UUID versionId) {
        VersionContext ctx = access.requireVersion(user, versionId);
        DeliverableVersion v = ctx.version();
        if (v.getReviewStatus() != VersionReviewStatus.APPROVED) {
            throw ApiException.conflict("version_not_approved", "O download fica liberado depois da aprovacao");
        }
        if (v.getStorageKey() == null) {
            throw ApiException.unprocessable("download_unavailable",
                    "O arquivo desta versao esta so no provedor de video");
        }
        SignedUrl url = storage.signedUrl(v.getStorageKey(), v.getMimeType(),
                ctx.deliverable().getMediaKind() == MediaKind.VIDEO ? storageProperties.videoUrlTtl()
                        : storageProperties.imageUrlTtl());
        audit.record(AuditEvent.byUser(user.id(), "version", v.getId(), "downloaded")
                .withClient(v.getClientId()).withProject(v.getProjectId())
                .withAfter(Map.of("versionNumber", v.getVersionNumber(), "sha256", v.getSha256())));
        return DownloadLink.of(url, v.getOriginalFilename());
    }

    private static Media inspect(MediaKind kind, String mime, MultipartFile file, UploadMeta meta) {
        try (InputStream in = file.getInputStream()) {
            if (!MediaInspector.matches(kind, mime, in)) {
                throw ApiException.unprocessable("invalid_file", "O conteudo do arquivo nao corresponde ao tipo " + mime);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (kind == MediaKind.IMAGE) {
            int[] size;
            try (InputStream in = file.getInputStream()) {
                size = MediaInspector.imageSize(in);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            Integer w = size != null ? Integer.valueOf(size[0]) : meta.width();
            Integer h = size != null ? Integer.valueOf(size[1]) : meta.height();
            if (w == null || h == null || w <= 0 || h <= 0) {
                throw ApiException.unprocessable("missing_dimensions",
                        "Informe width e height (nao foi possivel ler as dimensoes da imagem)");
            }
            return new Media(null, null, w, h);
        }
        // Video: sem ffmpeg no servidor, duracao e fps vem da equipe (no Stream, o webhook confirma).
        if (meta.durationMs() == null || meta.durationMs() <= 0 || meta.durationMs() > MAX_DURATION_MS) {
            throw ApiException.unprocessable("invalid_duration", "Informe durationMs (duracao do video em ms)");
        }
        if (meta.fps() != null && (meta.fps() <= 0 || meta.fps() > 240)) {
            throw ApiException.unprocessable("invalid_fps", "fps deve estar entre 0 e 240");
        }
        if ((meta.width() != null && meta.width() <= 0) || (meta.height() != null && meta.height() <= 0)) {
            throw ApiException.unprocessable("invalid_dimensions", "width e height devem ser positivos");
        }
        return new Media(meta.durationMs(), meta.fps(), meta.width(), meta.height());
    }

    static String normalizeMime(String contentType) {
        if (contentType == null) {
            return "";
        }
        int semi = contentType.indexOf(';');
        return (semi >= 0 ? contentType.substring(0, semi) : contentType).trim().toLowerCase(Locale.ROOT);
    }

    private static String extension(String mime) {
        return switch (mime) {
            case "video/mp4" -> "mp4";
            case "video/quicktime" -> "mov";
            case "video/webm" -> "webm";
            case "image/png" -> "png";
            case "image/jpeg" -> "jpg";
            case "image/webp" -> "webp";
            case "application/pdf" -> "pdf";
            default -> "bin";
        };
    }

    /** Nome original so para exibicao: sem caminho, sem caracteres de controle, ate 300 caracteres. */
    static String safeFilename(String original) {
        if (original == null || original.isBlank()) {
            return "arquivo";
        }
        String name = original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("\\p{Cntrl}", "").trim();
        if (name.isEmpty()) {
            return "arquivo";
        }
        return name.length() > 300 ? name.substring(name.length() - 300) : name;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public record UploadMeta(String changeNotes, Long durationMs, Double fps, Integer width, Integer height) {
    }

}
