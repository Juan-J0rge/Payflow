package com.payflow.transactions.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Resumo do dashboard. Totais consideram apenas movimentações COMPLETED.
 * O saldo atual NÃO está aqui: ele vem do account-service (fonte da verdade, consistência forte).
 */
public record DashboardSummary(
        LocalDate from,
        LocalDate to,
        BigDecimal totalIn,
        BigDecimal totalOut,
        BigDecimal net,
        long transactionCount,
        List<MovementResponse> recent,
        List<DailyTotal> daily
) {

    public record DailyTotal(LocalDate date, BigDecimal totalIn, BigDecimal totalOut) {
    }
}
