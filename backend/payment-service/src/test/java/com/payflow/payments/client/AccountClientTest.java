package com.payflow.payments.client;

import com.payflow.common.error.NotFoundException;
import com.payflow.common.error.ServiceUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Testa o mapeamento de respostas HTTP do account-service sem subir nenhum servidor. */
class AccountClientTest {

    MockRestServiceServer server;
    AccountClient client;
    UUID accountId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://account-service");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new AccountClient(builder.build());
    }

    @Test
    void repassaOTokenELeAConta() {
        server.expect(requestTo("http://account-service/api/accounts/" + accountId))
                .andExpect(header("Authorization", "Bearer jwt"))
                .andRespond(withSuccess("""
                        {"id":"%s","number":"11111111","ownerName":"Ana","status":"ACTIVE","balance":10.00}
                        """.formatted(accountId), MediaType.APPLICATION_JSON));

        var account = client.getAccount(accountId, "jwt");

        assertThat(account.number()).isEqualTo("11111111");
        assertThat(account.isActive()).isTrue();
        server.verify();
    }

    @Test
    void notFoundViraContaNaoEncontrada() {
        server.expect(requestTo("http://account-service/api/accounts/" + accountId))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> client.getAccount(accountId, "jwt"))
                .isInstanceOf(NotFoundException.class)
                .extracting("code").isEqualTo("ACCOUNT_NOT_FOUND");
    }

    @Test
    void erro5xxViraServicoIndisponivel() {
        server.expect(requestTo("http://account-service/api/accounts/" + accountId))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.getAccount(accountId, "jwt"))
                .isInstanceOf(ServiceUnavailableException.class)
                .extracting("code").isEqualTo("ACCOUNT_SERVICE_UNAVAILABLE");
    }
}
