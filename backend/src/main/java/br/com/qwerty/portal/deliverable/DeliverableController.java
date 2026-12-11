package br.com.qwerty.portal.deliverable;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import br.com.qwerty.portal.deliverable.DeliverableService.NewDeliverable;
import br.com.qwerty.portal.deliverable.DeliverableViews.DeliverableView;
import br.com.qwerty.portal.deliverable.DeliverableViews.PlaybackView;
import br.com.qwerty.portal.deliverable.DeliverableViews.VersionView;
import br.com.qwerty.portal.deliverable.VersionService.UploadMeta;
import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.storage.DownloadLink;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/v1")
public class DeliverableController {

    private final DeliverableService deliverables;
    private final VersionService versions;

    public DeliverableController(DeliverableService deliverables, VersionService versions) {
        this.deliverables = deliverables;
        this.versions = versions;
    }

    @GetMapping("/projects/{projectId}/deliverables")
    public List<DeliverableView> list(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID projectId) {
        return deliverables.list(user, projectId);
    }

    @PostMapping("/projects/{projectId}/deliverables")
    @ResponseStatus(HttpStatus.CREATED)
    public DeliverableView create(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID projectId,
                                  @Valid @RequestBody CreateDeliverableRequest r) {
        return deliverables.create(user, projectId,
                new NewDeliverable(r.title(), r.description(), r.mediaKind(), r.stageId(), r.dueDate()));
    }

    @GetMapping("/deliverables/{deliverableId}/versions")
    public List<VersionView> versions(@AuthenticationPrincipal AuthenticatedUser user,
                                      @PathVariable UUID deliverableId) {
        return deliverables.listVersions(user, deliverableId);
    }

    /** Upload multipart pela equipe. A versao nasce como rascunho (DRAFT): o cliente nao a ve. */
    @PostMapping(path = "/deliverables/{deliverableId}/versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public VersionView upload(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID deliverableId,
                              @RequestPart("file") MultipartFile file,
                              @RequestParam(required = false) String changeNotes,
                              @RequestParam(required = false) Long durationMs,
                              @RequestParam(required = false) Double fps,
                              @RequestParam(required = false) Integer width,
                              @RequestParam(required = false) Integer height) {
        return versions.upload(user, deliverableId, file, new UploadMeta(changeNotes, durationMs, fps, width, height));
    }

    @GetMapping("/versions/{versionId}")
    public VersionView version(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID versionId) {
        return deliverables.getVersion(user, versionId);
    }

    @GetMapping("/versions/{versionId}/playback")
    public PlaybackView playback(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID versionId) {
        return versions.playback(user, versionId);
    }

    /** Arquivo final, so depois da aprovacao: devolve uma URL assinada e registra o download. */
    @GetMapping("/versions/{versionId}/download")
    public DownloadLink download(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID versionId) {
        return versions.download(user, versionId);
    }

    @PostMapping("/versions/{versionId}/publish")
    public VersionView publish(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID versionId) {
        return versions.publish(user, versionId);
    }

    public record CreateDeliverableRequest(@NotBlank @Size(max = 200) String title,
                                           @Size(max = 4000) String description,
                                           @NotNull MediaKind mediaKind,
                                           UUID stageId,
                                           LocalDate dueDate) {
    }
}
