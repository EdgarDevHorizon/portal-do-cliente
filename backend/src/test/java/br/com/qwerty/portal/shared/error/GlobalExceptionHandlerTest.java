package br.com.qwerty.portal.shared.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import br.com.qwerty.portal.project.Project;

/** Conflito de @Version (gravacoes simultaneas) e erro do cliente da API (409), nao erro interno (500). */
class GlobalExceptionHandlerTest {

    @Test
    void conflitoDeVersaoViraHttp409() {
        var problem = new GlobalExceptionHandler()
                .handleOptimisticLock(new ObjectOptimisticLockingFailureException(Project.class, UUID.randomUUID()));
        assertThat(problem.getStatus()).isEqualTo(409);
        assertThat(problem.getProperties()).containsEntry("code", "concurrent_update");
    }
}
