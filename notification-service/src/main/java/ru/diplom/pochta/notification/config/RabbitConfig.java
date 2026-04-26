package ru.diplom.pochta.notification.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    public static final String MAIL_EXCHANGE = "mail.events";
    public static final String NOTIFICATION_QUEUE = "mail.notifications";
    public static final String MAIL_STATUS_QUEUE = "mail.notifications.status";
    public static final String MAIL_SENT_ROUTING_KEY = "mail.sent";
    public static final String MAIL_STATUS_ROUTING_KEY = "mail.status";

    @Bean
    public DirectExchange exchange() {
        return new DirectExchange(MAIL_EXCHANGE);
    }

    @Bean
    public Queue notificationQueue() {
        return new Queue(NOTIFICATION_QUEUE, true);
    }

    @Bean
    public Queue notificationStatusQueue() {
        return new Queue(MAIL_STATUS_QUEUE, true);
    }

    @Bean
    public Binding notificationBinding(Queue notificationQueue, DirectExchange exchange) {
        return BindingBuilder.bind(notificationQueue).to(exchange).with(MAIL_SENT_ROUTING_KEY);
    }

    @Bean
    public Binding notificationStatusBinding(Queue notificationStatusQueue, DirectExchange exchange) {
        return BindingBuilder.bind(notificationStatusQueue).to(exchange).with(MAIL_STATUS_ROUTING_KEY);
    }

    @Bean
    public Jackson2JsonMessageConverter jackson2JsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
