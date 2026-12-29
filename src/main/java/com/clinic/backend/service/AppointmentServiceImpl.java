package com.clinic.backend.service;

import com.clinic.backend.dto.Patient.AppointmentRequest;
import com.clinic.backend.entity.Appointment;
import com.clinic.backend.exception.DuplicateAppointmentException;
import com.clinic.backend.entity.Doctor;
import com.clinic.backend.repository.DoctorRepository;
import com.clinic.backend.repository.AppointmentRepository;
import com.clinic.backend.security.AuthUser;
import com.clinic.backend.security.Role;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class AppointmentServiceImpl implements AppointmentService {

    private final AppointmentRepository repo;
    private final QueueSessions sessions;
    private final QueueService queueService;
    private final Clock clock;
    private final DoctorRepository doctors;
    private final BookingKeys keys;

    public AppointmentServiceImpl(AppointmentRepository repo,
                                  QueueSessions sessions,
                                  QueueService queueService,
                                  Clock clock,
                                  DoctorRepository doctors,
                                  BookingKeys keys) {
        this.doctors = doctors;
        this.keys = keys;
        this.repo = repo;
        this.sessions = sessions;
        this.queueService = queueService;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Appointment bookAppointment(Long patientId, AppointmentRequest request, String idempotencyKey) {
        if (request.getDoctorId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "doctorId is required");
        }
        // A retry gets the original result, even if the doctor has gone offline since
        if (idempotencyKey != null) {
            var earlier = keys.claim(patientId, idempotencyKey, request.getDoctorId());
            if (earlier.isPresent()) {
                return repo.findById(earlier.get()).orElseThrow(AppointmentServiceImpl::notFound);
            }
        }
        Doctor doctor = doctors.findById(request.getDoctorId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Doctor not found"));
        if (!Boolean.TRUE.equals(doctor.getIsLive())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Doctor is not live. Cannot book appointment.");
        }

        // Date and time come from the server: appointments are for today only
        LocalDate today = LocalDate.now(clock);
        if (repo.existsByPatientIdAndAppointmentDateAndStatusNot(patientId, today, "CANCELLED")) {
            throw new DuplicateAppointmentException("You already have an appointment on " + today);
        }

        Appointment appointment = new Appointment();
        appointment.setPatientId(patientId);
        appointment.setDoctorId(request.getDoctorId());
        appointment.setAppointmentDate(today);
        appointment.setAppointmentTime(LocalTime.now(clock).truncatedTo(ChronoUnit.SECONDS));
        appointment.setStatus("PENDING");
        // The token is assigned only when the doctor accepts
        Appointment saved = repo.save(appointment);
        if (idempotencyKey != null) {
            keys.complete(patientId, idempotencyKey, saved.getAppointmentId());
        }
        return saved;
    }

    @Override
    @Transactional
    public void cancelAppointment(AuthUser user, Long appointmentId) {
        // Lock before reading, so accept and "call next" cannot change the row underneath us
        sessions.lockForAppointment(appointmentId);
        Appointment appointment = repo.findById(appointmentId)
                .filter(a -> user.id().equals(
                        user.role() == Role.PATIENT ? a.getPatientId() : a.getDoctorId()))
                .orElseThrow(AppointmentServiceImpl::notFound);
        // Cancelling twice is a harmless retry
        if ("CANCELLED".equals(appointment.getStatus())) {
            return;
        }
        queueService.remove(appointmentId);
        appointment.moveTo("CANCELLED");
        repo.save(appointment);
    }

    @Override
    public List<Appointment> getAllAppointments(Long doctorId) {
        return repo.findByDoctorId(doctorId);
    }

    @Override
    public List<Appointment> getPendingAppointments(Long doctorId) {
        return repo.findByDoctorIdAndStatus(doctorId, "PENDING");
    }

    @Override
    public List<Appointment> getMyAppointments(Long patientId) {
        return repo.findByPatientId(patientId);
    }

    @Override
    @Transactional
    public Appointment updateStatus(Long doctorId, Long appointmentId, String status) {
        if (!"ACCEPTED".equals(status) && !"CANCELLED".equals(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status must be ACCEPTED or CANCELLED");
        }
        // Lock first, so a double click cannot accept the same request twice
        sessions.lockForAppointment(appointmentId);
        Appointment appt = repo.findById(appointmentId)
                .filter(a -> doctorId.equals(a.getDoctorId()))
                .orElseThrow(AppointmentServiceImpl::notFound);
        if (!"PENDING".equals(appt.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Appointment is no longer pending");
        }
        if ("ACCEPTED".equals(status)) {
            if (!LocalDate.now(clock).equals(appt.getAppointmentDate())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Only today's requests can be accepted");
            }
            appt.setTokenNumber(queueService.enqueue(appt));
        }
        appt.moveTo(status);
        return repo.save(appt);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Appointment not found");
    }
}
