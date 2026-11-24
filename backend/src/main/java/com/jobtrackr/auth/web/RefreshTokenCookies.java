package com.jobtrackr.auth.web;

import com.jobtrackr.auth.security.SecurityProperties;
import com.jobtrackr.auth.service.RefreshTokenService.IssuedRefreshToken;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

/**
 * HttpOnly: invisible to JavaScript, so an XSS bug can't steal it.
 * SameSite=Strict + Path=/api/v1/auth: only sent to the auth endpoints, never on cross-site requests.
 */
@Component
public class RefreshTokenCookies {

    private final SecurityProperties.RefreshCookie config;
    private final Clock clock;

    public RefreshTokenCookies(SecurityProperties properties, Clock clock) {
        this.config = properties.refreshCookie();
        this.clock = clock;
    }

    public ResponseCookie create(IssuedRefreshToken token) {
        Duration maxAge = Duration.between(clock.instant(), token.expiresAt());
        return base(token.value()).maxAge(maxAge).build();
    }

    public ResponseCookie clear() {
        return base("").maxAge(Duration.ZERO).build();
    }

    public Optional<String> read(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, config.name());
        return Optional.ofNullable(cookie).map(Cookie::getValue).filter(v -> !v.isBlank());
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(config.name(), value)
                .httpOnly(true)
                .secure(config.secure())
                .sameSite("Strict")
                .path(config.path());
    }
}
