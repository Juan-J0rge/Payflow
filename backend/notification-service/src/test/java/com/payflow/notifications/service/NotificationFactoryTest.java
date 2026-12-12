package com.payflow.notifications.service;

import com.payflow.common.events.EntryDirection;
import com.payflow.common.events.LedgerTransactionCompletedEvent;
import com.payflow.common.events.LedgerTransactionCompletedEvent.Entry;
import com.payflow.common.events.PaymentStatusChangedEvent;
import com.payflow.common.events.TransactionType;
import com.payflow.notifications.domain.Notification;
import com.payflow.notifications.domain.NotificationType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationFactoryTest {

    final NotificationFactory factory = new NotificationFactory();
    final UUID alice = UUID.randomUUID();
    final UUID bob = UUID.randomUUID();

    @Test
    void formataValorEmReais() {
        assertThat(NotificationFactory.money(new BigDecimal("1234.5"))).isEqualTo("R$ 1.234,50");
    }

    @Test
    void transferenciaNotificaRemetenteEDestinatario() {
        var event = new LedgerTransactionCompletedEvent(UUID.randomUUID(), Instant.now(), UUID.randomUUID(),
                TransactionType.TRANSFER, new BigDecimal("50.00"), null, null, List.of(
                new Entry(UUID.randomUUID(), "00010001", alice, EntryDirection.DEBIT, new BigDecimal("50.00"),
                        BigDecimal.ZERO, "00010002", "B*** S***"),
                new Entry(UUID.randomUUID(), "00010002", bob, EntryDirection.CREDIT, new BigDecimal("50.00"),
                        new BigDecimal("50.00"), "00010001", "A*** S***")));

        List<Notification> result = factory.from(event);

        assertThat(result).extracting(Notification::getType)
                .containsExactly(NotificationType.TRANSFER_SENT, NotificationType.TRANSFER_RECEIVED);
        assertThat(result).extracting(Notification::getUserId).containsExactly(alice, bob);
        assertThat(result.get(0).getMessage()).contains("R$ 50,00").contains("B*** S***");
        assertThat(result.get(0).getDedupKey()).isNotEqualTo(result.get(1).getDedupKey());
    }

    @Test
    void depositoNotificaDono() {
        var event = new LedgerTransactionCompletedEvent(UUID.randomUUID(), Instant.now(), UUID.randomUUID(),
                TransactionType.DEPOSIT, new BigDecimal("100.00"), null, null, List.of(
                new Entry(UUID.randomUUID(), "00010001", alice, EntryDirection.CREDIT, new BigDecimal("100.00"),
                        new BigDecimal("100.00"), null, null)));

        assertThat(factory.from(event)).singleElement()
                .extracting(Notification::getType).isEqualTo(NotificationType.DEPOSIT_COMPLETED);
    }

    @Test
    void lancamentoDePagamentoNaoGeraNotificacaoPeloLedger() {
        var event = new LedgerTransactionCompletedEvent(UUID.randomUUID(), Instant.now(), UUID.randomUUID(),
                TransactionType.PAYMENT, new BigDecimal("30.00"), null, UUID.randomUUID(), List.of(
                new Entry(UUID.randomUUID(), "00010001", alice, EntryDirection.DEBIT, new BigDecimal("30.00"),
                        BigDecimal.ZERO, null, "Energia SA")));

        assertThat(factory.from(event)).isEmpty();
    }

    @Test
    void pagamentoFalhoIncluiMotivo() {
        var event = new PaymentStatusChangedEvent(UUID.randomUUID(), Instant.now(), UUID.randomUUID(), alice,
                UUID.randomUUID(), "00010001", new BigDecimal("30.00"), "Energia SA", "PROCESSING", "FAILED",
                "Saldo insuficiente");

        assertThat(factory.from(event)).singleElement().satisfies(n -> {
            assertThat(n.getType()).isEqualTo(NotificationType.PAYMENT_FAILED);
            assertThat(n.getMessage()).contains("Saldo insuficiente");
        });
    }

    @Test
    void estadoIntermediarioNaoGeraNotificacao() {
        var event = new PaymentStatusChangedEvent(UUID.randomUUID(), Instant.now(), UUID.randomUUID(), alice,
                UUID.randomUUID(), "00010001", new BigDecimal("30.00"), "Energia SA", "PENDING", "PROCESSING", null);

        assertThat(factory.from(event)).isEmpty();
    }
}
