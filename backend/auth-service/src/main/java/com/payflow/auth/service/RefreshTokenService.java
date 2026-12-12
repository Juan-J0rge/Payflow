package com.payflow.auth.service;

import com.payflow.auth.config.AuthProperties;
import com.payflow.auth.domain.RefreshToken;
import com.payflow.auth.repository.RefreshTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Refresh tokens opacos com ROTAÇÃO: cada uso gera um novo token e revoga o anterior.
 * <p>
 * Detecção de reuso: se um token já revogado for apresentado, alguém pode tê-lo roubado
 * (o dono legítimo já o trocou). Por segurança revogamos TODOS os tokens do usuário,
 * forçando novo login em todos os dispositivos.
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenRepository repository;
    private final AuthProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository repository, AuthProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    public record IssuedRefreshToken(String value, Instant expiresAt) {
    }

    public record Rotation(UUID userId, IssuedRefreshToken newToken) {
    }

    @Transactional
    public IssuedRefreshToken issue(UUID userId) {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.refreshTokenTtl());
        repository.save(new RefreshToken(userId, hash(value), expiresAt, now));
        return new IssuedRefreshToken(value, expiresAt);
    }

    /**
     * {@code noRollbackFor}: na detecção de reuso lançamos 401, mas a revogação em massa
     * PRECISA ser confirmada no banco — sem isso, o rollback desfaria a proteção.
     */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public Rotation rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw invalid();
        }
        Instant now = clock.instant();
        RefreshToken current = repository.lockByTokenHash(hash(rawToken)).orElseThrow(RefreshTokenService::invalid);
        if (current.isRevoked()) {
            int revoked = repository.revokeAllForUser(current.getUserId(), now);
            log.warn("Reuso de refresh token revogado detectado para o usuário {}; {} token(s) revogado(s).",
                    current.getUserId(), revoked);
            throw invalid();
        }
        if (current.isExpired(now)) {
            throw invalid();
        }
        current.revoke(now);
        return new Rotation(current.getUserId(), issue(current.getUserId()));
    }

    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        repository.lockByTokenHash(hash(rawToken)).ifPresent(t -> t.revoke(clock.instant()));
    }

    static String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }

    private static UnauthorizedException invalid() {
        return new UnauthorizedException("INVALID_REFRESH_TOKEN", "Sessão expirada. Faça login novamente.");
    }
}
