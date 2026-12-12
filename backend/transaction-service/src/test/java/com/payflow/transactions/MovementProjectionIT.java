package com.payflow.transactions;

import com.payflow.common.events.EntryDirection;
import com.payflow.common.events.LedgerTransactionCompletedEvent;
import com.payflow.common.events.LedgerTransactionCompletedEvent.Entry;
import com.payflow.common.events.PaymentStatusChangedEvent;
import com.payflow.common.events.TransactionType;
import com.payflow.transactions.domain.MovementDirection;
import com.payflow.transactions.domain.MovementStatus;
import com.payflow.transactions.messaging.MovementEventListeners;
import com.payflow.transactions.repository.MovementRepository;
import com.payflow.transactions.service.DashboardService;
import com.payflow.transactions.service.MovementQueryService;
import com.payflow.transactions.service.MovementQueryService.Filter;
import com.payflow.transactions.web.dto.DashboardSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Projeção com PostgreSQL e Redis reais. Os listeners são chamados diretamente (sem RabbitMQ)
 * para testar idempotência, agregações por fuso e invalidação do cache.
 */
@Testcontainers
@SpringBootTest(properties = {
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost:65535/jwks"
})
class MovementProjectionIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @Autowired
    MovementEventListeners listeners;
    @Autowired
    MovementRepository movements;
    @Autowired
    DashboardService dashboardService;
    @Autowired
    MovementQueryService queryService;

    static final String ZONE = "America/Sao_Paulo";
    final UUID user = UUID.randomUUID();
    final UUID account = UUID.randomUUID();

    @BeforeEach
    void clean() {
        movements.deleteAll();
    }

    private LedgerTransactionCompletedEvent deposit(String amount, Instant at) {
        return new LedgerTransactionCompletedEvent(UUID.randomUUID(), at, UUID.randomUUID(), TransactionType.DEPOSIT,
                new BigDecimal(amount), "Depósito", null, List.of(
                new Entry(account, "00010001", user, EntryDirection.CREDIT, new BigDecimal(amount),
                        new BigDecimal(amount), null, null)));
    }

    @Test
    void eventoReentregueNaoDuplicaHistorico() {
        var event = deposit("100.00", Instant.now());

        listeners.onLedgerTransaction(event);
        listeners.onLedgerTransaction(event);
        listeners.onLedgerTransaction(event);

        assertThat(movements.count()).isEqualTo(1);
    }

    @Test
    void dashboardAgrupaPorDiaNoFusoDoUsuarioEInvalidadoPorNovoEvento() {
        // 01:00 UTC de 02/12 = 22:00 de 01/12 em São Paulo (UTC-3): deve contar no dia 01.
        listeners.onLedgerTransaction(deposit("100.00", Instant.parse("2026-12-02T01:00:00Z")));
        LocalDate day1 = LocalDate.of(2026, 12, 1);
        LocalDate day2 = LocalDate.of(2026, 12, 2);

        DashboardSummary first = dashboardService.summary(user, day1, day2, ZONE);
        assertThat(first.totalIn()).isEqualByComparingTo("100.00");
        assertThat(first.daily().get(0).totalIn()).isEqualByComparingTo("100.00");
        assertThat(first.daily().get(1).totalIn()).isEqualByComparingTo("0");

        // Novo evento invalida o cache: a próxima leitura já enxerga o novo total.
        listeners.onLedgerTransaction(deposit("50.00", Instant.parse("2026-12-02T15:00:00Z")));
        DashboardSummary second = dashboardService.summary(user, day1, day2, ZONE);
        assertThat(second.totalIn()).isEqualByComparingTo("150.00");
        assertThat(second.transactionCount()).isEqualTo(2);
    }

    @Test
    void pagamentoFalhoApareceNoHistoricoMasNaoNosTotais() {
        Instant now = Instant.now();
        listeners.onPaymentStatusChanged(new PaymentStatusChangedEvent(UUID.randomUUID(), now, UUID.randomUUID(),
                user, account, "00010001", new BigDecimal("30.00"), "Energia SA", "PROCESSING", "FAILED",
                "Saldo insuficiente"));

        var page = queryService.search(user,
                new Filter(null, null, ZONE, null, null, MovementStatus.FAILED, null), 0, 20, null);
        assertThat(page.totalElements()).isEqualTo(1);
        assertThat(page.content().get(0).direction()).isEqualTo(MovementDirection.OUT);

        DashboardSummary summary = dashboardService.summary(user, null, null, ZONE);
        assertThat(summary.totalOut()).isEqualByComparingTo("0");
    }

    @Test
    void historicoNuncaMostraMovimentacoesDeOutroUsuario() {
        listeners.onLedgerTransaction(deposit("10.00", Instant.now()));

        var page = queryService.search(UUID.randomUUID(),
                new Filter(null, null, ZONE, null, null, null, null), 0, 20, null);

        assertThat(page.totalElements()).isZero();
    }
}
