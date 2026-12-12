package com.payflow.payments.service;

import com.payflow.common.error.BusinessRuleException;
import com.payflow.common.error.ConflictException;
import com.payflow.common.events.PaymentDebitProcessedEvent;
import com.payflow.common.events.PaymentDebitRequestedEvent;
import com.payflow.common.events.PaymentStatusChangedEvent;
import com.payflow.common.messaging.RabbitTopology;
import com.payflow.common.outbox.OutboxWriter;
import com.payflow.common.security.AuthUser;
import com.payflow.payments.client.AccountClient;
import com.payflow.payments.client.AccountClient.AccountView;
import com.payflow.payments.config.PaymentProperties;
import com.payflow.payments.domain.Payment;
import com.payflow.payments.domain.PaymentStatus;
import com.payflow.payments.repository.PaymentRepository;
import com.payflow.payments.web.dto.PaymentDtos.CreatePaymentRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    PaymentRepository payments;
    @Mock
    AccountClient accountClient;
    @Mock
    OutboxWriter outbox;
    @Mock
    TransactionTemplate transactionTemplate;

    PaymentService service;
    AuthUser ana = new AuthUser(UUID.randomUUID(), "ana@payflow.test", "Ana", Set.of("USER"), "jwt-da-ana");
    UUID accountId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        var props = new PaymentProperties("http://account", new BigDecimal("10000.00"), Duration.ofHours(24));
        service = new PaymentService(payments, accountClient, outbox, props, transactionTemplate, Clock.systemUTC());
        // O TransactionTemplate "de mentira" apenas executa o callback.
        lenient().when(transactionTemplate.execute(any()))
                .thenAnswer(inv -> inv.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
    }

    private CreatePaymentRequest request(String amount) {
        return new CreatePaymentRequest(accountId, "Energia S.A.", "123456", new BigDecimal(amount), null);
    }

    private Payment payment(PaymentStatus status) {
        Payment p = Payment.create(ana.id(), accountId, "11111111", "Energia S.A.", "123456",
                new BigDecimal("50.00"), null, "key", Instant.now());
        ReflectionTestUtils.setField(p, "id", UUID.randomUUID());
        if (status != PaymentStatus.PENDING) {
            p.transitionTo(PaymentStatus.PROCESSING, "Confirmado", Instant.now());
        }
        return p;
    }

    @Test
    void criaPagamentoPendenteRepassandoOTokenDoUsuario() {
        when(payments.findByUserIdAndIdempotencyKey(ana.id(), "k1")).thenReturn(Optional.empty());
        when(accountClient.getAccount(accountId, "jwt-da-ana"))
                .thenReturn(new AccountView(accountId, "11111111", "Ana", "ACTIVE"));
        when(payments.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        Payment created = service.create(ana, request("50.00"), "k1");

        assertThat(created.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(created.getAccountNumber()).isEqualTo("11111111");
        verifyNoInteractions(outbox); // criar não debita nem publica nada (RN-20)
    }

    @Test
    void contaInativaImpedeCriacao() {
        when(payments.findByUserIdAndIdempotencyKey(any(), any())).thenReturn(Optional.empty());
        when(accountClient.getAccount(any(), any())).thenReturn(new AccountView(accountId, "11111111", "Ana", "BLOCKED"));

        assertThatThrownBy(() -> service.create(ana, request("50.00"), "k2"))
                .extracting("code").isEqualTo("ACCOUNT_NOT_ACTIVE");
        verify(payments, never()).saveAndFlush(any());
    }

    @Test
    void valorAcimaDoLimiteNemChamaOAccountService() {
        assertThatThrownBy(() -> service.create(ana, request("10000.01"), "k3"))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("code").isEqualTo("AMOUNT_LIMIT_EXCEEDED");
        verifyNoInteractions(accountClient);
    }

    @Test
    void mesmaChaveDevolveOPagamentoOriginal() {
        Payment existing = payment(PaymentStatus.PENDING);
        when(payments.findByUserIdAndIdempotencyKey(ana.id(), "key")).thenReturn(Optional.of(existing));

        assertThat(service.create(ana, request("50.00"), "key")).isSameAs(existing);
        verifyNoInteractions(accountClient);
    }

    @Test
    void confirmarMudaParaProcessingEPedeODebito() {
        Payment p = payment(PaymentStatus.PENDING);
        when(payments.lockByIdAndUserId(p.getId(), ana.id())).thenReturn(Optional.of(p));

        service.confirm(ana, p.getId());

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PROCESSING);
        ArgumentCaptor<PaymentDebitRequestedEvent> event = ArgumentCaptor.forClass(PaymentDebitRequestedEvent.class);
        verify(outbox).write(eq(RabbitTopology.RK_PAYMENT_DEBIT_REQUESTED), eq(p.getId()), event.capture());
        assertThat(event.getValue().amount()).isEqualByComparingTo("50.00");
        assertThat(event.getValue().userId()).isEqualTo(ana.id());
    }

    @Test
    void naoCancelaPagamentoEmProcessamento() {
        Payment p = payment(PaymentStatus.PROCESSING);
        when(payments.lockByIdAndUserId(p.getId(), ana.id())).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> service.cancel(ana, p.getId())).isInstanceOf(ConflictException.class);
        verifyNoInteractions(outbox);
    }

    @Test
    void resultadoDeSucessoConcluiEPublicaStatusFinal() {
        Payment p = payment(PaymentStatus.PROCESSING);
        UUID tx = UUID.randomUUID();
        when(payments.lockById(p.getId())).thenReturn(Optional.of(p));

        service.handleDebitResult(new PaymentDebitProcessedEvent(UUID.randomUUID(), Instant.now(), p.getId(),
                true, null, null, tx, new BigDecimal("10.00")));

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(p.getTransactionId()).isEqualTo(tx);
        ArgumentCaptor<PaymentStatusChangedEvent> event = ArgumentCaptor.forClass(PaymentStatusChangedEvent.class);
        verify(outbox).write(eq(RabbitTopology.RK_PAYMENT_STATUS_CHANGED), eq(p.getId()), event.capture());
        assertThat(event.getValue().fromStatus()).isEqualTo("PROCESSING");
        assertThat(event.getValue().toStatus()).isEqualTo("COMPLETED");
    }

    @Test
    void resultadoDeFalhaMarcaFailedComMotivo() {
        Payment p = payment(PaymentStatus.PROCESSING);
        when(payments.lockById(p.getId())).thenReturn(Optional.of(p));

        service.handleDebitResult(new PaymentDebitProcessedEvent(UUID.randomUUID(), Instant.now(), p.getId(),
                false, "INSUFFICIENT_FUNDS", "Saldo insuficiente.", null, null));

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(p.getFailureReason()).isEqualTo("Saldo insuficiente.");
    }

    @Test
    void resultadoDuplicadoEhIgnorado() {
        Payment p = payment(PaymentStatus.PROCESSING);
        p.complete(UUID.randomUUID(), Instant.now());
        when(payments.lockById(p.getId())).thenReturn(Optional.of(p));

        service.handleDebitResult(new PaymentDebitProcessedEvent(UUID.randomUUID(), Instant.now(), p.getId(),
                false, "INSUFFICIENT_FUNDS", "x", null, null));

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
        verifyNoInteractions(outbox);
    }

    @Test
    void expiraPendentesVencidos() {
        Payment p = payment(PaymentStatus.PENDING);
        when(payments.lockExpiredPending(any(), eq(PaymentService.EXPIRATION_BATCH))).thenReturn(List.of(p));

        assertThat(service.expirePending()).isEqualTo(1);
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        verify(outbox).write(eq(RabbitTopology.RK_PAYMENT_STATUS_CHANGED), eq(p.getId()), any());
    }
}
