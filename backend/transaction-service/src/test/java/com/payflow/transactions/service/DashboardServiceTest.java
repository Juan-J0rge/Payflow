package com.payflow.transactions.service;

import com.payflow.common.error.BusinessRuleException;
import com.payflow.transactions.web.dto.DashboardSummary.DailyTotal;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DashboardServiceTest {

    @Test
    void preencheDiasSemMovimentoComZero() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 4);
        List<Object[]> rows = List.of(
                new Object[]{Date.valueOf("2026-12-02"), new BigDecimal("100.00"), new BigDecimal("0")},
                new Object[]{LocalDate.of(2026, 12, 4), new BigDecimal("0"), new BigDecimal("25.50")});

        List<DailyTotal> daily = DashboardService.fillDays(from, to, rows);

        assertThat(daily).hasSize(4);
        assertThat(daily).extracting(DailyTotal::date).containsExactly(
                from, from.plusDays(1), from.plusDays(2), to);
        assertThat(daily.get(0).totalIn()).isEqualByComparingTo("0");
        assertThat(daily.get(1).totalIn()).isEqualByComparingTo("100.00");
        assertThat(daily.get(2).totalOut()).isEqualByComparingTo("0");
        assertThat(daily.get(3).totalOut()).isEqualByComparingTo("25.50");
    }

    @Test
    void ordenacaoPadraoEDataMaisRecente() {
        Sort sort = MovementQueryService.parseSort(null);
        assertThat(sort.getOrderFor("occurredAt").getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void ordenacaoPorValorCrescenteComDesempatePorId() {
        Sort sort = MovementQueryService.parseSort("amount,asc");
        assertThat(sort.getOrderFor("amount").getDirection()).isEqualTo(Sort.Direction.ASC);
        assertThat(sort.getOrderFor("id")).isNotNull();
    }

    @Test
    void recusaOrdenacaoPorCampoNaoPermitido() {
        assertThatThrownBy(() -> MovementQueryService.parseSort("userId,asc"))
                .isInstanceOf(BusinessRuleException.class);
    }
}
