package com.clinic.backend.config;

import com.clinic.backend.service.QueueChanged;
import com.clinic.backend.service.QueueNotifier;
import com.clinic.backend.service.QueueSignalBus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.io.IOException;
import java.io.UncheckedIOException;

/** Several instances: each one hears every change and updates its own WebSocket clients. */
@Configuration
@ConditionalOnProperty(name = "app.events.transport", havingValue = "redis")
public class RedisSignalConfig {

    private static final String CHANNEL = "queue-changed";

    @Bean
    public QueueSignalBus redisSignalBus(StringRedisTemplate redis, ObjectMapper json) {
        return change -> {
            try {
                redis.convertAndSend(CHANNEL, json.writeValueAsString(change));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        };
    }

    @Bean
    public RedisMessageListenerContainer queueListener(RedisConnectionFactory connections,
                                                       QueueNotifier notifier,
                                                       ObjectMapper json) {
        // One thread, so an older snapshot cannot overtake a newer one
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setDaemon(true);
        executor.setThreadNamePrefix("queue-signal-");
        executor.initialize();

        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connections);
        container.setTaskExecutor(executor);
        container.addMessageListener((message, pattern) -> {
            try {
                notifier.push(json.readValue(message.getBody(), QueueChanged.class));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }, new ChannelTopic(CHANNEL));
        return container;
    }
}
