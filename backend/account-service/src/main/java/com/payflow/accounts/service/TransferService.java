package com.payflow.accounts.service;

import com.payflow.accounts.config.AccountProperties;
import com.payflow.accounts.domain.Account;
import com.payflow.accounts.domain.FinancialTransaction;
import com.payflow.accounts.repository.AccountRepository;
import com.payflow.accounts.repository.FinancialTransactionRepository;
import com.payflow.accounts.web.dto.AccountDtos.TransferRequest;
import com.payflow.accounts.web.dto.TransactionReceipt;
import com.payflow.common.error.BusinessRuleException;
import com.payflow.common.error.NotFoundException;
import com.payflow.common.events.EntryDirection;
import com.payflow.common.events.TransactionType;
import com.payflow.common.messaging.RabbitTopology;
import com.payflow.common.money.Money;
import com.payflow.common.outbox.OutboxWriter;
import com.payflow.common.security.AuthUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Transferência entre contas da plataforma (RN-11 a RN-17).
 * <p>
 * Tudo acontece em UMA transação do PostgreSQL: se qualquer passo falhar, o rollback desfaz
 * débito, crédito e lançamentos — nenhuma alteração parcial permanece (RNF-01).
 * <p>
 * Concorrência (ADR-003): as duas contas são travadas com {@code SELECT ... FOR UPDATE},
 * sempre em ordem de id, ANTES de ler o saldo. Duas transferências simultâneas usando o mesmo
 * saldo são executadas uma depois da outra; a segunda vê o saldo já debitado.
 */
@Service
public class TransferService {

    private static final Logger log = LoggerFactory.getLogger(TransferService.class);

    private final AccountRepository accounts;
    private final FinancialTransactionRepository transactions;
    private final OutboxWriter outbox;
    private final LedgerEventFactory events;
    private final AccountProperties properties;

    public TransferService(AccountRepository accounts, FinancialTransactionRepository transactions,
                           OutboxWriter outbox, LedgerEventFactory events, AccountProperties properties) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.outbox = outbox;
        this.events = events;
        this.properties = properties;
    }

    @Transactional
    public TransactionReceipt transfer(AuthUser user, TransferRequest request, String idempotencyKey) {
        // 1-2. Validação do valor (formato e limite).
        BigDecimal amount = Money.normalize(request.amount());
        Money.requireAtMost(amount, properties.maxTransferAmount());

        // 3-4. Conta de destino existe? (só o id, sem carregar a entidade antes do lock)
        UUID destinationId = accounts.findIdByNumber(request.destinationAccountNumber())
                .orElseThrow(() -> new NotFoundException("DESTINATION_NOT_FOUND", "Conta de destino não encontrada."));
        UUID sourceId = request.sourceAccountId();
        if (destinationId.equals(sourceId)) {
            throw new BusinessRuleException("SAME_ACCOUNT", "A conta de destino deve ser diferente da origem.");
        }

        // Lock pessimista ordenado das duas contas.
        Map<UUID, Account> locked = accounts.lockAllByIdOrdered(List.of(sourceId, destinationId)).stream()
                .collect(Collectors.toMap(Account::getId, Function.identity()));
        Account source = Optional.ofNullable(locked.get(sourceId))
                .filter(a -> a.isOwnedBy(user.id()))
                .orElseThrow(AccountService::accountNotFound);
        Account destination = locked.get(destinationId);

        // Idempotência: verificada já com as contas travadas (requisições repetidas ficam em fila).
        Optional<FinancialTransaction> previous = transactions.findByInitiatedByAndIdempotencyKey(user.id(), idempotencyKey);
        if (previous.isPresent()) {
            log.info("Transferência repetida com a mesma Idempotency-Key; devolvendo resultado original {}", previous.get().getId());
            return DepositService.IdempotencySupport.replay(previous.get(), TransactionType.TRANSFER,
                    sourceId, destinationId, amount, EntryDirection.DEBIT);
        }

        // 5-8. Regras de status e saldo ficam na entidade; destino é validado antes do débito.
        destination.ensureActive();
        source.debit(amount);
        destination.credit(amount);

        // 9. Registro da movimentação: 1 transação + 2 lançamentos de mesmo valor.
        FinancialTransaction tx = FinancialTransaction.transfer(sourceId, destinationId, amount, user.id(),
                idempotencyKey, describe(request.description(), destination));
        tx.addEntry(source, EntryDirection.DEBIT, destination.getNumber(), destination.getOwnerName());
        tx.addEntry(destination, EntryDirection.CREDIT, source.getNumber(), source.getOwnerName());
        tx = transactions.save(tx);

        // Evento gravado na MESMA transação (outbox): só será publicado se o commit acontecer.
        outbox.write(RabbitTopology.RK_LEDGER_TRANSACTION_COMPLETED, tx.getId(),
                events.transactionCompleted(tx, locked));

        // 10. Comprovante para quem enviou.
        return TransactionReceipt.of(tx, EntryDirection.DEBIT);
    }

    /** Comprovante para quem participou (enviou ou recebeu); demais usuários recebem 404. */
    @Transactional(readOnly = true)
    public TransactionReceipt get(AuthUser user, UUID transactionId) {
        FinancialTransaction tx = transactions.findWithEntriesById(transactionId)
                .filter(t -> t.getType() == TransactionType.TRANSFER)
                .orElseThrow(TransferService::transferNotFound);
        Map<UUID, Account> involved = accounts.findAllById(List.of(tx.getSourceAccountId(), tx.getDestinationAccountId()))
                .stream().collect(Collectors.toMap(Account::getId, Function.identity()));
        boolean isSender = involved.get(tx.getSourceAccountId()).isOwnedBy(user.id());
        boolean isReceiver = involved.get(tx.getDestinationAccountId()).isOwnedBy(user.id());
        if (!isSender && !isReceiver) {
            throw transferNotFound();
        }
        return TransactionReceipt.of(tx, isSender ? EntryDirection.DEBIT : EntryDirection.CREDIT);
    }

    private static String describe(String description, Account destination) {
        return description == null || description.isBlank()
                ? "Transferência para " + destination.getOwnerName()
                : description.trim();
    }

    private static NotFoundException transferNotFound() {
        return new NotFoundException("TRANSFER_NOT_FOUND", "Transferência não encontrada.");
    }
}
