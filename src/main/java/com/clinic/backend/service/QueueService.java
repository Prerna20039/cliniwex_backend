package com.clinic.backend.service;

import com.clinic.backend.dto.Patient.QueueResponse;
import com.clinic.backend.dto.Patient.StatsResponse;
import com.clinic.backend.entity.Appointment;
import com.clinic.backend.entity.Queue;

import java.util.List;

/** The only place that changes queue rows. */
public interface QueueService {
    List<Queue> getQueue(Long doctorId);
    /** Gives the appointment today's next token for its doctor. */
    int enqueue(Appointment appointment);
    void remove(Long appointmentId);
    Queue callNextPatient(Long doctorId);
    Queue completeConsultation(Long doctorId, Long queueId);
    QueueResponse getQueueStatus(Long patientId, Long appointmentId);
    StatsResponse getPatientStats(Long patientId);
}
