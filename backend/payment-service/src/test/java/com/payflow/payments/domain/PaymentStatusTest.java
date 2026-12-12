package com.payflow.payments.domain;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Tabela completa da máquina de estados: cada par (origem, destino) com o resultado esperado. */
class PaymentStatusTest {

    @ParameterizedTest(name = "{0} -> {1} permitido? {2}")
    @CsvSource({
            "PENDING,    PROCESSING, true",
            "PENDING,    CANCELLED,  true",
            "PENDING,    COMPLETED,  false",
            "PENDING,    FAILED,     false",
            "PROCESSING, COMPLETED,  true",
            "PROCESSING, FAILED,     true",
            "PROCESSING, CANCELLED,  false",
            "PROCESSING, PENDING,    false",
            "COMPLETED,  FAILED,     false",
            "COMPLETED,  CANCELLED,  false",
            "FAILED,     PROCESSING, false",
            "CANCELLED,  PENDING,    false"
    })
    void transicoes(PaymentStatus from, PaymentStatus to, boolean allowed) {
        assertThat(from.canTransitionTo(to)).isEqualTo(allowed);
    }

    @ParameterizedTest
    @CsvSource({"PENDING, false", "PROCESSING, false", "COMPLETED, true", "FAILED, true", "CANCELLED, true"})
    void estadosFinais(PaymentStatus status, boolean isFinal) {
        assertThat(status.isFinal()).isEqualTo(isFinal);
    }
}
