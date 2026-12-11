package br.com.qwerty.portal.security;

import static br.com.qwerty.portal.support.TestData.bearer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.support.IntegrationTest;
import br.com.qwerty.portal.support.TestData;

/** O backend so aceita tokens assinados com o segredo, do emissor certo, com exp presente e no futuro. */
@IntegrationTest
class JwtValidationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TestData data;
    @Autowired
    JwtProperties properties;

    private String sign(String secret, String issuer, Instant expiresAt, UserAccount user) {
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(
                new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(user.getId().toString())
                .issuedAt(Instant.now().minus(Duration.ofHours(2)));
        if (expiresAt != null) {
            claims.expiresAt(expiresAt);
        }
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build()))
                .getTokenValue();
    }

    private void expect401(String token) throws Exception {
        mvc.perform(get("/api/v1/me").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));
    }

    @Test
    void tokenValidoFunciona() throws Exception {
        UserAccount user = data.admin();
        String token = sign(properties.secret(), properties.issuer(), Instant.now().plusSeconds(600), user);
        mvc.perform(get("/api/v1/me").header("Authorization", bearer(token))).andExpect(status().isOk());
    }

    @Test
    void tokenExpiradoERecusado() throws Exception {
        UserAccount user = data.admin();
        expect401(sign(properties.secret(), properties.issuer(), Instant.now().minus(Duration.ofMinutes(10)), user));
    }

    @Test
    void tokenSemExpiracaoERecusado() throws Exception {
        UserAccount user = data.admin();
        expect401(sign(properties.secret(), properties.issuer(), null, user));
    }

    @Test
    void tokenAssinadoComOutroSegredoERecusado() throws Exception {
        UserAccount user = data.admin();
        expect401(sign("outro-segredo-qualquer-com-mais-de-32-bytes-xyz", properties.issuer(),
                Instant.now().plusSeconds(600), user));
    }

    @Test
    void tokenDeOutroEmissorERecusado() throws Exception {
        UserAccount user = data.admin();
        expect401(sign(properties.secret(), "outro-emissor", Instant.now().plusSeconds(600), user));
    }

    @Test
    void tokenSemAssinaturaERecusado() throws Exception {
        UserAccount user = data.admin();
        String valid = sign(properties.secret(), properties.issuer(), Instant.now().plusSeconds(600), user);
        String[] parts = valid.split("\\.");
        String header = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8));
        expect401(header + "." + parts[1] + ".");
    }

    @Test
    void contentTypeNaoSuportadoNoLoginDevolve415ENao500() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("unsupported_media_type"));
    }
}
