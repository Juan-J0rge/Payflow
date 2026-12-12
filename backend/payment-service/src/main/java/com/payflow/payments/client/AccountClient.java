package com.payflow.payments.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.payflow.common.error.NotFoundException;
import com.payflow.common.error.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.util.UUID;

/**
 * Comunicação SÍNCRONA com o account-service (REST).
 * <p>
 * Quando usar síncrono? Quando o usuário precisa da resposta AGORA para continuar — aqui, saber
 * se a conta de origem existe, é dele e está ativa antes de registrar o pagamento.
 * O débito em si é ASSÍNCRONO (RabbitMQ), pois não precisa segurar a requisição do usuário.
 * <p>
 * <b>Token relay</b>: repassamos o JWT do próprio usuário. Assim o account-service aplica as mesmas
 * regras de autorização (só o dono vê a conta → 404 para os demais), sem confiar cegamente no chamador.
 */
@Component
public class AccountClient {

    private static final Logger log = LoggerFactory.getLogger(AccountClient.class);

    private final RestClient restClient;

    public AccountClient(RestClient accountServiceRestClient) {
        this.restClient = accountServiceRestClient;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AccountView(UUID id, String number, String ownerName, String status) {

        public boolean isActive() {
            return "ACTIVE".equals(status);
        }
    }

    public AccountView getAccount(UUID accountId, String bearerToken) {
        try {
            return restClient.get()
                    .uri("/api/accounts/{id}", accountId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                    .retrieve()
                    .body(AccountView.class);
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)) {
                throw new NotFoundException("ACCOUNT_NOT_FOUND", "Conta de origem não encontrada.");
            }
            // 401/403 aqui indicam problema de integração (token inválido no destino), não erro do usuário.
            log.error("account-service recusou a chamada: {}", e.getStatusCode());
            throw unavailable();
        } catch (HttpServerErrorException | ResourceAccessException e) {
            // 5xx ou timeout/conexão recusada: a dependência está indisponível.
            log.warn("account-service indisponível: {}", e.getMessage());
            throw unavailable();
        }
    }

    private static ServiceUnavailableException unavailable() {
        return new ServiceUnavailableException("ACCOUNT_SERVICE_UNAVAILABLE",
                "Serviço de contas indisponível no momento. Tente novamente em instantes.");
    }
}
