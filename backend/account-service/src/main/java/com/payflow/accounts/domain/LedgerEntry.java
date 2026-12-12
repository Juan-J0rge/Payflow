package com.payflow.accounts.domain;

import com.payflow.common.events.EntryDirection;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Lançamento contábil em uma conta. Invariante verificada nos testes:
 * {@code account.balance == Σ CREDIT − Σ DEBIT} dos lançamentos da conta.
 * <p>
 * Número da conta e dados da contraparte são desnormalizados de propósito: o extrato é
 * um registro histórico e deve mostrar os dados como eram no momento da operação.
 */
@Entity
@Table(name = "ledger_entries")
public class LedgerEntry {

    private static final int NAME_MAX = 120;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transaction_id", nullable = false)
    private FinancialTransaction transaction;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Column(name = "account_number", nullable = false, length = 8)
    private String accountNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private EntryDirection direction;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "balance_after", nullable = false, precision = 19, scale = 2)
    private BigDecimal balanceAfter;

    @Column(name = "counterparty_account_number", length = 8)
    private String counterpartyAccountNumber;

    @Column(name = "counterparty_name", length = NAME_MAX)
    private String counterpartyName;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected LedgerEntry() {
    }

    LedgerEntry(FinancialTransaction transaction, Account account, EntryDirection direction, BigDecimal amount,
                String counterpartyAccountNumber, String counterpartyName, Instant createdAt) {
        this.transaction = transaction;
        this.accountId = account.getId();
        this.accountNumber = account.getNumber();
        this.direction = direction;
        this.amount = amount;
        this.balanceAfter = account.getBalance();
        this.counterpartyAccountNumber = counterpartyAccountNumber;
        this.counterpartyName = counterpartyName == null || counterpartyName.length() <= NAME_MAX
                ? counterpartyName : counterpartyName.substring(0, NAME_MAX);
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public FinancialTransaction getTransaction() {
        return transaction;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public EntryDirection getDirection() {
        return direction;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getBalanceAfter() {
        return balanceAfter;
    }

    public String getCounterpartyAccountNumber() {
        return counterpartyAccountNumber;
    }

    public String getCounterpartyName() {
        return counterpartyName;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
