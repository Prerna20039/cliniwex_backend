package com.clinic.backend.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * One queue_session row per doctor per day. Every queue change locks that row
 * BEFORE reading queue or appointment rows, and holds it until commit.
 * Plain SQL, so nothing is cached by JPA before the lock is held.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class QueueSessions {

    private final JdbcTemplate jdbc;

    public QueueSessions(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void lock(Long doctorId, LocalDate date) {
        jdbc.update("INSERT INTO queue_session (doctor_id, queue_date) VALUES (?, ?) "
                + "ON CONFLICT (doctor_id, queue_date) DO UPDATE SET last_token = queue_session.last_token",
                doctorId, date);
    }

    /** Does nothing if the appointment does not exist; the caller then reports 404. */
    public void lockForAppointment(Long appointmentId) {
        jdbc.query("SELECT doctor_id, appointment_date FROM appointments WHERE appointment_id = ?",
                        (rs, i) -> new Day(rs.getLong(1), rs.getObject(2, LocalDate.class)), appointmentId)
                .forEach(day -> lock(day.doctorId(), day.date()));
    }

    /** Does nothing if the entry does not exist; the caller then reports 404. */
    public void lockForQueueEntry(Long queueId) {
        jdbc.query("SELECT doctor_id, queue_date FROM queue WHERE queue_id = ?",
                        (rs, i) -> new Day(rs.getLong(1), rs.getObject(2, LocalDate.class)), queueId)
                .forEach(day -> lock(day.doctorId(), day.date()));
    }

    public int nextToken(Long doctorId, LocalDate date) {
        return jdbc.queryForObject("INSERT INTO queue_session (doctor_id, queue_date, last_token) VALUES (?, ?, 1) "
                + "ON CONFLICT (doctor_id, queue_date) DO UPDATE SET last_token = queue_session.last_token + 1 "
                + "RETURNING last_token", Integer.class, doctorId, date);
    }

    private record Day(Long doctorId, LocalDate date) {}
}
