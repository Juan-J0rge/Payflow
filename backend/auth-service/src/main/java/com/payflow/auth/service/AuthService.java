package com.payflow.auth.service;

import com.payflow.auth.domain.Role;
import com.payflow.auth.domain.User;
import com.payflow.auth.repository.UserRepository;
import com.payflow.auth.service.RefreshTokenService.IssuedRefreshToken;
import com.payflow.auth.service.RefreshTokenService.Rotation;
import com.payflow.auth.web.dto.AuthDtos.LoginRequest;
import com.payflow.auth.web.dto.AuthDtos.RegisterRequest;
import com.payflow.auth.web.dto.AuthDtos.TokenResponse;
import com.payflow.auth.web.dto.AuthDtos.UserResponse;
import com.payflow.common.error.ConflictException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/** Casos de uso de autenticação: cadastro, login, renovação e logout. */
@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final RefreshTokenService refreshTokens;
    private final LoginAttemptService loginAttempts;
    private final Clock clock;
    /** Hash "falso" usado quando o e-mail não existe, para o tempo de resposta não revelar isso. */
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, TokenService tokenService,
                       RefreshTokenService refreshTokens, LoginAttemptService loginAttempts, Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.refreshTokens = refreshTokens;
        this.loginAttempts = loginAttempts;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("payflow-dummy-password");
    }

    /** Resultado do login/refresh: corpo da resposta + refresh token (que vai para o cookie). */
    public record AuthResult(TokenResponse body, IssuedRefreshToken refreshToken) {
    }

    @Transactional
    public UserResponse register(RegisterRequest request) {
        String email = User.normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            throw emailTaken();
        }
        try {
            User user = users.saveAndFlush(User.create(request.fullName(), email,
                    passwordEncoder.encode(request.password()), Role.USER, clock.instant()));
            return UserResponse.from(user);
        } catch (DataIntegrityViolationException e) {
            // Dois cadastros simultâneos com o mesmo e-mail: a UNIQUE do banco decide.
            throw emailTaken();
        }
    }

    @Transactional
    public AuthResult login(LoginRequest request) {
        String email = User.normalizeEmail(request.email());
        loginAttempts.ensureNotBlocked(email);

        User user = users.findByEmail(email).orElse(null);
        String hash = user != null ? user.getPasswordHash() : dummyHash;
        boolean passwordMatches = passwordEncoder.matches(request.password(), hash);
        if (user == null || !passwordMatches) {
            loginAttempts.recordFailure(email);
            // Mesma mensagem para "e-mail inexistente" e "senha errada": não ajuda quem tenta adivinhar contas.
            throw new UnauthorizedException("INVALID_CREDENTIALS", "E-mail ou senha inválidos.");
        }
        loginAttempts.reset(email);
        return issueTokens(user, refreshTokens.issue(user.getId()));
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthResult refresh(String rawRefreshToken) {
        Rotation rotation = refreshTokens.rotate(rawRefreshToken);
        User user = users.findById(rotation.userId())
                .orElseThrow(() -> new UnauthorizedException("INVALID_REFRESH_TOKEN", "Sessão expirada."));
        return issueTokens(user, rotation.newToken());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokens.revoke(rawRefreshToken);
    }

    private AuthResult issueTokens(User user, IssuedRefreshToken refreshToken) {
        TokenResponse body = new TokenResponse(tokenService.issueAccessToken(user), "Bearer",
                tokenService.accessTokenTtlSeconds(), UserResponse.from(user));
        return new AuthResult(body, refreshToken);
    }

    private static ConflictException emailTaken() {
        return new ConflictException("EMAIL_ALREADY_REGISTERED", "Este e-mail já está cadastrado.");
    }
}
