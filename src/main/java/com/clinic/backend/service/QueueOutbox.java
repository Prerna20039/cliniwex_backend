package com.clinic.backend.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** MANDATORY: the event commits or rolls back together with the queue change. */
@Component
public class QueueOutbox {

    private final JdbcTemplate jdbc;

    public QueueOutbox(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void add(Long doctorId, Long alsoNotifyPatientId) {
        jdbc.update("INSERT INTO outbox (doctor_id, patient_id) VALUES (?, ?)", doctorId, alsoNotifyPatientId);
    }
}
