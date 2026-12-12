package com.payflow.auth.service;

import com.payflow.auth.AuthTestFixtures;
import com.payflow.auth.domain.User;
import com.payflow.auth.repository.UserRepository;
import com.payflow.auth.web.dto.AuthDtos.LoginRequest;
import com.payflow.auth.web.dto.AuthDtos.RegisterRequest;
import com.payflow.common.error.ConflictException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    UserRepository users;
    @Mock
    TokenService tokenService;
    @Mock
    RefreshTokenService refreshTokens;
    @Mock
    LoginAttemptService loginAttempts;

    // BCrypt com custo mínimo (4) para o teste ser rápido.
    PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(users, encoder, tokenService, refreshTokens, loginAttempts, Clock.systemUTC());
    }

    @Test
    void cadastroNormalizaEmailEGuardaHash() {
        when(users.existsByEmail("ana@payflow.test")).thenReturn(false);
        when(users.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        var response = service.register(new RegisterRequest("Ana Souza", "  Ana@PayFlow.test ", "segredo123"));

        assertThat(response.email()).isEqualTo("ana@payflow.test");
        verify(users).saveAndFlush(org.mockito.ArgumentMatchers.argThat(u ->
                !u.getPasswordHash().equals("segredo123") && encoder.matches("segredo123", u.getPasswordHash())));
    }

    @Test
    void emailDuplicadoRetornaConflito() {
        when(users.existsByEmail("ana@payflow.test")).thenReturn(true);
        assertThatThrownBy(() -> service.register(new RegisterRequest("Ana", "ana@payflow.test", "segredo123")))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void senhaErradaRegistraFalhaEDevolve401() {
        User user = AuthTestFixtures.user("ana@payflow.test", encoder.encode("correta123"));
        when(users.findByEmail("ana@payflow.test")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.login(new LoginRequest("ana@payflow.test", "errada123")))
                .isInstanceOf(UnauthorizedException.class)
                .extracting("code").isEqualTo("INVALID_CREDENTIALS");
        verify(loginAttempts).recordFailure("ana@payflow.test");
        verify(refreshTokens, never()).issue(any());
    }

    @Test
    void emailInexistenteTemAMesmaRespostaDeSenhaErrada() {
        when(users.findByEmail("x@payflow.test")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.login(new LoginRequest("x@payflow.test", "qualquer1")))
                .extracting("code").isEqualTo("INVALID_CREDENTIALS");
    }

    @Test
    void loginCorretoZeraTentativasEEmiteTokens() {
        User user = AuthTestFixtures.user("ana@payflow.test", encoder.encode("correta123"));
        when(users.findByEmail("ana@payflow.test")).thenReturn(Optional.of(user));
        when(tokenService.issueAccessToken(user)).thenReturn("jwt");
        when(tokenService.accessTokenTtlSeconds()).thenReturn(900L);
        when(refreshTokens.issue(user.getId()))
                .thenReturn(new RefreshTokenService.IssuedRefreshToken("refresh", Instant.now().plusSeconds(60)));

        var result = service.login(new LoginRequest("ANA@payflow.test", "correta123"));

        assertThat(result.body().accessToken()).isEqualTo("jwt");
        assertThat(result.refreshToken().value()).isEqualTo("refresh");
        verify(loginAttempts).reset("ana@payflow.test");
    }
}
