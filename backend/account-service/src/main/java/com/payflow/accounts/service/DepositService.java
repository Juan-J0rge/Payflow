package com.payflow.accounts.service;

import com.payflow.accounts.config.AccountProperties;
import com.payflow.accounts.domain.Account;
import com.payflow.accounts.domain.FinancialTransaction;
import com.payflow.accounts.repository.AccountRepository;
import com.payflow.accounts.repository.FinancialTransactionRepository;
import com.payflow.accounts.web.dto.AccountDtos.DepositRequest;
import com.payflow.accounts.web.dto.TransactionReceipt;
import com.payflow.common.error.BusinessRuleException;
import com.payflow.common.events.EntryDirection;
import com.payflow.common.events.TransactionType;
import com.payflow.common.messaging.RabbitTopology;
import com.payflow.common.money.Money;
import com.payflow.common.outbox.OutboxWriter;
import com.payflow.common.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Depósito simulado: a forma de "colocar dinheiro" no sistema (RN-10). */
@Service
public class DepositService {

    private final AccountRepository accounts;
    private final FinancialTransactionRepository transactions;
    private final OutboxWriter outbox;
    private final LedgerEventFactory events;
    private final AccountProperties properties;

    public DepositService(AccountRepository accounts, FinancialTransactionRepository transactions,
                          OutboxWriter outbox, LedgerEventFactory events, AccountProperties properties) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.outbox = outbox;
        this.events = events;
        this.properties = properties;
    }

    @Transactional
    public TransactionReceipt deposit(AuthUser user, UUID accountId, DepositRequest request, String idempotencyKey) {
        BigDecimal amount = Money.normalize(request.amount());
        Money.requireAtMost(amount, properties.maxDepositAmount());

        Account account = accounts.lockById(accountId)
                .filter(a -> a.isOwnedBy(user.id()))
                .orElseThrow(AccountService::accountNotFound);

        // Verificado DEPOIS do lock: duas requisições com a mesma chave são serializadas pelo lock,
        // então a segunda sempre enxerga a transação gravada pela primeira.
        Optional<FinancialTransaction> previous = transactions.findByInitiatedByAndIdempotencyKey(user.id(), idempotencyKey);
        if (previous.isPresent()) {
            return IdempotencySupport.replay(previous.get(), TransactionType.DEPOSIT, null, accountId, amount, EntryDirection.CREDIT);
        }

        account.credit(amount);
        FinancialTransaction tx = FinancialTransaction.deposit(account.getId(), amount, user.id(),
                idempotencyKey, describe(request.description()));
        tx.addEntry(account, EntryDirection.CREDIT, null, "Depósito simulado");
        tx = transactions.save(tx);

        outbox.write(RabbitTopology.RK_LEDGER_TRANSACTION_COMPLETED, tx.getId(),
                events.transactionCompleted(tx, Map.of(account.getId(), account)));
        return TransactionReceipt.of(tx, EntryDirection.CREDIT);
    }

    private static String describe(String description) {
        return description == null || description.isBlank() ? "Depósito simulado" : description.trim();
    }

    /** Regras compartilhadas de idempotência entre depósito e transferência. */
    static final class IdempotencySupport {

        private IdempotencySupport() {
        }

        static TransactionReceipt replay(FinancialTransaction previous, TransactionType type, UUID source,
                                         UUID destination, BigDecimal amount, EntryDirection viewerSide) {
            if (!previous.matches(type, source, destination, amount)) {
                throw new BusinessRuleException("IDEMPOTENCY_KEY_REUSED",
                        "Esta Idempotency-Key já foi usada em outra operação.");
            }
            return TransactionReceipt.of(previous, viewerSide);
        }
    }
}
