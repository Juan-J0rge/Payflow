package com.payflow.accounts.domain;

import com.payflow.common.error.BusinessRuleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

/**
 * Conta financeira simulada.
 * <p>
 * A entidade protege o próprio estado: não há setters para {@code balance} ou {@code status}.
 * Toda alteração passa por métodos de negócio ({@link #debit}, {@link #credit}, {@link #block}...)
 * que validam as regras. Assim é impossível, por exemplo, deixar o saldo negativo "sem querer"
 * em algum service.
 */
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "owner_name", nullable = false, length = 120)
    private String ownerName;

    @Column(nullable = false, length = 4)
    private String branch;

    @Column(nullable = false, unique = true, length = 8)
    private String number;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountStatus status;

    @Column(name = "status_reason", length = 200)
    private String statusReason;

    /** Lock otimista: defesa extra caso algum fluxo altere a conta sem o lock pessimista. */
    @Version
    private Long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Account() {
        // exigido pelo JPA
    }

    private Account(UUID userId, String ownerName, String branch, String number) {
        this.userId = userId;
        this.ownerName = ownerName;
        this.branch = branch;
        this.number = number;
        this.balance = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        this.status = AccountStatus.ACTIVE;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    /** Toda conta nasce ativa e com saldo zero (RN-07). */
    public static Account open(UUID userId, String ownerName, String branch, String number) {
        return new Account(userId, ownerName, branch, number);
    }

    public void debit(BigDecimal amount) {
        requirePositive(amount);
        ensureActive();
        if (balance.compareTo(amount) < 0) {
            throw new BusinessRuleException("INSUFFICIENT_FUNDS", "Saldo insuficiente.");
        }
        balance = balance.subtract(amount);
        touch();
    }

    public void credit(BigDecimal amount) {
        requirePositive(amount);
        ensureActive();
        balance = balance.add(amount);
        touch();
    }

    public void ensureActive() {
        if (status != AccountStatus.ACTIVE) {
            throw new BusinessRuleException("ACCOUNT_NOT_ACTIVE", "A conta " + number + " não está ativa.");
        }
    }

    public boolean hasFunds(BigDecimal amount) {
        return balance.compareTo(amount) >= 0;
    }

    public boolean isActive() {
        return status == AccountStatus.ACTIVE;
    }

    /** Bloqueio administrativo. Uma conta encerrada não pode ser bloqueada. */
    public void block(String reason) {
        if (status == AccountStatus.CLOSED) {
            throw new BusinessRuleException("INVALID_STATUS", "Conta encerrada não pode ser bloqueada.");
        }
        status = AccountStatus.BLOCKED;
        statusReason = reason;
        touch();
    }

    public void unblock() {
        if (status != AccountStatus.BLOCKED) {
            throw new BusinessRuleException("INVALID_STATUS", "Apenas contas bloqueadas podem ser desbloqueadas.");
        }
        status = AccountStatus.ACTIVE;
        statusReason = null;
        touch();
    }

    /** Encerramento pelo titular: só contas ativas e com saldo zero (RN-09). */
    public void close() {
        if (status != AccountStatus.ACTIVE) {
            throw new BusinessRuleException("INVALID_STATUS", "Apenas contas ativas podem ser encerradas.");
        }
        if (balance.signum() != 0) {
            throw new BusinessRuleException("ACCOUNT_HAS_BALANCE", "Transfira o saldo antes de encerrar a conta.");
        }
        status = AccountStatus.CLOSED;
        statusReason = "Encerrada pelo titular";
        touch();
    }

    public boolean isOwnedBy(UUID candidateUserId) {
        return userId.equals(candidateUserId);
    }

    private static void requirePositive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessRuleException("INVALID_AMOUNT", "O valor deve ser maior que zero.");
        }
    }

    private void touch() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public String getBranch() {
        return branch;
    }

    public String getNumber() {
        return number;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public String getStatusReason() {
        return statusReason;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
