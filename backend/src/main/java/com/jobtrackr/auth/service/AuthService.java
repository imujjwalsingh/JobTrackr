package com.jobtrackr.auth.service;

import com.jobtrackr.auth.domain.User;
import com.jobtrackr.auth.repository.UserRepository;
import com.jobtrackr.auth.security.JwtTokenService;
import com.jobtrackr.auth.security.JwtTokenService.AccessToken;
import com.jobtrackr.auth.service.RefreshTokenService.IssuedRefreshToken;
import com.jobtrackr.auth.service.RefreshTokenService.Rotation;
import com.jobtrackr.auth.web.dto.LoginRequest;
import com.jobtrackr.auth.web.dto.RegisterRequest;
import com.jobtrackr.common.error.ConflictException;
import com.jobtrackr.common.error.UnauthorizedException;
import java.util.Locale;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final RefreshTokenService refreshTokenService;
    /** Compared against when the email is unknown, so "no such user" takes as long as "wrong password". */
    private final String dummyHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService, RefreshTokenService refreshTokenService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.refreshTokenService = refreshTokenService;
        this.dummyHash = passwordEncoder.encode("timing-equalizer-not-a-real-password");
    }

    @Transactional
    public AuthSession register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("EMAIL_TAKEN", "An account with this email already exists");
        }
        User user = userRepository.save(new User(email, passwordEncoder.encode(request.password()), request.name().strip()));
        return startSession(user);
    }

    @Transactional
    public AuthSession login(LoginRequest request) {
        Optional<User> found = userRepository.findByEmail(normalizeEmail(request.email()));
        String storedHash = found.map(User::getPasswordHash).orElse(dummyHash);
        boolean passwordMatches = passwordEncoder.matches(request.password(), storedHash);
        if (found.isEmpty() || !passwordMatches) {
            // Same message for both cases: don't reveal which emails are registered.
            throw new UnauthorizedException("INVALID_CREDENTIALS", "Invalid email or password");
        }
        User user = found.get();
        if (passwordEncoder.upgradeEncoding(storedHash)) {
            user.changePasswordHash(passwordEncoder.encode(request.password()));
        }
        return startSession(user);
    }

    /**
     * Deliberately NOT @Transactional: rotate() must commit on its own. If it joined an outer transaction,
     * the exception thrown on token reuse would roll back the outer transaction and undo the family
     * revocation (noRollbackFor on a participating method doesn't stop the outer rollback).
     */
    public AuthSession refresh(String rawRefreshToken) {
        Rotation rotation = refreshTokenService.rotate(rawRefreshToken);
        User user = userRepository.findById(rotation.userId())
                .orElseThrow(() -> new UnauthorizedException("INVALID_REFRESH_TOKEN", "Session expired. Please log in again."));
        return new AuthSession(jwtTokenService.issueAccessToken(user), rotation.token(), user);
    }

    public void logout(String rawRefreshToken) {
        refreshTokenService.revoke(rawRefreshToken);
    }

    private AuthSession startSession(User user) {
        return new AuthSession(jwtTokenService.issueAccessToken(user), refreshTokenService.issue(user.getId()), user);
    }

    static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    public record AuthSession(AccessToken accessToken, IssuedRefreshToken refreshToken, User user) {
    }
}
