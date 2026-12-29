package com.clinic.backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.annotation.DirtiesContext;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/** Outbox row -> relay -> Redis -> listener -> WebSocket send. Needs Redis. */
@org.springframework.context.annotation.Import(Containers.class)
@SpringBootTest(properties = "app.events.transport=redis")
@DirtiesContext
class RedisDeliveryTests {

    @Autowired JdbcTemplate jdbc;
    @MockBean SimpMessagingTemplate messaging;

    @Test
    void anOutboxRowReachesTheWebSocketThroughRedis() {
        jdbc.update("INSERT INTO outbox (doctor_id, patient_id) VALUES (?, ?)", 999999L, 999999L);
        verify(messaging, timeout(10000).atLeastOnce())
                .convertAndSend(eq("/topic/stats/999999"), any(Object.class));
    }
}
