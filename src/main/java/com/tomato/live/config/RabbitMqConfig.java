package com.tomato.live.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "tomato.infra.mode", havingValue = "full", matchIfMissing = true)
public class RabbitMqConfig {

    public static final String DISPATCH_EXCHANGE = "tomato.dispatch.exchange";
    public static final String DISPATCH_READY_QUEUE = "tomato.dispatch.ready";
    public static final String DISPATCH_READY_ROUTING_KEY = "dispatch.ready";
    public static final String DISPATCH_DLQ = "tomato.dispatch.dlq";

    @Bean
    public DirectExchange dispatchExchange() {
        return new DirectExchange(DISPATCH_EXCHANGE, true, false);
    }

    @Bean
    public Queue dispatchReadyQueue() {
        return QueueBuilder.durable(DISPATCH_READY_QUEUE)
                .withArgument("x-dead-letter-exchange", "")
                .withArgument("x-dead-letter-routing-key", DISPATCH_DLQ)
                .build();
    }

    @Bean
    public Queue dispatchDeadLetterQueue() {
        return QueueBuilder.durable(DISPATCH_DLQ).build();
    }

    @Bean
    public Binding dispatchReadyBinding(Queue dispatchReadyQueue, DirectExchange dispatchExchange) {
        return BindingBuilder.bind(dispatchReadyQueue)
                .to(dispatchExchange)
                .with(DISPATCH_READY_ROUTING_KEY);
    }

    @Bean
    public MessageConverter jacksonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
