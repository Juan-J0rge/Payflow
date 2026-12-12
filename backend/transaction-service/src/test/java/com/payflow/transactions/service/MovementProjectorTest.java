package com.payflow.transactions.service;

import com.payflow.common.events.EntryDirection;
import com.payflow.common.events.LedgerTransactionCompletedEvent;
import com.payflow.common.events.LedgerTransactionCompletedEvent.Entry;
import com.payflow.common.events.PaymentStatusChangedEvent;
import com.payflow.common.events.TransactionType;
import com.payflow.transactions.domain.Movement;
import com.payflow.transactions.domain.MovementDirection;
import com.payflow.transactions.domain.MovementStatus;
import com.payflow.transactions.repository.MovementRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MovementProjectorTest {

    @Mock
    MovementRepository movements;

    @InjectMocks
    MovementProjector projector;

    final UUID alice = UUID.randomUUID();
    final UUID bob = UUID.randomUUID();
    final UUID aliceAccount = UUID.randomUUID();
    final UUID bobAccount = UUID.randomUUID();

    private LedgerTransactionCompletedEvent transfer(UUID txId) {
        return new LedgerTransactionCompletedEvent(UUID.randomUUID(), Instant.parse("2026-12-01T12:00:00Z"), txId,
                TransactionType.TRANSFER, new BigDecimal("50.00"), "Aluguel", null, List.of(
                new Entry(aliceAccount, "00010001", alice, EntryDirection.DEBIT, new BigDecimal("50.00"),
                        new BigDecimal("50.00"), "00010002", "B*** S***"),
                new Entry(bobAccount, "00010002", bob, EntryDirection.CREDIT, new BigDecimal("50.00"),
                        new BigDecimal("150.00"), "00010001", "A*** S***")));
    }

    @Test
    void transferenciaGeraUmaSaidaEUmaEntrada() {
        when(movements.insertIfAbsent(any())).thenReturn(1);
        UUID txId = UUID.randomUUID();

        Set<UUID> affected = projector.project(transfer(txId));

        ArgumentCaptor<Movement> captor = ArgumentCaptor.forClass(Movement.class);
        verify(movements, times(2)).insertIfAbsent(captor.capture());
        Movement out = captor.getAllValues().get(0);
        Movement in = captor.getAllValues().get(1);

        assertThat(out.getDirection()).isEqualTo(MovementDirection.OUT);
        assertThat(out.getUserId()).isEqualTo(alice);
        assertThat(out.getStatus()).isEqualTo(MovementStatus.COMPLETED);
        assertThat(out.getReferenceId()).isEqualTo(txId);
        assertThat(out.getEventKey()).isEqualTo(txId + ":" + aliceAccount + ":OUT");

        assertThat(in.getDirection()).isEqualTo(MovementDirection.IN);
        assertThat(in.getUserId()).isEqualTo(bob);
        assertThat(in.getCounterpartyName()).isEqualTo("A*** S***");

        assertThat(affected).containsExactlyInAnyOrder(alice, bob);
    }

    @Test
    void eventoDuplicadoNaoAfetaNinguem() {
        when(movements.insertIfAbsent(any())).thenReturn(0);

        assertThat(projector.project(transfer(UUID.randomUUID()))).isEmpty();
    }

    @Test
    void pagamentoUsaIdDoPagamentoComoReferencia() {
        when(movements.insertIfAbsent(any())).thenReturn(1);
        UUID paymentId = UUID.randomUUID();
        var event = new LedgerTransactionCompletedEvent(UUID.randomUUID(), Instant.now(), UUID.randomUUID(),
                TransactionType.PAYMENT, new BigDecimal("30.00"), "Conta de luz", paymentId, List.of(
                new Entry(aliceAccount, "00010001", alice, EntryDirection.DEBIT, new BigDecimal("30.00"),
                        new BigDecimal("70.00"), null, "Energia SA")));

        projector.project(event);

        ArgumentCaptor<Movement> captor = ArgumentCaptor.forClass(Movement.class);
        verify(movements).insertIfAbsent(captor.capture());
        assertThat(captor.getValue().getReferenceId()).isEqualTo(paymentId);
        assertThat(captor.getValue().getType()).isEqualTo(TransactionType.PAYMENT);
    }

    private PaymentStatusChangedEvent paymentStatus(UUID paymentId, String to) {
        return new PaymentStatusChangedEvent(UUID.randomUUID(), Instant.now(), paymentId, alice, aliceAccount,
                "00010001", new BigDecimal("30.00"), "Energia SA", "PROCESSING", to, "Saldo insuficiente");
    }

    @Test
    void pagamentoFalhoViraLinhaFailed() {
        when(movements.insertIfAbsent(any())).thenReturn(1);
        UUID paymentId = UUID.randomUUID();

        Set<UUID> affected = projector.project(paymentStatus(paymentId, "FAILED"));

        ArgumentCaptor<Movement> captor = ArgumentCaptor.forClass(Movement.class);
        verify(movements).insertIfAbsent(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(MovementStatus.FAILED);
        assertThat(captor.getValue().getDirection()).isEqualTo(MovementDirection.OUT);
        assertThat(captor.getValue().getEventKey()).isEqualTo(paymentId + ":FAILED");
        assertThat(affected).containsExactly(alice);
    }

    @Test
    void pagamentoConcluidoNaoEProjetadoDeNovo() {
        // A saída do pagamento concluído já veio pelo evento do ledger.
        assertThat(projector.project(paymentStatus(UUID.randomUUID(), "COMPLETED"))).isEmpty();
        verify(movements, never()).insertIfAbsent(any());
    }
}
