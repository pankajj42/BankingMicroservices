package com.banking.auth.dto.response;

public record AuthTokenResponse(
        String accessToken,
        String tokenType,
        long expiresIn
) {
    public static AuthTokenResponse accessOnly(String accessToken, long expiresIn) {
        return new AuthTokenResponse(accessToken, "Bearer", expiresIn);
    }
}

