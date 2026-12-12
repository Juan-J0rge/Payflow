package com.payflow.transactions.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.payflow.transactions.config.DashboardCacheProperties;
import com.payflow.transactions.web.dto.DashboardSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardCacheTest {

    @Mock
    StringRedisTemplate redis;
    @Mock
    ValueOperations<String, String> ops;

    final ObjectMapper mapper = JsonMapper.builder().findAndAddModules().build();
    final UUID userId = UUID.randomUUID();
    DashboardCache cache;

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(ops);
        cache = new DashboardCache(redis, mapper, new DashboardCacheProperties(Duration.ofMinutes(5)));
    }

    private DashboardSummary summary() {
        LocalDate d = LocalDate.of(2026, 12, 1);
        return new DashboardSummary(d, d, new BigDecimal("10.00"), BigDecimal.ZERO, new BigDecimal("10.00"),
                1, List.of(), List.of(new DashboardSummary.DailyTotal(d, new BigDecimal("10.00"), BigDecimal.ZERO)));
    }

    @Test
    void missCalculaEGravaComTtl() throws Exception {
        when(ops.get(DashboardCache.generationKey(userId))).thenReturn("3");
        String key = DashboardCache.dataKey(userId, "3", "q");
        when(ops.get(key)).thenReturn(null);
        AtomicInteger calls = new AtomicInteger();

        DashboardSummary result = cache.getOrCompute(userId, "q", () -> {
            calls.incrementAndGet();
            return summary();
        });

        assertThat(calls).hasValue(1);
        assertThat(result.totalIn()).isEqualByComparingTo("10.00");
        verify(ops).set(eq(key), eq(mapper.writeValueAsString(summary())), eq(Duration.ofMinutes(5)));
    }

    @Test
    void hitNaoConsultaOBanco() throws Exception {
        when(ops.get(DashboardCache.generationKey(userId))).thenReturn(null); // geração inicial "0"
        when(ops.get(DashboardCache.dataKey(userId, "0", "q"))).thenReturn(mapper.writeValueAsString(summary()));

        DashboardSummary result = cache.getOrCompute(userId, "q", () -> {
            throw new AssertionError("não deveria calcular");
        });

        assertThat(result.daily()).hasSize(1);
    }

    @Test
    void redisForaDoArCaiNoCalculoDireto() {
        when(ops.get(anyString())).thenThrow(new RedisConnectionFailureException("down"));

        DashboardSummary result = cache.getOrCompute(userId, "q", this::summary);

        assertThat(result.net()).isEqualByComparingTo("10.00");
        verify(ops, never()).set(anyString(), anyString(), eq(Duration.ofMinutes(5)));
    }

    @Test
    void invalidarIncrementaGeracao() {
        cache.invalidate(List.of(userId));
        verify(ops).increment(DashboardCache.generationKey(userId));
    }
}
