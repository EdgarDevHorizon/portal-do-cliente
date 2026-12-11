package br.com.qwerty.portal.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import br.com.qwerty.portal.shared.error.RateLimitedException;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;

/** Limite de tentativas no login: por e-mail e por IP, com 429 em problem+json e Retry-After. */
@IntegrationTest
class LoginRateLimitTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;
    @Autowired
    LoginRateLimiter.Limits limits;

    @Test
    void excessoDeTentativasNoMesmoEmailDevolve429ProblemJson() throws Exception {
        var user = data.clientUser(data.client("Limite"));
        String ip = "192.0.2." + (1 + (int) (Math.random() * 200));
        for (int i = 0; i < limits.perEmail(); i++) {
            login(user.getEmail(), "senha-errada", ip + i % 2).andExpect(status().isUnauthorized());
        }
        // Passou do limite: nem a senha certa entra, e outro IP nao ajuda.
        login(user.getEmail(), TestData.PASSWORD, "198.51.100.9")
                .andExpect(status().isTooManyRequests())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("rate_limited"))
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    void excessoDeTentativasDoMesmoIpDevolve429() throws Exception {
        String ip = "198.18.0." + (1 + (int) (Math.random() * 200));
        for (int i = 0; i < limits.perIp(); i++) {
            login(TestData.unique("ninguem") + "@x.test", "senha-errada", ip).andExpect(status().isUnauthorized());
        }
        login(TestData.unique("outro") + "@x.test", "senha-errada", ip)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("rate_limited"));
    }

    @Test
    void loginCertoZeraOContadorDoEmailEJanelaReabre() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-08T12:00:00Z"));
        Clock clock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now.get();
            }
        };
        LoginRateLimiter limiter = new LoginRateLimiter(new LoginRateLimiter.Limits(100, 2, Duration.ofMinutes(1)),
                clock);
        limiter.acquire("1.1.1.1", "a@a.test");
        limiter.acquire("1.1.1.1", "a@a.test");
        assertThatThrownBy(() -> limiter.acquire("1.1.1.1", "a@a.test"))
                .isInstanceOfSatisfying(RateLimitedException.class,
                        e -> assertThat(e.retryAfterSeconds()).isBetween(1L, 60L));
        now.set(now.get().plusSeconds(61));
        limiter.acquire("1.1.1.1", "a@a.test");
        limiter.succeeded("a@a.test");
        limiter.acquire("1.1.1.1", "a@a.test");
        limiter.acquire("1.1.1.1", "a@a.test");
    }

    private ResultActions login(String email, String password, String ip) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .with(r -> {
                    r.setRemoteAddr(ip);
                    return r;
                })
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }
}
