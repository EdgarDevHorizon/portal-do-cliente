package br.com.qwerty.portal.approval;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.qwerty.portal.approval.ApprovalService.DecisionInput;
import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.shared.web.IdempotencyKeys;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/v1")
public class ApprovalController {

    private final ApprovalService service;

    public ApprovalController(ApprovalService service) {
        this.service = service;
    }

    /**
     * Aprova ou pede ajustes. Idempotency-Key obrigatoria: repetir a mesma chave devolve o mesmo
     * registro (201) sem gravar outro.
     */
    @PostMapping("/versions/{versionId}/decision")
    @ResponseStatus(HttpStatus.CREATED)
    public ApprovalResponse decide(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID versionId,
                                   @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
                                   @Valid @RequestBody DecisionRequest r) {
        String key = IdempotencyKeys.validate(idempotencyKey);
        DecisionInput input = new DecisionInput(r.decision(), r.note(), Boolean.TRUE.equals(r.acknowledgedOpenComments()));
        try {
            return ApprovalResponse.of(service.decide(user, versionId, input, key));
        } catch (DataIntegrityViolationException e) {
            // Corrida com a mesma chave: o outro envio gravou primeiro. Devolve o registro dele.
            return service.findReplay(user, versionId, key).map(ApprovalResponse::of).orElseThrow(() -> e);
        }
    }

    @GetMapping("/deliverables/{deliverableId}/approvals")
    public List<ApprovalResponse> history(@AuthenticationPrincipal AuthenticatedUser user,
                                          @PathVariable UUID deliverableId) {
        return service.history(user, deliverableId).stream().map(ApprovalResponse::of).toList();
    }

    public record DecisionRequest(@NotNull Decision decision, @Size(max = 2000) String note,
                                  Boolean acknowledgedOpenComments) {
    }

    /** IP e user-agent ficam so no banco (prova da aprovacao); nao saem na API. */
    public record ApprovalResponse(UUID id, UUID deliverableId, UUID versionId, int versionNumber, Decision decision,
                                   UUID decidedBy, String decidedByName, Instant decidedAt, String assetSha256,
                                   String note, int openCommentsCount, boolean acknowledgedOpenComments) {
        static ApprovalResponse of(ApprovalRecord a) {
            return new ApprovalResponse(a.id(), a.deliverableId(), a.versionId(), a.versionNumber(), a.decision(),
                    a.decidedBy(), a.decidedByName(), a.decidedAt(), a.assetSha256(), a.note(),
                    a.openCommentsCount(), a.acknowledgedOpenComments());
        }
    }
}
