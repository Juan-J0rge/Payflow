package com.payflow.payments.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Máquina de estados do pagamento (RN-19):
 * <pre>
 * PENDING ──confirmar──► PROCESSING ──débito ok──► COMPLETED
 *    │                        └──débito recusado──► FAILED
 *    └──cancelar/expirar──► CANCELLED
 * </pre>
 * As transições válidas ficam declaradas em um único lugar — fácil de ler e de testar.
 */
public enum PaymentStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED,
    CANCELLED;

    private static final Map<PaymentStatus, Set<PaymentStatus>> ALLOWED = Map.of(
            PENDING, EnumSet.of(PROCESSING, CANCELLED),
            PROCESSING, EnumSet.of(COMPLETED, FAILED),
            COMPLETED, EnumSet.noneOf(PaymentStatus.class),
            FAILED, EnumSet.noneOf(PaymentStatus.class),
            CANCELLED, EnumSet.noneOf(PaymentStatus.class));

    public boolean canTransitionTo(PaymentStatus target) {
        return ALLOWED.get(this).contains(target);
    }

    public boolean isFinal() {
        return ALLOWED.get(this).isEmpty();
    }
}
