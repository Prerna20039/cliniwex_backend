package com.clinic.backend.service;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

/**
 * The key is claimed in the booking transaction. A simultaneous retry waits on the
 * primary key until the first one commits; if it rolls back, the key is free again.
 */
@Component
public class BookingKeys {

    private final JdbcTemplate jdbc;

    public BookingKeys(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Empty if this request is the first to use the key, else the appointment it created. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Long> claim(Long patientId, String key, Long doctorId) {
        if (key.isBlank() || key.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency-Key must be 1 to 100 characters");
        }
        int inserted = jdbc.update("INSERT INTO idempotency_key (patient_id, idem_key, doctor_id) VALUES (?, ?, ?) "
                + "ON CONFLICT (patient_id, idem_key) DO NOTHING", patientId, key, doctorId);
        if (inserted == 1) {
            return Optional.empty();
        }
        return jdbc.queryForObject(
                "SELECT doctor_id, appointment_id FROM idempotency_key WHERE patient_id = ? AND idem_key = ?",
                (rs, i) -> {
                    if (rs.getLong(1) != doctorId) {
                        throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                                "This Idempotency-Key was used for a different request");
                    }
                    return Optional.of(rs.getLong(2));
                }, patientId, key);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void complete(Long patientId, String key, Long appointmentId) {
        jdbc.update("UPDATE idempotency_key SET appointment_id = ? WHERE patient_id = ? AND idem_key = ?",
                appointmentId, patientId, key);
    }

    @Scheduled(fixedDelay = 3_600_000)
    public void purge() {
        jdbc.update("DELETE FROM idempotency_key WHERE created_at < now() - INTERVAL '1 day'");
    }
}
