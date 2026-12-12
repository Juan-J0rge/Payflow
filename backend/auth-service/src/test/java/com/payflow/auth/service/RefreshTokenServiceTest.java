package com.payflow.auth.service;

import com.payflow.auth.AuthTestFixtures;
import com.payflow.auth.domain.RefreshToken;
import com.payflow.auth.repository.RefreshTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    RefreshTokenRepository repository;

    Instant now = Instant.parse("2026-12-10T12:00:00Z");
    RefreshTokenService service;
    UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(repository, AuthTestFixtures.properties(Path.of("unused")),
                Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void emiteTokenAleatorioEGuardaApenasOHash() {
        var issued = service.issue(userId);

        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getTokenHash()).isEqualTo(RefreshTokenService.hash(issued.value()));
        assertThat(saved.getValue().getTokenHash()).isNotEqualTo(issued.value());
        assertThat(issued.expiresAt()).isEqualTo(now.plus(Duration.ofDays(7)));
    }

    @Test
    void rotacaoRevogaOAntigoEEmiteNovo() {
        RefreshToken current = new RefreshToken(userId, RefreshTokenService.hash("abc"), now.plusSeconds(60), now);
        when(repository.lockByTokenHash(RefreshTokenService.hash("abc"))).thenReturn(Optional.of(current));

        var rotation = service.rotate("abc");

        assertThat(current.isRevoked()).isTrue();
        assertThat(rotation.userId()).isEqualTo(userId);
        assertThat(rotation.newToken().value()).isNotEqualTo("abc");
    }

    @Test
    void reusoDeTokenRevogadoRevogaTodosOsTokensDoUsuario() {
        RefreshToken revoked = new RefreshToken(userId, RefreshTokenService.hash("old"), now.plusSeconds(60), now);
        revoked.revoke(now.minusSeconds(5));
        when(repository.lockByTokenHash(anyString())).thenReturn(Optional.of(revoked));

        assertThatThrownBy(() -> service.rotate("old"))
                .isInstanceOf(UnauthorizedException.class)
                .extracting("code").isEqualTo("INVALID_REFRESH_TOKEN");
        verify(repository).revokeAllForUser(eq(userId), eq(now));
    }

    @Test
    void tokenExpiradoEhRecusado() {
        RefreshToken expired = new RefreshToken(userId, RefreshTokenService.hash("x"), now.minusSeconds(1), now.minusSeconds(100));
        when(repository.lockByTokenHash(anyString())).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> service.rotate("x")).isInstanceOf(UnauthorizedException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void tokenAusenteEhRecusadoSemConsultarOBanco() {
        assertThatThrownBy(() -> service.rotate(null)).isInstanceOf(UnauthorizedException.class);
        verify(repository, never()).lockByTokenHash(any());
    }
}
