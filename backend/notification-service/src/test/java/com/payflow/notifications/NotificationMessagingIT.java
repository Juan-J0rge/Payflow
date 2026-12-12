package com.payflow.notifications;

import com.payflow.common.events.EntryDirection;
import com.payflow.common.events.LedgerTransactionCompletedEvent;
import com.payflow.common.events.LedgerTransactionCompletedEvent.Entry;
import com.payflow.common.events.TransactionType;
import com.payflow.common.messaging.RabbitTopology;
import com.payflow.notifications.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Fluxo real: RabbitMQ (Testcontainers) → listener → PostgreSQL → API REST.
 * Prova a idempotência do consumidor e o envio de mensagens inválidas para a DLQ.
 */
@Testcontainers
@SpringBootTest(properties = {
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost:65535/jwks",
        // Retries rápidos para o teste da DLQ não demorar.
        "spring.rabbitmq.listener.simple.retry.initial-interval=100ms",
        "spring.rabbitmq.listener.simple.retry.max-interval=200ms"
})
@AutoConfigureMockMvc
class NotificationMessagingIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:3.13-management-alpine");

    @Autowired
    RabbitTemplate rabbitTemplate;
    @Autowired
    NotificationRepository repository;
    @Autowired
    MockMvc mvc;

    final UUID alice = UUID.randomUUID();
    final UUID bob = UUID.randomUUID();

    @BeforeEach
    void clean() {
        repository.deleteAll();
    }

    private LedgerTransactionCompletedEvent transfer() {
        return new LedgerTransactionCompletedEvent(UUID.randomUUID(), Instant.now(), UUID.randomUUID(),
                TransactionType.TRANSFER, new BigDecimal("50.00"), null, null, List.of(
                new Entry(UUID.randomUUID(), "00010001", alice, EntryDirection.DEBIT, new BigDecimal("50.00"),
                        BigDecimal.ZERO, "00010002", "B*** S***"),
                new Entry(UUID.randomUUID(), "00010002", bob, EntryDirection.CREDIT, new BigDecimal("50.00"),
                        new BigDecimal("50.00"), "00010001", "A*** S***")));
    }

    @Test
    void eventoDuplicadoGeraApenasDuasNotificacoes() {
        var event = transfer();
        // Simula a entrega "pelo menos uma vez": o mesmo evento chega 3 vezes.
        for (int i = 0; i < 3; i++) {
            rabbitTemplate.convertAndSend(RabbitTopology.EVENTS_EXCHANGE, RabbitTopology.RK_LEDGER_TRANSACTION_COMPLETED, event);
        }

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(repository.count()).isEqualTo(2));
        // Uma pausa extra para garantir que as cópias restantes também foram processadas (e ignoradas).
        await().pollDelay(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3))
                .untilAsserted(() -> assertThat(repository.count()).isEqualTo(2));
    }

    @Test
    void mensagemInvalidaVaiParaDlq() {
        MessageProperties props = new MessageProperties();
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        rabbitTemplate.send(RabbitTopology.EVENTS_EXCHANGE, RabbitTopology.RK_LEDGER_TRANSACTION_COMPLETED,
                new Message("{isto não é json".getBytes(StandardCharsets.UTF_8), props));

        String dlq = RabbitTopology.Q_NOTIFICATION_LEDGER_EVENTS + RabbitTopology.DLQ_SUFFIX;
        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(() -> assertThat(rabbitTemplate.receive(dlq)).isNotNull());
        assertThat(repository.count()).isZero();
    }

    @Test
    void apiListaContaEMarcaComoLida() throws Exception {
        rabbitTemplate.convertAndSend(RabbitTopology.EVENTS_EXCHANGE, RabbitTopology.RK_LEDGER_TRANSACTION_COMPLETED, transfer());
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(repository.count()).isEqualTo(2));

        var asAlice = jwt().jwt(j -> j.subject(alice.toString()));

        mvc.perform(get("/api/notifications/unread-count").with(asAlice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));

        String id = repository.findAll().stream().filter(n -> n.getUserId().equals(alice)).findFirst()
                .orElseThrow().getId().toString();

        // Bob não pode marcar a notificação da Alice.
        mvc.perform(patch("/api/notifications/" + id + "/read").with(jwt().jwt(j -> j.subject(bob.toString()))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_NOT_FOUND"));

        mvc.perform(patch("/api/notifications/" + id + "/read").with(asAlice))
                .andExpect(status().isNoContent());
        // Repetir é idempotente.
        mvc.perform(patch("/api/notifications/" + id + "/read").with(asAlice))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/notifications").param("unreadOnly", "true").with(asAlice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mvc.perform(patch("/api/notifications/read-all").with(jwt().jwt(j -> j.subject(bob.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updated").value(1));
    }

    @Test
    void semTokenRetorna401() throws Exception {
        mvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
    }
}
