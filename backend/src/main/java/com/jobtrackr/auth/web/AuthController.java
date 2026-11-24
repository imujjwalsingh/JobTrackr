package com.jobtrackr.auth.web;

import com.jobtrackr.auth.service.AuthService;
import com.jobtrackr.auth.service.AuthService.AuthSession;
import com.jobtrackr.auth.web.dto.AuthResponse;
import com.jobtrackr.auth.web.dto.LoginRequest;
import com.jobtrackr.auth.web.dto.RegisterRequest;
import com.jobtrackr.common.error.UnauthorizedException;
import com.jobtrackr.common.ratelimit.RateLimited;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final RefreshTokenCookies cookies;

    public AuthController(AuthService authService, RefreshTokenCookies cookies) {
        this.authService = authService;
        this.cookies = cookies;
    }

    @Operation(summary = "Create an account and start a session")
    @RateLimited(policy = "login")
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return sessionResponse(HttpStatus.CREATED, authService.register(request));
    }

    @Operation(summary = "Log in; returns an access token and sets the refresh-token cookie")
    @RateLimited(policy = "login")
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return sessionResponse(HttpStatus.OK, authService.login(request));
    }

    @Operation(summary = "Exchange the refresh-token cookie for a new access token (rotates the cookie)")
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(HttpServletRequest request) {
        String token = cookies.read(request)
                .orElseThrow(() -> new UnauthorizedException("INVALID_REFRESH_TOKEN", "No active session"));
        return sessionResponse(HttpStatus.OK, authService.refresh(token));
    }

    @Operation(summary = "End the session and clear the refresh-token cookie")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        cookies.read(request).ifPresent(authService::logout);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookies.clear().toString())
                .build();
    }

    private ResponseEntity<AuthResponse> sessionResponse(HttpStatus status, AuthSession session) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, cookies.create(session.refreshToken()).toString())
                .body(AuthResponse.from(session));
    }
}
