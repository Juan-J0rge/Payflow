package com.payflow.notifications.service;

import com.payflow.common.events.EntryDirection;
import com.payflow.common.events.LedgerTransactionCompletedEvent;
import com.payflow.common.events.PaymentStatusChangedEvent;
import com.payflow.notifications.domain.Notification;
import com.payflow.notifications.domain.NotificationType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Regras de "qual evento gera qual notificação" e os textos exibidos ao usuário.
 * Classe pura (sem banco), fácil de testar.
 */
@Component
public class NotificationFactory {

    private static final Locale PT_BR = Locale.of("pt", "BR");

    public List<Notification> from(LedgerTransactionCompletedEvent event) {
        List<Notification> result = new ArrayList<>();
        switch (event.type()) {
            case DEPOSIT -> {
                for (var entry : event.entries()) {
                    if (entry.direction() == EntryDirection.CREDIT) {
                        result.add(new Notification(key(event, entry, NotificationType.DEPOSIT_COMPLETED), entry.userId(),
                                NotificationType.DEPOSIT_COMPLETED, "Depósito realizado",
                                "Depósito de " + money(entry.amount()) + " na conta " + entry.accountNumber() + ".",
                                event.transactionId(), event.occurredAt()));
                    }
                }
            }
            case TRANSFER -> {
                for (var entry : event.entries()) {
                    if (entry.direction() == EntryDirection.DEBIT) {
                        result.add(new Notification(key(event, entry, NotificationType.TRANSFER_SENT), entry.userId(),
                                NotificationType.TRANSFER_SENT, "Transferência enviada",
                                "Você enviou " + money(entry.amount()) + " para " + orDefault(entry.counterpartyName())
                                        + " (conta " + entry.counterpartyAccountNumber() + ").",
                                event.transactionId(), event.occurredAt()));
                    } else {
                        result.add(new Notification(key(event, entry, NotificationType.TRANSFER_RECEIVED), entry.userId(),
                                NotificationType.TRANSFER_RECEIVED, "Transferência recebida",
                                "Você recebeu " + money(entry.amount()) + " de " + orDefault(entry.counterpartyName()) + ".",
                                event.transactionId(), event.occurredAt()));
                    }
                }
            }
            case PAYMENT -> {
                // O pagamento é notificado pelo evento de status (cobre concluído, falho e cancelado).
            }
        }
        return result;
    }

    public List<Notification> from(PaymentStatusChangedEvent event) {
        String amount = money(event.amount());
        String beneficiary = orDefault(event.beneficiaryName());
        return switch (event.toStatus()) {
            case "COMPLETED" -> List.of(payment(event, NotificationType.PAYMENT_COMPLETED, "Pagamento concluído",
                    "Pagamento de " + amount + " para " + beneficiary + " concluído."));
            case "FAILED" -> List.of(payment(event, NotificationType.PAYMENT_FAILED, "Pagamento não realizado",
                    "O pagamento de " + amount + " para " + beneficiary + " falhou"
                            + (event.reason() != null ? ": " + event.reason() : "") + "."));
            case "CANCELLED" -> List.of(payment(event, NotificationType.PAYMENT_CANCELLED, "Pagamento cancelado",
                    "O pagamento de " + amount + " para " + beneficiary + " foi cancelado."));
            default -> List.of();
        };
    }

    private static Notification payment(PaymentStatusChangedEvent event, NotificationType type, String title, String message) {
        return new Notification(event.paymentId() + ":" + type, event.userId(), type, title, message,
                event.paymentId(), event.occurredAt());
    }

    private static String key(LedgerTransactionCompletedEvent event, LedgerTransactionCompletedEvent.Entry entry,
                              NotificationType type) {
        return event.transactionId() + ":" + entry.accountId() + ":" + type;
    }

    /** "R$ 1.234,56" — o NumberFormat usa espaço não separável; trocamos por espaço comum. */
    static String money(BigDecimal value) {
        return NumberFormat.getCurrencyInstance(PT_BR).format(value).replace(' ', ' ');
    }

    private static String orDefault(String name) {
        return name == null || name.isBlank() ? "outra conta" : name;
    }
}
