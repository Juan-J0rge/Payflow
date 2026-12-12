package com.payflow.auth.service;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.payflow.auth.AuthTestFixtures;
import com.payflow.auth.config.AuthProperties;
import com.payflow.auth.domain.User;
import com.payflow.auth.security.JwtKeyProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.nio.file.Path;
import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;

class TokenServiceTest {

    @TempDir
    Path tmp;

    @Test
    void emiteJwtAssinadoComAsClaimsEsperadas() throws Exception {
        AuthProperties props = AuthTestFixtures.properties(tmp.resolve("key.json"));
        JwtKeyProvider keys = new JwtKeyProvider(props);
        var encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(keys.rsaKey())));
        TokenService service = new TokenService(encoder, keys, props, Clock.systemUTC());
        User user = AuthTestFixtures.user("ana@payflow.test", "hash");

        String token = service.issueAccessToken(user);

        // Valida com a chave PÚBLICA, como os outros microsserviços fazem.
        Jwt jwt = NimbusJwtDecoder.withPublicKey(keys.publicJwk().toRSAPublicKey()).build().decode(token);
        assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
        assertThat(jwt.getClaimAsString("email")).isEqualTo("ana@payflow.test");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("USER");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("payflow-auth-service");
        assertThat(jwt.getHeaders()).containsEntry("kid", keys.rsaKey().getKeyID());
        assertThat(jwt.getExpiresAt()).isAfter(jwt.getIssuedAt());
    }

    @Test
    void chaveGeradaEhPersistidaEReutilizada() {
        AuthProperties props = AuthTestFixtures.properties(tmp.resolve("sub/key.json"));
        String kid1 = new JwtKeyProvider(props).rsaKey().getKeyID();
        String kid2 = new JwtKeyProvider(props).rsaKey().getKeyID();
        assertThat(kid1).isEqualTo(kid2);
        assertThat(tmp.resolve("sub/key.json")).exists();
    }
}
