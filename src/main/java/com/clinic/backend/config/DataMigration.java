package com.clinic.backend.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** One-off repair of rows written by the old code. Safe to run on every start. */
@Component
public class DataMigration implements ApplicationRunner {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;

    public DataMigration(JdbcTemplate jdbc, PasswordEncoder encoder) {
        this.jdbc = jdbc;
        this.encoder = encoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        jdbc.query("SELECT id, password FROM doctors WHERE password IS NOT NULL AND password NOT LIKE '$2%'",
                (rs, i) -> new Object[] { rs.getLong(1), rs.getString(2) })
            .forEach(row -> jdbc.update("UPDATE doctors SET password = ? WHERE id = ?",
                    encoder.encode((String) row[1]), row[0]));

        jdbc.update("UPDATE queue q SET doctor_id = a.doctor_id FROM appointments a "
                + "WHERE q.appointment_id = a.appointment_id AND q.doctor_id IS NULL");
        jdbc.update("UPDATE queue q SET queue_date = a.appointment_date FROM appointments a "
                + "WHERE q.appointment_id = a.appointment_id AND q.queue_date IS NULL");
    }
}
