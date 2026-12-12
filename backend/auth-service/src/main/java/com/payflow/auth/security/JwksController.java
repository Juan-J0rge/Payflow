package com.payflow.auth.security;

import com.nimbusds.jose.jwk.JWKSet;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Publica a chave PÚBLICA no formato JWK Set (padrão RFC 7517).
 * Os demais serviços baixam esta chave (e guardam em cache) para validar assinaturas.
 * O {@code kid} no header do token indica qual chave usar — permite rotação de chaves.
 */
@RestController
@Tag(name = "JWKS")
public class JwksController {

    private final JwtKeyProvider keys;

    public JwksController(JwtKeyProvider keys) {
        this.keys = keys;
    }

    @GetMapping("/.well-known/jwks.json")
    @Operation(summary = "Chave pública para validação dos JWT")
    public Map<String, Object> jwks() {
        return new JWKSet(keys.publicJwk()).toJSONObject();
    }
}
