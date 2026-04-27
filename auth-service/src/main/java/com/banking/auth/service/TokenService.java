package com.banking.auth.service;

import com.banking.auth.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TokenService {

    private final NimbusJwtEncoder jwtEncoder;
    private final AppProperties appProperties;

    public long getAccessTokenTtlSeconds() {
        return appProperties.getJwt().getExpirySeconds();
    }

    public String issueAccessToken(UUID userId, String email) {
        return issueToken(userId, email, appProperties.getJwt().getExpirySeconds());
    }

    private String issueToken(UUID userId, String email, long expirySeconds) {
        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(appProperties.getJwt().getIssuer())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(expirySeconds))
                .subject(userId.toString())
                .claim("email", email)
                .claim("token_type", "access")
                .build();

        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();

        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}

