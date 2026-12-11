package br.com.qwerty.portal.stage;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.stage.StageService.StageInput;
import br.com.qwerty.portal.stage.StageService.StageView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/v1")
public class StageController {

    private final StageService service;

    public StageController(StageService service) {
        this.service = service;
    }

    @GetMapping("/projects/{projectId}/stages")
    public List<StageView> list(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID projectId) {
        return service.list(user, projectId);
    }

    @PostMapping("/projects/{projectId}/stages")
    @ResponseStatus(HttpStatus.CREATED)
    public StageView create(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID projectId,
                            @Valid @RequestBody CreateStageRequest r) {
        return service.create(user, projectId,
                new StageInput(r.name(), r.status(), r.ownerId(), r.startDate(), r.dueDate(), r.clientVisible()));
    }

    @PostMapping("/projects/{projectId}/stages/template")
    @ResponseStatus(HttpStatus.CREATED)
    public List<StageView> applyTemplate(@AuthenticationPrincipal AuthenticatedUser user,
                                         @PathVariable UUID projectId) {
        return service.applyTemplate(user, projectId);
    }

    @PutMapping("/projects/{projectId}/stages/order")
    public List<StageView> reorder(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID projectId,
                                   @Valid @RequestBody ReorderRequest r) {
        return service.reorder(user, projectId, r.stageIds());
    }

    @PatchMapping("/stages/{stageId}")
    public StageView update(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID stageId,
                            @Valid @RequestBody UpdateStageRequest r) {
        return service.update(user, stageId,
                new StageInput(r.name(), r.status(), r.ownerId(), r.startDate(), r.dueDate(), r.clientVisible()));
    }

    @DeleteMapping("/stages/{stageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID stageId) {
        service.delete(user, stageId);
    }

    public record CreateStageRequest(@NotBlank @Size(max = 120) String name, StageStatus status, UUID ownerId,
                                     LocalDate startDate, LocalDate dueDate, Boolean clientVisible) {
    }

    /** Campos nulos ficam como estao. */
    public record UpdateStageRequest(@Size(max = 120) String name, StageStatus status, UUID ownerId,
                                     LocalDate startDate, LocalDate dueDate, Boolean clientVisible) {
    }

    public record ReorderRequest(@NotNull @Size(min = 1, max = StageService.MAX_STAGES) List<@NotNull UUID> stageIds) {
    }
}
