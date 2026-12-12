package com.payflow.auth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * auth-service: único serviço que conhece senhas e possui a chave PRIVADA de assinatura do JWT.
 * <p>
 * Do módulo common, varre apenas {@code error} (Problem Details) e {@code web} (OpenAPI).
 * NÃO varre {@code common.security}: aqui a segurança é diferente (endpoints públicos de login
 * e validação do token com a chave local, sem buscar o JWKS pela rede).
 */
@SpringBootApplication(scanBasePackages = {
        "com.payflow.auth",
        "com.payflow.common.error",
        "com.payflow.common.web"
})
@ConfigurationPropertiesScan
public class AuthServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }
}
