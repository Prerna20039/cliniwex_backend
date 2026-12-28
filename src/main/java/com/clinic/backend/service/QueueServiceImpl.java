package com.clinic.backend.service;

import com.clinic.backend.dto.Patient.QueueResponse;
import com.clinic.backend.dto.Patient.StatsResponse;
import com.clinic.backend.entity.Appointment;
import com.clinic.backend.entity.Queue;
import com.clinic.backend.repository.AppointmentRepository;
import com.clinic.backend.repository.DoctorRepository;
import com.clinic.backend.repository.QueueRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@Service
public class QueueServiceImpl implements QueueService {

    private static final int MINUTES_PER_PATIENT = 10;

    private final QueueRepository queues;
    private final AppointmentRepository appointments;
    private final DoctorRepository doctors;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public QueueServiceImpl(QueueRepository queues,
                            AppointmentRepository appointments,
                            DoctorRepository doctors,
                            ApplicationEventPublisher events,
                            Clock clock) {
        this.queues = queues;
        this.appointments = appointments;
        this.doctors = doctors;
        this.events = events;
        this.clock = clock;
    }

    @Override
    public List<Queue> getQueue(Long doctorId) {
        return queues.findByDoctorIdAndQueueDateAndStatusInOrderByTokenNumberAsc(
                doctorId, today(), List.of("IN_PROGRESS", "WAITING"));
    }

    @Override
    @Transactional
    public int enqueue(Appointment appointment) {
        Long doctorId = appointment.getDoctorId();
        lock(doctorId);
        int token = queues.findFirstByDoctorIdAndQueueDateOrderByTokenNumberDesc(doctorId, today())
                .map(q -> q.getTokenNumber() + 1)
                .orElse(1);

        Queue entry = new Queue();
        entry.setAppointmentId(appointment.getAppointmentId());
        entry.setDoctorId(doctorId);
        entry.setQueueDate(today());
        entry.setTokenNumber(token);
        entry.setStatus("WAITING");
        queues.save(entry);

        events.publishEvent(new QueueChanged(doctorId, null));
        return token;
    }

    @Override
    @Transactional
    public void remove(Long appointmentId) {
        queues.findByAppointmentId(appointmentId).ifPresent(entry -> {
            lock(entry.getDoctorId());
            if ("IN_PROGRESS".equals(entry.getStatus())) {
                throw conflict("Consultation is already in progress");
            }
            entry.setStatus("CANCELLED");
            queues.save(entry);
            Long patientId = appointments.findById(appointmentId)
                    .map(Appointment::getPatientId).orElse(null);
            events.publishEvent(new QueueChanged(entry.getDoctorId(), patientId));
        });
    }

    @Override
    @Transactional
    public Queue callNextPatient(Long doctorId) {
        lock(doctorId);
        if (queues.countByDoctorIdAndQueueDateAndStatus(doctorId, today(), "IN_PROGRESS") > 0) {
            throw conflict("Already a patient in consultation");
        }
        Queue next = queues
                .findFirstByDoctorIdAndQueueDateAndStatusOrderByTokenNumberAsc(doctorId, today(), "WAITING")
                .orElseThrow(() -> conflict("No waiting patients"));
        next.setStatus("IN_PROGRESS");
        queues.save(next);
        events.publishEvent(new QueueChanged(doctorId, null));
        return next;
    }

    @Override
    @Transactional
    public Queue completeConsultation(Long doctorId, Long queueId) {
        lock(doctorId);
        Queue entry = queues.findById(queueId)
                .filter(q -> doctorId.equals(q.getDoctorId()))
                .orElseThrow(() -> notFound("Queue entry not found"));
        if (!"IN_PROGRESS".equals(entry.getStatus())) {
            throw conflict("Only the patient in consultation can be completed");
        }
        entry.setStatus("DONE");
        queues.save(entry);

        Long patientId = null;
        Appointment appointment = appointments.findById(entry.getAppointmentId()).orElse(null);
        if (appointment != null) {
            appointment.setStatus("COMPLETED");
            appointments.save(appointment);
            patientId = appointment.getPatientId();
        }
        events.publishEvent(new QueueChanged(doctorId, patientId));
        return entry;
    }

    @Override
    public QueueResponse getQueueStatus(Long patientId, Long appointmentId) {
        appointments.findById(appointmentId)
                .filter(a -> patientId.equals(a.getPatientId()))
                .orElseThrow(() -> notFound("Appointment not found"));
        Queue entry = queues.findByAppointmentId(appointmentId)
                .orElseThrow(() -> notFound("Not in the queue yet"));

        int ahead = ahead(entry);
        QueueResponse response = new QueueResponse();
        response.setTokenNumber(entry.getTokenNumber());
        response.setCurrentToken(currentToken(entry.getDoctorId()));
        response.setPosition(ahead);
        response.setStatus(entry.getStatus());
        response.setEstimatedWaitingTime(ahead * MINUTES_PER_PATIENT + " mins");
        return response;
    }

    /** All zeros when the patient has no active place in today's queue. */
    @Override
    public StatsResponse getPatientStats(Long patientId) {
        StatsResponse response = new StatsResponse();
        appointments.findByPatientIdAndAppointmentDate(patientId, today())
                .filter(a -> "ACCEPTED".equals(a.getStatus()))
                .flatMap(a -> queues.findByAppointmentId(a.getAppointmentId()))
                .ifPresent(entry -> {
                    int ahead = ahead(entry);
                    response.setYourToken(entry.getTokenNumber());
                    response.setCurrentToken(currentToken(entry.getDoctorId()));
                    response.setPatientsAhead(ahead);
                    response.setEstimatedWaitMinutes(ahead * MINUTES_PER_PATIENT);
                });
        return response;
    }

    private int ahead(Queue entry) {
        if (!"WAITING".equals(entry.getStatus())) {
            return 0;
        }
        long waiting = queues.countByDoctorIdAndQueueDateAndStatusAndTokenNumberLessThan(
                entry.getDoctorId(), today(), "WAITING", entry.getTokenNumber());
        long inRoom = queues.countByDoctorIdAndQueueDateAndStatus(entry.getDoctorId(), today(), "IN_PROGRESS");
        return (int) (waiting + inRoom);
    }

    private int currentToken(Long doctorId) {
        return queues
                .findFirstByDoctorIdAndQueueDateAndStatusOrderByTokenNumberAsc(doctorId, today(), "IN_PROGRESS")
                .map(Queue::getTokenNumber)
                .orElse(0);
    }

    private void lock(Long doctorId) {
        doctors.lockById(doctorId).orElseThrow(() -> notFound("Doctor not found"));
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private static ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }
}
