package com.payflow.payments.web.dto;

import com.payflow.payments.domain.Payment;
import com.payflow.payments.domain.PaymentStatus;
import com.payflow.payments.domain.PaymentStatusHistory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PaymentDtos {

    private PaymentDtos() {
    }

    public record CreatePaymentRequest(
            @NotNull(message = "Informe a conta de origem.")
            UUID accountId,
            @NotBlank(message = "Informe o beneficiário.")
            @Size(min = 2, max = 120, message = "O beneficiário deve ter entre 2 e 120 caracteres.")
            String beneficiaryName,
            @NotBlank(message = "Informe o código da cobrança.")
            @Pattern(regexp = "^\\d{1,48}$", message = "O código da cobrança deve ter de 1 a 48 dígitos.")
            String billCode,
            @NotNull(message = "Informe o valor.")
            @DecimalMin(value = "0.01", message = "O valor mínimo é R$ 0,01.")
            @Digits(integer = 17, fraction = 2, message = "Use no máximo 2 casas decimais.")
            BigDecimal amount,
            @Size(max = 140, message = "A descrição pode ter até 140 caracteres.")
            String description) {
    }

    public record PaymentResponse(UUID id, UUID accountId, String accountNumber, String beneficiaryName,
                                  String billCode, BigDecimal amount, String description, PaymentStatus status,
                                  String failureReason, UUID transactionId, Instant createdAt, Instant updatedAt) {
        public static PaymentResponse from(Payment p) {
            return new PaymentResponse(p.getId(), p.getAccountId(), p.getAccountNumber(), p.getBeneficiaryName(),
                    p.getBillCode(), p.getAmount(), p.getDescription(), p.getStatus(), p.getFailureReason(),
                    p.getTransactionId(), p.getCreatedAt(), p.getUpdatedAt());
        }
    }

    public record StatusChange(PaymentStatus fromStatus, PaymentStatus toStatus, String reason, Instant changedAt) {
        public static StatusChange from(PaymentStatusHistory h) {
            return new StatusChange(h.getFromStatus(), h.getToStatus(), h.getReason(), h.getChangedAt());
        }
    }

    public record PaymentDetailResponse(UUID id, UUID accountId, String accountNumber, String beneficiaryName,
                                        String billCode, BigDecimal amount, String description, PaymentStatus status,
                                        String failureReason, UUID transactionId, Instant createdAt, Instant updatedAt,
                                        List<StatusChange> history) {
        public static PaymentDetailResponse from(Payment p) {
            return new PaymentDetailResponse(p.getId(), p.getAccountId(), p.getAccountNumber(), p.getBeneficiaryName(),
                    p.getBillCode(), p.getAmount(), p.getDescription(), p.getStatus(), p.getFailureReason(),
                    p.getTransactionId(), p.getCreatedAt(), p.getUpdatedAt(),
                    p.getHistory().stream().map(StatusChange::from).toList());
        }
    }
}
