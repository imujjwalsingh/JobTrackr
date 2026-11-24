package com.jobtrackr.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jobtrackr.auth.domain.RefreshToken;
import com.jobtrackr.auth.repository.RefreshTokenRepository;
import com.jobtrackr.auth.security.SecurityProperties;
import com.jobtrackr.common.error.UnauthorizedException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-20T10:00:00Z");

    @Mock
    private RefreshTokenRepository repository;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        SecurityProperties properties = new SecurityProperties(
                new SecurityProperties.Jwt("x".repeat(32), "jobtrackr", Duration.ofMinutes(15), Duration.ofDays(14)),
                new SecurityProperties.RefreshCookie("c", "/", false),
                new SecurityProperties.Cors(List.of()));
        service = new RefreshTokenService(repository, properties, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void issuedTokenIsStoredOnlyAsHash() {
        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);

        RefreshTokenService.IssuedRefreshToken issued = service.issue(UUID.randomUUID());

        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getTokenHash()).hasSize(64).isNotEqualTo(issued.value());
        assertThat(saved.getValue().getTokenHash()).isEqualTo(RefreshTokenService.hash(issued.value()));
        assertThat(issued.expiresAt()).isEqualTo(NOW.plus(Duration.ofDays(14)));
    }

    @Test
    void rotationRevokesOldTokenAndKeepsFamily() {
        UUID userId = UUID.randomUUID();
        UUID familyId = UUID.randomUUID();
        RefreshToken current = new RefreshToken(userId, familyId, RefreshTokenService.hash("old"), NOW.plusSeconds(60));
        when(repository.findForUpdate(RefreshTokenService.hash("old"))).thenReturn(Optional.of(current));
        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);

        RefreshTokenService.Rotation rotation = service.rotate("old");

        assertThat(current.isRevoked()).isTrue();
        assertThat(rotation.userId()).isEqualTo(userId);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getFamilyId()).isEqualTo(familyId);
        verify(repository, never()).revokeFamily(any(), any());
    }

    @Test
    void reusingARevokedTokenRevokesTheWholeFamily() {
        UUID familyId = UUID.randomUUID();
        RefreshToken stolen = new RefreshToken(UUID.randomUUID(), familyId, RefreshTokenService.hash("stolen"), NOW.plusSeconds(60));
        stolen.revoke(NOW.minusSeconds(5));
        when(repository.findForUpdate(RefreshTokenService.hash("stolen"))).thenReturn(Optional.of(stolen));

        assertThatThrownBy(() -> service.rotate("stolen")).isInstanceOf(UnauthorizedException.class);

        verify(repository).revokeFamily(eq(familyId), eq(NOW));
        verify(repository, never()).save(any());
    }

    @Test
    void expiredTokenIsRejected() {
        RefreshToken expired = new RefreshToken(UUID.randomUUID(), UUID.randomUUID(), RefreshTokenService.hash("t"), NOW);
        when(repository.findForUpdate(RefreshTokenService.hash("t"))).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> service.rotate("t")).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void unknownTokenIsRejected() {
        when(repository.findForUpdate(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rotate("nope"))
                .isInstanceOf(UnauthorizedException.class)
                .extracting("code").isEqualTo("INVALID_REFRESH_TOKEN");
    }
}
