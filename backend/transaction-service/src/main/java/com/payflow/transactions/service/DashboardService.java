package com.payflow.transactions.service;

import com.payflow.common.web.DateRange;
import com.payflow.transactions.cache.DashboardCache;
import com.payflow.transactions.domain.MovementDirection;
import com.payflow.transactions.domain.MovementStatus;
import com.payflow.transactions.repository.MovementRepository;
import com.payflow.transactions.web.dto.DashboardSummary;
import com.payflow.transactions.web.dto.DashboardSummary.DailyTotal;
import com.payflow.transactions.web.dto.MovementResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class DashboardService {

    private final MovementRepository movements;
    private final DashboardCache cache;
    private final TransactionTemplate readOnlyTx;

    public DashboardService(MovementRepository movements, DashboardCache cache, TransactionTemplate transactionTemplate) {
        this.movements = movements;
        this.cache = cache;
        this.readOnlyTx = new TransactionTemplate(transactionTemplate.getTransactionManager());
        this.readOnlyTx.setReadOnly(true);
    }

    public DashboardSummary summary(UUID userId, LocalDate from, LocalDate to, String zone) {
        DateRange range = DateRange.resolve(from, to, zone);
        String queryKey = range.from() + ":" + range.to() + ":" + range.zone().getId();
        return cache.getOrCompute(userId, queryKey, () -> readOnlyTx.execute(status -> compute(userId, range)));
    }

    DashboardSummary compute(UUID userId, DateRange range) {
        BigDecimal totalIn = movements.sumAmount(userId, MovementDirection.IN, MovementStatus.COMPLETED, range.start(), range.end());
        BigDecimal totalOut = movements.sumAmount(userId, MovementDirection.OUT, MovementStatus.COMPLETED, range.start(), range.end());
        long count = movements.countByUserIdAndStatusAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(
                userId, MovementStatus.COMPLETED, range.start(), range.end());
        List<MovementResponse> recent = movements.findTop5ByUserIdOrderByOccurredAtDesc(userId).stream()
                .map(MovementResponse::from).toList();
        List<DailyTotal> daily = fillDays(range.from(), range.to(),
                movements.dailyTotals(userId, range.zone().getId(), range.start(), range.end()));
        return new DashboardSummary(range.from(), range.to(), totalIn, totalOut, totalIn.subtract(totalOut),
                count, recent, daily);
    }

    /** O banco só devolve dias com movimento; o gráfico precisa de TODOS os dias (os vazios com zero). */
    static List<DailyTotal> fillDays(LocalDate from, LocalDate to, List<Object[]> rows) {
        Map<LocalDate, DailyTotal> byDay = new HashMap<>();
        for (Object[] row : rows) {
            LocalDate day = toLocalDate(row[0]);
            byDay.put(day, new DailyTotal(day, toBigDecimal(row[1]), toBigDecimal(row[2])));
        }
        List<DailyTotal> result = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            result.add(byDay.getOrDefault(d, new DailyTotal(d, BigDecimal.ZERO, BigDecimal.ZERO)));
        }
        return result;
    }

    private static LocalDate toLocalDate(Object value) {
        if (value instanceof LocalDate ld) {
            return ld;
        }
        if (value instanceof java.sql.Date sd) {
            return sd.toLocalDate();
        }
        return LocalDate.parse(value.toString());
    }

    private static BigDecimal toBigDecimal(Object value) {
        if (value instanceof BigDecimal bd) {
            return bd;
        }
        return new BigDecimal(value.toString());
    }
}
