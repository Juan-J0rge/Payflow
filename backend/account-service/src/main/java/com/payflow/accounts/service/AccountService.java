package com.payflow.accounts.service;

import com.payflow.accounts.config.AccountProperties;
import com.payflow.accounts.domain.Account;
import com.payflow.accounts.domain.AccountStatus;
import com.payflow.accounts.repository.AccountRepository;
import com.payflow.accounts.web.dto.AccountDtos.AccountLookupResponse;
import com.payflow.accounts.web.dto.AccountDtos.ChangeAccountStatusRequest;
import com.payflow.common.error.BusinessRuleException;
import com.payflow.common.error.NotFoundException;
import com.payflow.common.security.AuthUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;
import java.util.UUID;

/** Ciclo de vida das contas: abertura, consulta, encerramento e administração. */
@Service
public class AccountService {

    private static final int MAX_NUMBER_ATTEMPTS = 20;

    private final AccountRepository accounts;
    private final AccountProperties properties;
    private final SecureRandom random = new SecureRandom();

    public AccountService(AccountRepository accounts, AccountProperties properties) {
        this.accounts = accounts;
        this.properties = properties;
    }

    @Transactional
    public Account open(AuthUser user) {
        long open = accounts.countByUserIdAndStatusNot(user.id(), AccountStatus.CLOSED);
        if (open >= properties.maxAccountsPerUser()) {
            throw new BusinessRuleException("ACCOUNT_LIMIT_REACHED",
                    "Limite de " + properties.maxAccountsPerUser() + " contas por usuário atingido.");
        }
        String ownerName = user.name() == null || user.name().isBlank() ? user.email() : user.name();
        return accounts.save(Account.open(user.id(), ownerName, properties.branch(), generateNumber()));
    }

    @Transactional(readOnly = true)
    public List<Account> listMine(AuthUser user) {
        return accounts.findAllByUserIdOrderByCreatedAt(user.id());
    }

    /** 404 tanto para conta inexistente quanto para conta de outro usuário (não revela existência). */
    @Transactional(readOnly = true)
    public Account getMine(AuthUser user, UUID accountId) {
        return accounts.findByIdAndUserId(accountId, user.id())
                .orElseThrow(AccountService::accountNotFound);
    }

    @Transactional(readOnly = true)
    public AccountLookupResponse lookup(String number) {
        Account account = accounts.findByNumber(number)
                .orElseThrow(() -> new NotFoundException("ACCOUNT_NOT_FOUND", "Conta " + number + " não encontrada."));
        return new AccountLookupResponse(account.getNumber(), account.getBranch(),
                maskName(account.getOwnerName()), account.getStatus());
    }

    @Transactional
    public Account close(AuthUser user, UUID accountId) {
        Account account = accounts.lockById(accountId)
                .filter(a -> a.isOwnedBy(user.id()))
                .orElseThrow(AccountService::accountNotFound);
        account.close();
        return account;
    }

    @Transactional(readOnly = true)
    public Page<Account> listAll(AccountStatus status, Pageable pageable) {
        return status == null ? accounts.findAll(pageable) : accounts.findAllByStatus(status, pageable);
    }

    /** Administrador só alterna entre ACTIVE e BLOCKED; encerramento é decisão do titular. */
    @Transactional
    public Account changeStatus(UUID accountId, ChangeAccountStatusRequest request) {
        Account account = accounts.lockById(accountId).orElseThrow(AccountService::accountNotFound);
        switch (request.status()) {
            case BLOCKED -> {
                if (request.reason() == null || request.reason().isBlank()) {
                    throw new BusinessRuleException("REASON_REQUIRED", "Informe o motivo do bloqueio.");
                }
                account.block(request.reason().trim());
            }
            case ACTIVE -> account.unblock();
            default -> throw new BusinessRuleException("INVALID_STATUS",
                    "O administrador só pode bloquear ou desbloquear contas.");
        }
        return account;
    }

    /** 8 dígitos aleatórios; a UNIQUE do banco protege contra a (rara) colisão concorrente. */
    private String generateNumber() {
        for (int i = 0; i < MAX_NUMBER_ATTEMPTS; i++) {
            String candidate = String.format("%08d", random.nextInt(100_000_000));
            if (!accounts.existsByNumber(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Não foi possível gerar um número de conta único.");
    }

    /** "Maria Silva Souza" → "Maria S." */
    static String maskName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "";
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0];
        }
        return parts[0] + " " + parts[parts.length - 1].charAt(0) + ".";
    }

    static NotFoundException accountNotFound() {
        return new NotFoundException("ACCOUNT_NOT_FOUND", "Conta não encontrada.");
    }
}
