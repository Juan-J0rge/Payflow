package com.payflow.common.money;

import com.payflow.common.error.BusinessRuleException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Regras de representação de dinheiro: sempre {@link BigDecimal} com 2 casas.
 * <p>
 * Por que não {@code double}? 0.1 + 0.2 em double dá 0.30000000000000004 —
 * inaceitável em valores financeiros. {@code BigDecimal} é exato em base 10.
 */
public final class Money {

    public static final int SCALE = 2;

    private Money() {
    }

    /**
     * Normaliza para 2 casas SEM arredondar: "10.5" vira "10.50", mas "10.555" é rejeitado
     * (arredondar silenciosamente um valor informado pelo usuário seria um bug financeiro).
     */
    public static BigDecimal normalize(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessRuleException("INVALID_AMOUNT", "O valor deve ser maior que zero.");
        }
        try {
            return amount.setScale(SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new BusinessRuleException("INVALID_AMOUNT", "O valor deve ter no máximo 2 casas decimais.");
        }
    }

    public static void requireAtMost(BigDecimal amount, BigDecimal limit) {
        if (limit != null && amount.compareTo(limit) > 0) {
            throw new BusinessRuleException("AMOUNT_LIMIT_EXCEEDED",
                    "O valor máximo por operação é R$ " + limit.setScale(SCALE, RoundingMode.HALF_EVEN).toPlainString() + ".");
        }
    }
}
