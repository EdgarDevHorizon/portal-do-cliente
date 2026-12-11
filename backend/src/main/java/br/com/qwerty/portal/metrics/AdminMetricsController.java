package br.com.qwerty.portal.metrics;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.qwerty.portal.security.AuthenticatedUser;
import br.com.qwerty.portal.shared.error.ApiException;

/** Painel de rendimentos: so ADMIN. Para STAFF e CLIENT a rota nao existe (404). */
@RestController
@RequestMapping("/api/v1/admin/metrics")
public class AdminMetricsController {

    private final AdminMetricsService service;

    public AdminMetricsController(AdminMetricsService service) {
        this.service = service;
    }

    @GetMapping
    public AdminMetrics get(@AuthenticationPrincipal AuthenticatedUser user) {
        if (!user.isAdmin()) {
            throw ApiException.notFound();
        }
        return service.compute();
    }
}
