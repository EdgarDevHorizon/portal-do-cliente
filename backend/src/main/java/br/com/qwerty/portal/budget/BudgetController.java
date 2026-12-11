package br.com.qwerty.portal.budget;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.qwerty.portal.budget.BudgetService.BudgetChange;
import br.com.qwerty.portal.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Orcamento do projeto. GET: ADMIN e CLIENT incluido no projeto (STAFF 404).
 * PUT: so ADMIN; cada chamada grava uma nova revisao (aprovado so muda por aditivo).
 */
@RestController
@RequestMapping("/api/v1/projects/{projectId}/budget")
public class BudgetController {

    private final BudgetService service;

    public BudgetController(BudgetService service) {
        this.service = service;
    }

    @GetMapping
    public BudgetView get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID projectId) {
        return service.get(user, projectId);
    }

    @PutMapping
    public BudgetView save(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID projectId,
                           @Valid @RequestBody SaveBudgetRequest r) {
        return service.save(user, projectId, new BudgetChange(r.amountCents(), r.description(), r.status(),
                r.approvedOn(), r.note(), r.expectedRevision()));
    }

    /**
     * expectedRevision: numero da revisao que o app tinha na tela (0 quando nao havia orcamento).
     * note: motivo do aditivo ou da revisao (opcional).
     */
    public record SaveBudgetRequest(@Positive long amountCents, @NotBlank @Size(max = 4000) String description,
                                    @NotNull BudgetStatus status, LocalDate approvedOn,
                                    @Size(max = 1000) String note, Integer expectedRevision) {
    }
}
