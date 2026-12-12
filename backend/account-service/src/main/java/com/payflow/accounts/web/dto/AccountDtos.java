package com.payflow.accounts.web.dto;

import com.payflow.accounts.domain.Account;
import com.payflow.accounts.domain.AccountStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * DTOs (records) da API de contas. A entidade JPA nunca é exposta diretamente:
 * o DTO define o contrato público e pode evoluir independente do modelo de banco.
 */
public final class AccountDtos {

    private AccountDtos() {
    }

    public record AccountResponse(UUID id, String branch, String number, String ownerName, BigDecimal balance,
                                  AccountStatus status, String statusReason, Instant createdAt) {
        public static AccountResponse from(Account a) {
            return new AccountResponse(a.getId(), a.getBranch(), a.getNumber(), a.getOwnerName(), a.getBalance(),
                    a.getStatus(), a.getStatusReason(), a.getCreatedAt());
        }
    }

    public record AdminAccountResponse(UUID id, UUID userId, String branch, String number, String ownerName,
                                       BigDecimal balance, AccountStatus status, String statusReason, Instant createdAt) {
        public static AdminAccountResponse from(Account a) {
            return new AdminAccountResponse(a.getId(), a.getUserId(), a.getBranch(), a.getNumber(), a.getOwnerName(),
                    a.getBalance(), a.getStatus(), a.getStatusReason(), a.getCreatedAt());
        }
    }

    /** Resultado da busca por número: o nome é mascarado para não expor dados de terceiros. */
    public record AccountLookupResponse(String number, String branch, String ownerName, AccountStatus status) {
    }

    public record DepositRequest(
            @NotNull(message = "Informe o valor.")
            @DecimalMin(value = "0.01", message = "O valor mínimo é R$ 0,01.")
            @Digits(integer = 17, fraction = 2, message = "Use no máximo 2 casas decimais.")
            BigDecimal amount,
            @Size(max = 140, message = "A descrição pode ter até 140 caracteres.")
            String description) {
    }

    public record TransferRequest(
            @NotNull(message = "Informe a conta de origem.")
            UUID sourceAccountId,
            @NotBlank(message = "Informe a conta de destino.")
            @Pattern(regexp = "\\d{8}", message = "O número da conta tem 8 dígitos.")
            String destinationAccountNumber,
            @NotNull(message = "Informe o valor.")
            @DecimalMin(value = "0.01", message = "O valor mínimo é R$ 0,01.")
            @Digits(integer = 17, fraction = 2, message = "Use no máximo 2 casas decimais.")
            BigDecimal amount,
            @Size(max = 140, message = "A descrição pode ter até 140 caracteres.")
            String description) {
    }

    public record ChangeAccountStatusRequest(
            @NotNull(message = "Informe o novo status.")
            AccountStatus status,
            @Size(max = 200, message = "O motivo pode ter até 200 caracteres.")
            String reason) {
    }
}
