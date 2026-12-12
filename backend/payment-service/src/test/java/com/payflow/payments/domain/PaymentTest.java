package com.payflow.payments.domain;

import com.payflow.common.error.ConflictException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentTest {

    private final Instant now = Instant.parse("2026-12-10T12:00:00Z");

    private Payment newPayment() {
        return Payment.create(UUID.randomUUID(), UUID.randomUUID(), "11111111", "Energia S.A.", "123456",
                new BigDecimal("150.00"), "Conta de luz", "key", now);
    }

    @Test
    void criacaoRegistraPrimeiroHistorico() {
        Payment p = newPayment();
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(p.getHistory()).singleElement()
                .satisfies(h -> {
                    assertThat(h.getFromStatus()).isNull();
                    assertThat(h.getToStatus()).isEqualTo(PaymentStatus.PENDING);
                });
    }

    @Test
    void fluxoFelizRegistraTodasAsTransicoes() {
        Payment p = newPayment();
        UUID tx = UUID.randomUUID();
        p.transitionTo(PaymentStatus.PROCESSING, "Confirmado", now.plusSeconds(1));
        p.complete(tx, now.plusSeconds(2));

        assertThat(p.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(p.getTransactionId()).isEqualTo(tx);
        assertThat(p.getHistory()).extracting(PaymentStatusHistory::getToStatus)
                .containsExactly(PaymentStatus.PENDING, PaymentStatus.PROCESSING, PaymentStatus.COMPLETED);
    }

    @Test
    void falhaGuardaOMotivo() {
        Payment p = newPayment();
        p.transitionTo(PaymentStatus.PROCESSING, "Confirmado", now);
        p.fail("Saldo insuficiente.", now);
        assertThat(p.getFailureReason()).isEqualTo("Saldo insuficiente.");
    }

    @Test
    void transicaoInvalidaNaoAlteraEstadoNemHistorico() {
        Payment p = newPayment();
        assertThatThrownBy(() -> p.complete(UUID.randomUUID(), now))
                .isInstanceOf(ConflictException.class)
                .extracting("code").isEqualTo("INVALID_STATUS_TRANSITION");
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(p.getHistory()).hasSize(1);
    }
}
