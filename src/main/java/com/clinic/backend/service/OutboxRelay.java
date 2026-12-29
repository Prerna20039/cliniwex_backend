package com.clinic.backend.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Delivery is at least once: a crash after publishing but before commit sends the
 * event again. That is safe, because an event only says "recompute this queue".
 */
@Component
public class OutboxRelay {

    private record Row(long id, long doctorId, Long patientId) {}

    private final JdbcTemplate jdbc;
    private final QueueSignalBus bus;

    public OutboxRelay(JdbcTemplate jdbc, QueueSignalBus bus) {
        this.jdbc = jdbc;
        this.bus = bus;
    }

    @Scheduled(fixedDelayString = "${app.outbox.delay-ms:200}")
    @Transactional
    public void relay() {
        // SKIP LOCKED: instances take different rows instead of waiting for each other
        List<Row> rows = jdbc.query(
                "SELECT id, doctor_id, patient_id FROM outbox WHERE published_at IS NULL "
                        + "ORDER BY id LIMIT 100 FOR UPDATE SKIP LOCKED",
                (rs, i) -> new Row(rs.getLong(1), rs.getLong(2), rs.getObject(3, Long.class)));
        // Identical events collapse into one: each only says "recompute this queue"
        rows.stream()
                .map(row -> new QueueChanged(row.doctorId(), row.patientId()))
                .distinct()
                .forEach(bus::publish);
        jdbc.batchUpdate("UPDATE outbox SET published_at = now() WHERE id = ?",
                rows.stream().map(row -> new Object[] { row.id() }).toList());
    }

    @Scheduled(fixedDelay = 3_600_000)
    public void purge() {
        jdbc.update("DELETE FROM outbox WHERE published_at < now() - INTERVAL '1 day'");
    }
}
