package com.payflow.transactions.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.payflow.transactions.config.DashboardCacheProperties;
import com.payflow.transactions.web.dto.DashboardSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Cache do dashboard no Redis, padrão <b>Cache-Aside</b> escrito à mão (para ficar visível):
 * <ol>
 *   <li>procura no Redis;</li>
 *   <li>se não achar (miss), calcula no PostgreSQL;</li>
 *   <li>grava no Redis com TTL e devolve.</li>
 * </ol>
 * <b>Invalidação por geração</b>: cada usuário tem um contador {@code dashboard:gen:{userId}} que
 * faz parte da chave dos dados. Quando chega uma movimentação nova, incrementamos o contador (INCR,
 * atômico): as chaves antigas simplesmente deixam de ser lidas e expiram pelo TTL. Isso evita
 * procurar e apagar chaves por padrão (KEYS/SCAN), que é lento e bloqueante em Redis grandes.
 * Bônus: se uma invalidação ocorrer enquanto um resumo está sendo calculado, o resultado é gravado
 * na geração antiga e nunca será servido — sem dado desatualizado.
 * <p>
 * Por que cachear? O dashboard é a tela mais acessada e agrega várias consultas (somas, contagem,
 * série diária); o dado muda pouco em relação ao número de leituras.
 * <p>
 * Redis fora do ar NUNCA quebra o dashboard: qualquer erro cai no cálculo direto no banco.
 */
@Component
public class DashboardCache {

    private static final Logger log = LoggerFactory.getLogger(DashboardCache.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final DashboardCacheProperties properties;

    public DashboardCache(StringRedisTemplate redis, ObjectMapper objectMapper, DashboardCacheProperties properties) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public DashboardSummary getOrCompute(UUID userId, String queryKey, Supplier<DashboardSummary> loader) {
        String key = null;
        try {
            key = dataKey(userId, currentGeneration(userId), queryKey);
            String cached = redis.opsForValue().get(key);
            if (cached != null) {
                return objectMapper.readValue(cached, DashboardSummary.class);
            }
        } catch (Exception e) {
            log.warn("Falha ao ler cache do dashboard: {}", e.getMessage());
        }

        DashboardSummary summary = loader.get();

        if (key != null) {
            try {
                redis.opsForValue().set(key, objectMapper.writeValueAsString(summary), properties.ttl());
            } catch (Exception e) {
                log.warn("Falha ao gravar cache do dashboard: {}", e.getMessage());
            }
        }
        return summary;
    }

    public void invalidate(Collection<UUID> userIds) {
        for (UUID userId : userIds) {
            try {
                redis.opsForValue().increment(generationKey(userId));
            } catch (Exception e) {
                // Sem invalidação, o pior caso é um resumo desatualizado por até 1 TTL.
                log.warn("Falha ao invalidar cache do dashboard do usuário {}: {}", userId, e.getMessage());
            }
        }
    }

    private String currentGeneration(UUID userId) {
        String gen = redis.opsForValue().get(generationKey(userId));
        return gen == null ? "0" : gen;
    }

    static String generationKey(UUID userId) {
        return "dashboard:gen:" + userId;
    }

    static String dataKey(UUID userId, String generation, String queryKey) {
        return "dashboard:" + userId + ":" + generation + ":" + queryKey;
    }
}
