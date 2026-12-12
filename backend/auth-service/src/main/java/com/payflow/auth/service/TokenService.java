package com.payflow.auth.service;

import com.payflow.auth.config.AuthProperties;
import com.payflow.auth.domain.User;
import com.payflow.auth.security.JwtKeyProvider;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Emite o access token (JWT). Um JWT tem 3 partes em Base64URL: header.payload.assinatura.
 * O payload NÃO é criptografado (qualquer um lê) — por isso nunca colocamos dados sensíveis nele.
 * A assinatura garante que ninguém alterou o conteúdo.
 */
@Service
public class TokenService {

    private final JwtEncoder encoder;
    private final JwtKeyProvider keys;
    private final AuthProperties properties;
    private final Clock clock;

    public TokenService(JwtEncoder encoder, JwtKeyProvider keys, AuthProperties properties, Clock clock) {
        this.encoder = encoder;
        this.keys = keys;
        this.properties = properties;
        this.clock = clock;
    }

    public String issueAccessToken(User user) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTokenTtl()))
                .claim("email", user.getEmail())
                .claim("name", user.getFullName())
                .claim("roles", List.of(user.getRole().name()))
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256)
                .keyId(keys.rsaKey().getKeyID())
                .build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public long accessTokenTtlSeconds() {
        return properties.accessTokenTtl().toSeconds();
    }
}
