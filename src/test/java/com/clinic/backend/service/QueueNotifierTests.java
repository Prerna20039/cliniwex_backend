package com.clinic.backend.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QueueNotifierTests {

    @Test
    void countsTheConsultationAndEarlierWaitingPatients() {
        var stats = QueueNotifier.snapshots(List.of(
                new QueueNotifier.Entry(10, 3, "IN_PROGRESS"),
                new QueueNotifier.Entry(11, 4, "WAITING"),
                new QueueNotifier.Entry(12, 6, "WAITING")));

        assertEquals(0, stats.get(10L).getPatientsAhead());
        assertEquals(1, stats.get(11L).getPatientsAhead());
        assertEquals(2, stats.get(12L).getPatientsAhead());
        assertEquals(3, stats.get(12L).getCurrentToken());
        assertEquals(20, stats.get(12L).getEstimatedWaitMinutes());
    }
}
