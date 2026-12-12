package com.payflow.payments;

import com.payflow.common.events.PaymentDebitProcessedEvent;
import com.payflow.common.messaging.RabbitTopology;
import com.payflow.common.outbox.OutboxEvent;
import com.payflow.common.outbox.OutboxRepository;
import com.payflow.common.security.AuthUser;
import com.payflow.payments.client.AccountClient;
import com.payflow.payments.client.AccountClient.AccountView;
import com.payflow.payments.domain.Payment;
import com.payflow.payments.domain.PaymentStatus;
import com.payflow.payments.service.PaymentService;
import com.payflow.payments.web.dto.PaymentDtos.CreatePaymentRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Integração com PostgreSQL real: saga do pagamento até o estado final, gravando os eventos na outbox.
 * O account-service é substituído por um mock (o contrato HTTP é testado no AccountClientTest)
 * e o relay da outbox fica desligado para inspecionarmos o que SERIA publicado.
 */
@Testcontainers
@SpringBootTest(properties = {
        "payflow.outbox.relay.enabled=false",
        "payflow.payments.expiration.enabled=false",
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost:65535/jwks"
})
class PaymentFlowIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @MockitoBean
    AccountClient accountClient;

    @Autowired
    PaymentService service;
    @Autowired
    OutboxRepository outbox;
    @Autowired
    JdbcTemplate jdbc;

    AuthUser ana;
    UUID accountId;

    @BeforeEach
    void setUp() {
        ana = new AuthUser(UUID.randomUUID(), "ana@payflow.test", "Ana", Set.of("USER"), "jwt");
        accountId = UUID.randomUUID();
        when(accountClient.getAccount(any(), any())).thenReturn(new AccountView(accountId, "11111111", "Ana", "ACTIVE"));
    }

    private Payment create() {
        return service.create(ana, new CreatePaymentRequest(accountId, "Energia S.A.", "123456",
                new BigDecimal("80.00"), "Conta de luz"), UUID.randomUUID().toString());
    }

    private long outboxCount(UUID aggregateId, String routingKey) {
        return outbox.findAll().stream()
                .filter(e -> e.getAggregateId().equals(aggregateId))
                .map(OutboxEvent::getRoutingKey)
                .filter(routingKey::equals)
                .count();
    }

    @Test
    void sagaCompletaAteConcluido() {
        Payment payment = create();
        service.confirm(ana, payment.getId());
        assertThat(outboxCount(payment.getId(), RabbitTopology.RK_PAYMENT_DEBIT_REQUESTED)).isEqualTo(1);

        UUID tx = UUID.randomUUID();
        var result = new PaymentDebitProcessedEvent(UUID.randomUUID(), Instant.now(), payment.getId(),
                true, null, null, tx, new BigDecimal("20.00"));
        service.handleDebitResult(result);
        service.handleDebitResult(result); // reentrega: deve ser ignorada

        Payment done = service.get(ana, payment.getId());
        assertThat(done.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(done.getTransactionId()).isEqualTo(tx);
        assertThat(done.getHistory()).extracting("toStatus")
                .containsExactly(PaymentStatus.PENDING, PaymentStatus.PROCESSING, PaymentStatus.COMPLETED);
        assertThat(outboxCount(payment.getId(), RabbitTopology.RK_PAYMENT_STATUS_CHANGED)).isEqualTo(1);
    }

    @Test
    void pendenteAntigoExpira() {
        Payment payment = create();
        jdbc.update("update payments set created_at = ? where id = ?",
                Timestamp.from(Instant.now().minus(25, ChronoUnit.HOURS)), payment.getId());

        assertThat(service.expirePending()).isGreaterThanOrEqualTo(1);

        Payment expired = service.get(ana, payment.getId());
        assertThat(expired.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        assertThat(expired.getFailureReason()).contains("Expirado");
    }

    @Test
    void outroUsuarioNaoVeOPagamento() {
        Payment payment = create();
        AuthUser bruno = new AuthUser(UUID.randomUUID(), "b@payflow.test", "Bruno", Set.of("USER"), "jwt2");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.get(bruno, payment.getId()))
                .extracting("code").isEqualTo("PAYMENT_NOT_FOUND");
    }
}
