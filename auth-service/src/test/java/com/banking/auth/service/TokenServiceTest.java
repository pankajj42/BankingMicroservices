package com.banking.auth.service;

import com.banking.auth.config.AppProperties;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.SecurityContext;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class TokenServiceTest {

    private TokenService tokenService;
    private NimbusJwtDecoder decoder;

    @BeforeEach
    void setUp() throws Exception {
        RSAKey rsaKey = new RSAKeyGenerator(2048).generate();

        var jwkSource = new ImmutableJWKSet<>(new JWKSet(rsaKey));
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(jwkSource);

        AppProperties props = new AppProperties();
        props.getJwt().setExpirySeconds(3600);
        props.getJwt().setIssuer("http://localhost:8081");

        tokenService = new TokenService(encoder, props);

        decoder = NimbusJwtDecoder.withPublicKey(rsaKey.toRSAPublicKey()).build();
    }

    @Test
    void issueAccessToken_containsExpectedClaims() {
        UUID userId = UUID.randomUUID();
        String email = "test@example.com";

        String token = tokenService.issueAccessToken(userId, email);
        Jwt jwt = decoder.decode(token);

        assertThat(jwt.getSubject()).isEqualTo(userId.toString());
        assertThat(jwt.<String>getClaim("email")).isEqualTo(email);
        // getIssuer() returns URL; compare as string to avoid URL equality subtleties
        assertThat(jwt.getIssuer().toString()).isEqualTo("http://localhost:8081");
        assertThat(jwt.<String>getClaim("token_type")).isEqualTo("access");
        assertThat(jwt.getExpiresAt()).isNotNull();
        assertThat(jwt.getExpiresAt()).isAfter(jwt.getIssuedAt());
    }

    @Test
    void issueAccessToken_expiresAfterConfiguredSeconds() {
        UUID userId = UUID.randomUUID();
        String token = tokenService.issueAccessToken(userId, "u@e.com");

        Jwt jwt = decoder.decode(token);
        assertThat(jwt.getExpiresAt()).isNotNull();
        assertThat(jwt.getIssuedAt()).isNotNull();
        long durationSeconds = jwt.getExpiresAt().getEpochSecond() - jwt.getIssuedAt().getEpochSecond();

        assertThat(durationSeconds).isEqualTo(3600);
    }

}

