package com.payflow.accounts.service;

import com.payflow.accounts.domain.Account;
import com.payflow.accounts.domain.FinancialTransaction;
import com.payflow.accounts.domain.PaymentDebit;
import com.payflow.accounts.repository.AccountRepository;
import com.payflow.accounts.repository.FinancialTransactionRepository;
import com.payflow.accounts.repository.PaymentDebitRepository;
import com.payflow.common.events.EntryDirection;
import com.payflow.common.events.PaymentDebitRequestedEvent;
import com.payflow.common.messaging.RabbitTopology;
import com.payflow.common.money.Money;
import com.payflow.common.outbox.OutboxWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

/**
 * Executa o débito pedido pelo payment-service (etapa da saga de pagamento).
 * <p>
 * Regras importantes para um consumidor de mensagens:
 * <ul>
 *   <li><b>Idempotente</b>: o resultado fica em {@code payment_debits}; uma reentrega só reenvia o resultado.</li>
 *   <li><b>Falha de negócio não é exceção</b>: saldo insuficiente é um resultado válido (REJECTED),
 *       publicado como evento. Lançar exceção faria a mensagem ser reprocessada e ir para a DLQ à toa.
 *       Só erros de infraestrutura (banco fora do ar) lançam exceção e acionam o retry.</li>
 * </ul>
 */
@Service
public class PaymentDebitService {

    private static final Logger log = LoggerFactory.getLogger(PaymentDebitService.class);

    private final AccountRepository accounts;
    private final FinancialTransactionRepository transactions;
    private final PaymentDebitRepository debits;
    private final OutboxWriter outbox;
    private final LedgerEventFactory events;

    public PaymentDebitService(AccountRepository accounts, FinancialTransactionRepository transactions,
                               PaymentDebitRepository debits, OutboxWriter outbox, LedgerEventFactory events) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.debits = debits;
        this.outbox = outbox;
        this.events = events;
    }

    @Transactional
    public PaymentDebit process(PaymentDebitRequestedEvent command) {
        Optional<PaymentDebit> previous = debits.findById(command.paymentId());
        if (previous.isPresent()) {
            log.info("Débito do pagamento {} já processado ({}); reenviando resultado.",
                    command.paymentId(), previous.get().getStatus());
            publishResult(previous.get());
            return previous.get();
        }

        Optional<Account> maybeAccount = accounts.lockById(command.accountId())
                .filter(a -> a.isOwnedBy(command.userId()));
        if (maybeAccount.isEmpty()) {
            return reject(command, "ACCOUNT_NOT_FOUND", "Conta de origem não encontrada.");
        }
        Account account = maybeAccount.get();
        if (!account.isActive()) {
            return reject(command, "ACCOUNT_NOT_ACTIVE", "A conta de origem não está ativa.");
        }
        BigDecimal amount = Money.normalize(command.amount());
        if (!account.hasFunds(amount)) {
            return reject(command, "INSUFFICIENT_FUNDS", "Saldo insuficiente.");
        }

        account.debit(amount);
        FinancialTransaction tx = FinancialTransaction.payment(account.getId(), command.paymentId(), amount,
                command.userId(), describe(command));
        tx.addEntry(account, EntryDirection.DEBIT, null, command.beneficiaryName());
        tx = transactions.save(tx);

        PaymentDebit debit = debits.save(PaymentDebit.succeeded(command.paymentId(), account.getId(),
                tx.getId(), account.getBalance()));

        outbox.write(RabbitTopology.RK_LEDGER_TRANSACTION_COMPLETED, tx.getId(),
                events.transactionCompleted(tx, Map.of(account.getId(), account)));
        publishResult(debit);
        return debit;
    }

    private PaymentDebit reject(PaymentDebitRequestedEvent command, String code, String reason) {
        log.info("Débito do pagamento {} recusado: {}", command.paymentId(), code);
        PaymentDebit debit = debits.save(PaymentDebit.rejected(command.paymentId(), command.accountId(), code, reason));
        publishResult(debit);
        return debit;
    }

    private void publishResult(PaymentDebit debit) {
        outbox.write(RabbitTopology.RK_PAYMENT_DEBIT_PROCESSED, debit.getPaymentId(), events.debitProcessed(debit));
    }

    private static String describe(PaymentDebitRequestedEvent command) {
        String text = command.description() == null || command.description().isBlank()
                ? "Pagamento a " + command.beneficiaryName()
                : command.description().trim();
        return text.length() <= 140 ? text : text.substring(0, 140);
    }
}
