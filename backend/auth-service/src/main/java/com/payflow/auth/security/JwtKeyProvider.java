package com.payflow.auth.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.payflow.auth.config.AuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.ParseException;
import java.util.UUID;

/**
 * Par de chaves RSA usado para assinar os JWT (RS256).
 * <p>
 * Por que assimétrico? Com HS256 (segredo compartilhado), TODO serviço que valida tokens também
 * conseguiria emiti-los. Com RS256 só o auth-service tem a chave privada; os outros recebem
 * apenas a pública via JWKS.
 * <p>
 * Ambiente de estudo: se o arquivo não existir, gera um par novo e salva (no Docker, em volume).
 * Em produção a chave viria de um cofre de segredos (AWS Secrets Manager, KMS etc.).
 */
@Component
public class JwtKeyProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtKeyProvider.class);

    private final RSAKey rsaKey;

    public JwtKeyProvider(AuthProperties properties) {
        this.rsaKey = loadOrCreate(Path.of(properties.keyFile()));
    }

    public RSAKey rsaKey() {
        return rsaKey;
    }

    /** Apenas a parte pública — é o que vai para o endpoint JWKS. */
    public RSAKey publicJwk() {
        return rsaKey.toPublicJWK();
    }

    static RSAKey loadOrCreate(Path path) {
        try {
            if (Files.exists(path)) {
                return RSAKey.parse(Files.readString(path));
            }
            RSAKey key = generate();
            Path parent = path.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(path, key.toJSONString());
            log.warn("Chave JWT não encontrada; um novo par RSA foi gerado em {}", path.toAbsolutePath());
            return key;
        } catch (IOException | ParseException | JOSEException e) {
            throw new IllegalStateException("Não foi possível carregar/gerar a chave JWT em " + path, e);
        }
    }

    static RSAKey generate() throws JOSEException {
        return new RSAKeyGenerator(2048)
                .keyID(UUID.randomUUID().toString())
                .keyUse(KeyUse.SIGNATURE)
                .algorithm(JWSAlgorithm.RS256)
                .generate();
    }
}
