package com.jobtrackr.auth.web.dto;

import com.jobtrackr.auth.service.AuthService.AuthSession;
import java.time.Instant;

/** The refresh token is deliberately absent: it travels only in an HttpOnly cookie that JavaScript can't read. */
public record AuthResponse(String accessToken, String tokenType, Instant expiresAt, UserResponse user) {

    public static AuthResponse from(AuthSession session) {
        return new AuthResponse(session.accessToken().value(), "Bearer", session.accessToken().expiresAt(),
                UserResponse.from(session.user()));
    }
}
