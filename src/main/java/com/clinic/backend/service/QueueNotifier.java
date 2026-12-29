package com.clinic.backend.service;

import com.clinic.backend.dto.Patient.StatsResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class QueueNotifier {

    record Entry(long patientId, int token, String status) {}

    private final JdbcTemplate jdbc;
    private final QueueService queueService;
    private final SimpMessagingTemplate messaging;
    private final Clock clock;

    public QueueNotifier(JdbcTemplate jdbc,
                         QueueService queueService,
                         SimpMessagingTemplate messaging,
                         Clock clock) {
        this.jdbc = jdbc;
        this.queueService = queueService;
        this.messaging = messaging;
        this.clock = clock;
    }

    /** Sends each affected patient on this instance a fresh snapshot from the database. */
    @Transactional(readOnly = true)
    public void push(QueueChanged event) {
        // One query for the whole queue, instead of several per waiting patient
        List<Entry> entries = jdbc.query(
                "SELECT a.patient_id, q.token_number, q.status FROM queue q "
                        + "JOIN appointments a ON a.appointment_id = q.appointment_id "
                        + "WHERE q.doctor_id = ? AND q.queue_date = ? AND a.status = 'ACCEPTED' "
                        + "AND q.status IN ('IN_PROGRESS', 'WAITING') ORDER BY q.token_number",
                (rs, i) -> new Entry(rs.getLong(1), rs.getInt(2), rs.getString(3)),
                event.doctorId(), LocalDate.now(clock));

        Map<Long, StatsResponse> updates = snapshots(entries);
        Long other = event.alsoNotifyPatientId();
        if (other != null && !updates.containsKey(other)) {
            updates.put(other, queueService.getPatientStats(other));
        }
        updates.forEach((patientId, stats) ->
                messaging.convertAndSend("/topic/stats/" + patientId, stats));
    }

    /** Entries must be in token order. */
    static Map<Long, StatsResponse> snapshots(List<Entry> entries) {
        int current = entries.stream()
                .filter(e -> "IN_PROGRESS".equals(e.status()))
                .mapToInt(Entry::token)
                .findFirst().orElse(0);
        int ahead = current == 0 ? 0 : 1; // the patient in consultation

        Map<Long, StatsResponse> result = new LinkedHashMap<>();
        for (Entry entry : entries) {
            boolean waiting = "WAITING".equals(entry.status());
            int patientsAhead = waiting ? ahead++ : 0;
            StatsResponse stats = new StatsResponse();
            stats.setYourToken(entry.token());
            stats.setCurrentToken(current);
            stats.setPatientsAhead(patientsAhead);
            stats.setEstimatedWaitMinutes(patientsAhead * QueueServiceImpl.MINUTES_PER_PATIENT);
            result.put(entry.patientId(), stats);
        }
        return result;
    }
}
