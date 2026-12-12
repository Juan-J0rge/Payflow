package com.payflow.common.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.payflow.common.messaging.RabbitTopology.*;

/**
 * Declara TODA a topologia em todos os serviços que usam RabbitMQ.
 * <p>
 * Por quê em todos? Declarações no RabbitMQ são idempotentes. Se só o consumidor declarasse
 * sua fila e o produtor subisse antes, as mensagens publicadas nesse intervalo seriam
 * descartadas (exchange sem fila ligada). Declarando em todos, quem subir primeiro cria tudo.
 * O RabbitAdmin do Spring Boot aplica as declarações na primeira conexão.
 */
@Configuration
public class RabbitMessagingConfig {

    /**
     * JSON nas mensagens, usando o ObjectMapper do Spring Boot (datas ISO-8601, BigDecimal preciso).
     * alwaysConvertToInferredType: o tipo do payload é deduzido do parâmetro do @RabbitListener,
     * e não de um header com o nome da classe Java — produtor e consumidor ficam desacoplados
     * do nome das classes, apenas do formato JSON.
     */
    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(objectMapper);
        converter.setAlwaysConvertToInferredType(true);
        return converter;
    }

    @Bean
    Declarables payflowTopology() {
        TopicExchange events = new TopicExchange(EVENTS_EXCHANGE, true, false);
        DirectExchange dlx = new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);

        List<Declarable> d = new ArrayList<>(List.of(events, dlx));
        bind(d, events, dlx, Q_TRANSACTION_LEDGER_EVENTS, RK_LEDGER_TRANSACTION_COMPLETED);
        bind(d, events, dlx, Q_NOTIFICATION_LEDGER_EVENTS, RK_LEDGER_TRANSACTION_COMPLETED);
        bind(d, events, dlx, Q_TRANSACTION_PAYMENT_EVENTS, RK_PAYMENT_STATUS_CHANGED);
        bind(d, events, dlx, Q_NOTIFICATION_PAYMENT_EVENTS, RK_PAYMENT_STATUS_CHANGED);
        bind(d, events, dlx, Q_ACCOUNT_PAYMENT_DEBIT_REQUESTS, RK_PAYMENT_DEBIT_REQUESTED);
        bind(d, events, dlx, Q_PAYMENT_DEBIT_RESULTS, RK_PAYMENT_DEBIT_PROCESSED);
        return new Declarables(d);
    }

    /**
     * Cria a fila principal (durável, com dead-lettering) + sua DLQ, e as ligações.
     * Quando o listener rejeita a mensagem após esgotar os retries, o RabbitMQ a move
     * para {@code payflow.events.dlx} com routing key = nome da fila, que cai em {@code <fila>.dlq}.
     */
    private static void bind(List<Declarable> d, TopicExchange events, DirectExchange dlx,
                             String queueName, String routingKey) {
        Queue queue = QueueBuilder.durable(queueName)
                .withArguments(Map.of(
                        "x-dead-letter-exchange", DEAD_LETTER_EXCHANGE,
                        "x-dead-letter-routing-key", queueName))
                .build();
        Queue dlq = QueueBuilder.durable(queueName + DLQ_SUFFIX).build();
        Binding main = BindingBuilder.bind(queue).to(events).with(routingKey);
        Binding dead = BindingBuilder.bind(dlq).to(dlx).with(queueName);
        d.addAll(List.of(queue, dlq, main, dead));
    }
}
