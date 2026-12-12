package com.payflow.common.web;

import com.payflow.common.error.BusinessRuleException;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * Converte um filtro de período em datas do usuário ({@code from}/{@code to} inclusivos + fuso)
 * para um intervalo de instantes UTC semiaberto {@code [start, end)}, usado nas consultas.
 * <p>
 * Exemplo: from=2026-12-01, to=2026-12-01, zone=America/Maceio →
 * [2026-12-01T03:00Z, 2026-12-02T03:00Z). Sem o fuso, movimentações feitas às 22h no Brasil
 * apareceriam no dia seguinte.
 */
public record DateRange(LocalDate from, LocalDate to, ZoneId zone, Instant start, Instant end) {

    public static final int DEFAULT_DAYS = 30;
    public static final int MAX_DAYS = 366;

    public static DateRange resolve(LocalDate from, LocalDate to, String zoneId) {
        ZoneId zone = parseZone(zoneId);
        LocalDate end = to != null ? to : LocalDate.now(zone);
        LocalDate start = from != null ? from : end.minusDays(DEFAULT_DAYS - 1L);
        if (start.isAfter(end)) {
            throw new BusinessRuleException("INVALID_PERIOD", "A data inicial deve ser anterior ou igual à final.");
        }
        if (ChronoUnit.DAYS.between(start, end) + 1 > MAX_DAYS) {
            throw new BusinessRuleException("PERIOD_TOO_LONG", "O período máximo de consulta é de " + MAX_DAYS + " dias.");
        }
        return new DateRange(start, end, zone,
                start.atStartOfDay(zone).toInstant(),
                end.plusDays(1).atStartOfDay(zone).toInstant());
    }

    public static ZoneId parseZone(String zoneId) {
        if (zoneId == null || zoneId.isBlank()) {
            return ZoneId.of("UTC");
        }
        try {
            return ZoneId.of(zoneId);
        } catch (DateTimeException e) {
            throw new BusinessRuleException("INVALID_ZONE", "Fuso horário inválido: " + zoneId);
        }
    }
}
