package com.payflow.accounts.service;

import com.payflow.accounts.domain.Account;
import com.payflow.accounts.domain.FinancialTransaction;
import com.payflow.accounts.repository.AccountRepository;
import com.payflow.accounts.repository.FinancialTransactionRepository;
import com.payflow.accounts.web.dto.AccountDtos.TransferRequest;
import com.payflow.accounts.web.dto.TransactionReceipt;
import com.payflow.common.error.BusinessRuleException;
import com.payflow.common.error.NotFoundException;
import com.payflow.common.events.EntryDirection;
import com.payflow.common.events.LedgerTransactionCompletedEvent;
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
import java.util.List;
import java.util.Optional;

import static com.payflow.accounts.TestFixtures.account;
import static com.payflow.accounts.TestFixtures.properties;
import static com.payflow.accounts.TestFixtures.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Teste unitário do TransferService: as dependências (repositórios, outbox) são mocks.
 * Valida as REGRAS; o comportamento real de lock/rollback é coberto no TransferConcurrencyIT.
 */
@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    @Mock
    AccountRepository accounts;
    @Mock
    FinancialTransactionRepository transactions;
    @Mock
    OutboxWriter outbox;

    TransferService service;
    AuthUser ana;
    AuthUser bruno;
    Account anaAccount;
    Account brunoAccount;

    @BeforeEach
    void setUp() {
        service = new TransferService(accounts, transactions, outbox, new LedgerEventFactory(), properties());
        ana = user("Ana");
        bruno = user("Bruno");
        anaAccount = account(ana, "11111111", "100.00");
        brunoAccount = account(bruno, "22222222", "0");
    }

    private void stubLookupAndLock() {
        when(accounts.findIdByNumber("22222222")).thenReturn(Optional.of(brunoAccount.getId()));
        when(accounts.lockAllByIdOrdered(anyCollection())).thenReturn(List.of(anaAccount, brunoAccount));
        when(transactions.findByInitiatedByAndIdempotencyKey(eq(ana.id()), any())).thenReturn(Optional.empty());
    }

    private TransferRequest request(String amount) {
        return new TransferRequest(anaAccount.getId(), "22222222", new BigDecimal(amount), null);
    }

    @Test
    void transfereDebitandoOrigemECreditandoDestino() {
        stubLookupAndLock();
        when(transactions.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TransactionReceipt receipt = service.transfer(ana, request("30.00"), "key-1");

        assertThat(anaAccount.getBalance()).isEqualByComparingTo("70.00");
        assertThat(brunoAccount.getBalance()).isEqualByComparingTo("30.00");
        assertThat(receipt.balanceAfter()).isEqualByComparingTo("70.00");
        assertThat(receipt.counterpartyName()).isEqualTo("Bruno");

        ArgumentCaptor<FinancialTransaction> tx = ArgumentCaptor.forClass(FinancialTransaction.class);
        verify(transactions).save(tx.capture());
        assertThat(tx.getValue().getEntries()).hasSize(2)
                .extracting("direction").containsExactly(EntryDirection.DEBIT, EntryDirection.CREDIT);

        ArgumentCaptor<LedgerTransactionCompletedEvent> event = ArgumentCaptor.forClass(LedgerTransactionCompletedEvent.class);
        verify(outbox).write(eq(RabbitTopology.RK_LEDGER_TRANSACTION_COMPLETED), any(), event.capture());
        assertThat(event.getValue().entries()).extracting("userId").containsExactly(ana.id(), bruno.id());
    }

    @Test
    void saldoInsuficienteNaoAlteraNadaENaoGravaNada() {
        stubLookupAndLock();

        assertThatThrownBy(() -> service.transfer(ana, request("100.01"), "key-2"))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("code").isEqualTo("INSUFFICIENT_FUNDS");

        assertThat(brunoAccount.getBalance()).isEqualByComparingTo("0.00");
        verify(transactions, never()).save(any());
        verify(outbox, never()).write(any(), any(), any());
    }

    @Test
    void naoPermiteTransferirParaAMesmaConta() {
        when(accounts.findIdByNumber("11111111")).thenReturn(Optional.of(anaAccount.getId()));
        var req = new TransferRequest(anaAccount.getId(), "11111111", BigDecimal.TEN, null);

        assertThatThrownBy(() -> service.transfer(ana, req, "key-3"))
                .extracting("code").isEqualTo("SAME_ACCOUNT");
    }

    @Test
    void contaDeOrigemDeOutroUsuarioRetornaNaoEncontrada() {
        when(accounts.findIdByNumber("22222222")).thenReturn(Optional.of(brunoAccount.getId()));
        when(accounts.lockAllByIdOrdered(anyCollection())).thenReturn(List.of(anaAccount, brunoAccount));

        assertThatThrownBy(() -> service.transfer(bruno, request("10.00"), "key-4"))
                .isInstanceOf(NotFoundException.class);
        assertThat(anaAccount.getBalance()).isEqualByComparingTo("100.00");
    }

    @Test
    void respeitaLimitePorOperacao() {
        assertThatThrownBy(() -> service.transfer(ana, request("10000.01"), "key-5"))
                .extracting("code").isEqualTo("AMOUNT_LIMIT_EXCEEDED");
    }

    @Test
    void mesmaIdempotencyKeyDevolveResultadoOriginalSemDebitarDeNovo() {
        FinancialTransaction previous = FinancialTransaction.transfer(anaAccount.getId(), brunoAccount.getId(),
                new BigDecimal("30.00"), ana.id(), "key-6", "Pix");
        when(accounts.findIdByNumber("22222222")).thenReturn(Optional.of(brunoAccount.getId()));
        when(accounts.lockAllByIdOrdered(anyCollection())).thenReturn(List.of(anaAccount, brunoAccount));
        when(transactions.findByInitiatedByAndIdempotencyKey(ana.id(), "key-6")).thenReturn(Optional.of(previous));

        TransactionReceipt receipt = service.transfer(ana, request("30.00"), "key-6");

        assertThat(receipt.amount()).isEqualByComparingTo("30.00");
        assertThat(anaAccount.getBalance()).isEqualByComparingTo("100.00");
        verify(transactions, never()).save(any());
    }

    @Test
    void mesmaIdempotencyKeyComOutroValorEhRecusada() {
        FinancialTransaction previous = FinancialTransaction.transfer(anaAccount.getId(), brunoAccount.getId(),
                new BigDecimal("30.00"), ana.id(), "key-7", null);
        when(accounts.findIdByNumber("22222222")).thenReturn(Optional.of(brunoAccount.getId()));
        when(accounts.lockAllByIdOrdered(anyCollection())).thenReturn(List.of(anaAccount, brunoAccount));
        when(transactions.findByInitiatedByAndIdempotencyKey(ana.id(), "key-7")).thenReturn(Optional.of(previous));

        assertThatThrownBy(() -> service.transfer(ana, request("31.00"), "key-7"))
                .extracting("code").isEqualTo("IDEMPOTENCY_KEY_REUSED");
    }
}
