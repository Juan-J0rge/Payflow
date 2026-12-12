package com.payflow.common.security;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Representa o usuário autenticado, extraído das claims do JWT emitido pelo auth-service.
 * <p>
 * Os serviços de domínio não consultam o auth-service a cada requisição: o token assinado
 * já carrega id, e-mail, nome e papéis. Essa é a vantagem principal do JWT em microsserviços.
 * <p>
 * Uso nos controllers: {@code @AuthenticationPrincipal Jwt jwt} e depois {@code AuthUser.from(jwt)}.
 */
public record AuthUser(UUID id, String email, String name, Set<String> roles, String token) {

    public static final String CLAIM_EMAIL = "email";
    public static final String CLAIM_NAME = "name";
    public static final String CLAIM_ROLES = "roles";

    public static AuthUser from(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList(CLAIM_ROLES);
        return new AuthUser(
                UUID.fromString(jwt.getSubject()),
                jwt.getClaimAsString(CLAIM_EMAIL),
                jwt.getClaimAsString(CLAIM_NAME),
                roles == null ? Set.of() : Set.copyOf(roles),
                jwt.getTokenValue());
    }

    public boolean isAdmin() {
        return roles.contains("ADMIN");
    }
}
