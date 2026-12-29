package com.clinic.backend.service;

import com.clinic.backend.dto.Patient.AppointmentRequest;
import com.clinic.backend.entity.AgentRequest;
import com.clinic.backend.repository.AgentRequestRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;

/** Books waiting requests when a doctor goes live. Rule based: there is no AI here yet. */
@Service
public class AgentService {

    private final AgentRequestRepository agentRepo;
    private final AppointmentService appointmentService;
    private final Clock clock;

    public AgentService(AgentRequestRepository agentRepo,
                        AppointmentService appointmentService,
                        Clock clock) {
        this.agentRepo = agentRepo;
        this.appointmentService = appointmentService;
        this.clock = clock;
    }

    public void processDoctorLive(Long doctorId) {
        LocalDate today = LocalDate.now(clock);
        for (AgentRequest req : agentRepo.findByDoctorIdAndStatus(doctorId, "PENDING")) {
            // A request from an earlier day must not book someone today
            if (req.getCreatedAt() == null || !req.getCreatedAt().toLocalDate().equals(today)) {
                req.setStatus("EXPIRED");
            } else {
                try {
                    AppointmentRequest booking = new AppointmentRequest();
                    booking.setDoctorId(doctorId);
                    appointmentService.bookAppointment(req.getPatientId(), booking, null);
                    req.setStatus("BOOKED");
                } catch (RuntimeException e) {
                    req.setStatus("FAILED");
                }
            }
            agentRepo.save(req);
        }
    }
}
