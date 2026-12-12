package com.payflow.accounts.service;

import com.payflow.accounts.domain.Account;
import com.payflow.accounts.domain.PaymentDebit;
import com.payflow.accounts.domain.PaymentDebitStatus;
import com.payflow.accounts.repository.AccountRepository;
import com.payflow.accounts.repository.FinancialTransactionRepository;
import com.payflow.accounts.repository.PaymentDebitRepository;
import com.payflow.common.events.PaymentDebitProcessedEvent;
import com.payflow.common.events.PaymentDebitRequestedEvent;
import com.payflow.common.messaging.RabbitTopology;
import com.payflow.common.outbox.OutboxWriter;
import com.payflow.common.security.AuthUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static com.payflow.accounts.TestFixtures.account;
import static com.payflow.accounts.TestFixtures.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentDebitServiceTest {

    @Mock
    AccountRepository accounts;
    @Mock
    FinancialTransactionRepository transactions;
    @Mock
    PaymentDebitRepository debits;
    @Mock
    OutboxWriter outbox;

    PaymentDebitService service;
    AuthUser ana;
    Account anaAccount;

    @BeforeEach
    void setUp() {
        service = new PaymentDebitService(accounts, transactions, debits, outbox, new LedgerEventFactory());
        ana = user("Ana");
        anaAccount = account(ana, "11111111", "100.00");
    }

    private PaymentDebitRequestedEvent command(String amount) {
        return new PaymentDebitRequestedEvent(UUID.randomUUID(), Instant.now(), UUID.randomUUID(),
                anaAccount.getId(), ana.id(), new BigDecimal(amount), "Energia S.A.", null);
    }

    @Test
    void debitaEPublicaSucesso() {
        var cmd = command("40.00");
        when(debits.findById(cmd.paymentId())).thenReturn(Optional.empty());
        when(accounts.lockById(anaAccount.getId())).thenReturn(Optional.of(anaAccount));
        when(transactions.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(debits.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PaymentDebit result = service.process(cmd);

        assertThat(result.getStatus()).isEqualTo(PaymentDebitStatus.SUCCEEDED);
        assertThat(anaAccount.getBalance()).isEqualByComparingTo("60.00");
        verify(outbox).write(eq(RabbitTopology.RK_LEDGER_TRANSACTION_COMPLETED), any(), any());
        ArgumentCaptor<PaymentDebitProcessedEvent> event = ArgumentCaptor.forClass(PaymentDebitProcessedEvent.class);
        verify(outbox).write(eq(RabbitTopology.RK_PAYMENT_DEBIT_PROCESSED), eq(cmd.paymentId()), event.capture());
        assertThat(event.getValue().success()).isTrue();
    }

    @Test
    void saldoInsuficienteViraResultadoRecusadoSemExcecao() {
        var cmd = command("100.01");
        when(debits.findById(cmd.paymentId())).thenReturn(Optional.empty());
        when(accounts.lockById(anaAccount.getId())).thenReturn(Optional.of(anaAccount));
        when(debits.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PaymentDebit result = service.process(cmd);

        assertThat(result.getStatus()).isEqualTo(PaymentDebitStatus.REJECTED);
        assertThat(result.getFailureCode()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(anaAccount.getBalance()).isEqualByComparingTo("100.00");
        verify(transactions, never()).save(any());
        ArgumentCaptor<PaymentDebitProcessedEvent> event = ArgumentCaptor.forClass(PaymentDebitProcessedEvent.class);
        verify(outbox).write(eq(RabbitTopology.RK_PAYMENT_DEBIT_PROCESSED), any(), event.capture());
        assertThat(event.getValue().success()).isFalse();
    }

    @Test
    void reentregaNaoDebitaDeNovoApenasReenviaResultado() {
        var cmd = command("40.00");
        PaymentDebit stored = PaymentDebit.succeeded(cmd.paymentId(), anaAccount.getId(), UUID.randomUUID(), new BigDecimal("60.00"));
        when(debits.findById(cmd.paymentId())).thenReturn(Optional.of(stored));

        service.process(cmd);

        verify(accounts, never()).lockById(any());
        verify(transactions, never()).save(any());
        verify(outbox).write(eq(RabbitTopology.RK_PAYMENT_DEBIT_PROCESSED), eq(cmd.paymentId()), any());
        assertThat(anaAccount.getBalance()).isEqualByComparingTo("100.00");
    }

    @Test
    void contaDeOutroUsuarioEhRecusada() {
        var cmd = new PaymentDebitRequestedEvent(UUID.randomUUID(), Instant.now(), UUID.randomUUID(),
                anaAccount.getId(), UUID.randomUUID(), BigDecimal.TEN, "X", null);
        when(debits.findById(cmd.paymentId())).thenReturn(Optional.empty());
        when(accounts.lockById(anaAccount.getId())).thenReturn(Optional.of(anaAccount));
        when(debits.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service.process(cmd).getFailureCode()).isEqualTo("ACCOUNT_NOT_FOUND");
        assertThat(anaAccount.getBalance()).isEqualByComparingTo("100.00");
    }
}
