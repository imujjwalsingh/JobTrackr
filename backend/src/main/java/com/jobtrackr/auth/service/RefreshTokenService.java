package com.jobtrackr.auth.service;

import com.jobtrackr.auth.domain.RefreshToken;
import com.jobtrackr.auth.repository.RefreshTokenRepository;
import com.jobtrackr.auth.security.SecurityProperties;
import com.jobtrackr.common.error.UnauthorizedException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh tokens with rotation and reuse detection.
 *
 * <ul>
 *   <li>The client gets a random 256-bit token; the DB stores only its SHA-256, so a DB leak doesn't leak sessions.
 *       (A fast hash is fine here: unlike passwords, the input has full entropy and can't be brute-forced.)</li>
 *   <li>Every refresh revokes the presented token and issues a new one in the same "family".</li>
 *   <li>Presenting an already-revoked token means it was copied: the whole family is revoked, logging out
 *       both the attacker and the victim.</li>
 * </ul>
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenRepository repository;
    private final SecurityProperties properties;
    private final Clock clock;

    public RefreshTokenService(RefreshTokenRepository repository, SecurityProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public IssuedRefreshToken issue(UUID userId) {
        return issueInFamily(userId, UUID.randomUUID());
    }

    /** noRollbackFor: the family revocation on reuse must be committed even though we then reject the request. */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public Rotation rotate(String rawToken) {
        Instant now = clock.instant();
        RefreshToken current = repository.findForUpdate(hash(rawToken)).orElseThrow(RefreshTokenService::invalid);
        if (current.isRevoked()) {
            int revoked = repository.revokeFamily(current.getFamilyId(), now);
            log.warn("Refresh token reuse detected for user {}; revoked {} token(s) in family {}",
                    current.getUserId(), revoked, current.getFamilyId());
            throw invalid();
        }
        if (current.isExpired(now)) {
            throw invalid();
        }
        current.revoke(now);
        IssuedRefreshToken next = issueInFamily(current.getUserId(), current.getFamilyId());
        return new Rotation(current.getUserId(), next);
    }

    /** Logout: revoke every token of this login session (family). Unknown tokens are ignored. */
    @Transactional
    public void revoke(String rawToken) {
        repository.findByTokenHash(hash(rawToken))
                .ifPresent(token -> repository.revokeFamily(token.getFamilyId(), clock.instant()));
    }

    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public void purgeExpired() {
        int deleted = repository.deleteExpiredBefore(clock.instant());
        log.info("Purged {} expired refresh tokens", deleted);
    }

    private IssuedRefreshToken issueInFamily(UUID userId, UUID familyId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expiresAt = clock.instant().plus(properties.jwt().refreshTokenTtl());
        repository.save(new RefreshToken(userId, familyId, hash(raw), expiresAt));
        return new IssuedRefreshToken(raw, expiresAt);
    }

    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static UnauthorizedException invalid() {
        return new UnauthorizedException("INVALID_REFRESH_TOKEN", "Session expired. Please log in again.");
    }

    public record IssuedRefreshToken(String value, Instant expiresAt) {
    }

    public record Rotation(UUID userId, IssuedRefreshToken token) {
    }
}
