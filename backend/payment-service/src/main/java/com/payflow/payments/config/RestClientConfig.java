package com.payflow.payments.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * Cliente HTTP para o account-service.
 * <p>
 * Timeouts são obrigatórios em chamadas entre serviços: sem eles, um account-service lento
 * prenderia threads do payment-service indefinidamente e a falha se espalharia (efeito cascata).
 */
@Configuration
public class RestClientConfig {

    @Bean
    RestClient accountServiceRestClient(RestClient.Builder builder, PaymentProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        return builder
                .baseUrl(properties.accountServiceUrl())
                .requestFactory(factory)
                .build();
    }
}
