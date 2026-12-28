package com.clinic.backend.controller;

import com.clinic.backend.entity.AgentRequest;
import com.clinic.backend.repository.AgentRequestRepository;
import com.clinic.backend.repository.DoctorRepository;
import com.clinic.backend.util.SecurityUtils;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/agent")
public class AgentController {

    private final AgentRequestRepository agentRepo;
    private final DoctorRepository doctors;
    private final Clock clock;

    public AgentController(AgentRequestRepository agentRepo, DoctorRepository doctors, Clock clock) {
        this.agentRepo = agentRepo;
        this.doctors = doctors;
        this.clock = clock;
    }

    public record JoinRequest(Long doctorId) {}

    @PostMapping("/join-when-live")
    public String createRequest(@RequestBody JoinRequest body) {
        var doctor = doctors.findById(body.doctorId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Doctor not found"));
        if (Boolean.TRUE.equals(doctor.getIsLive())) {
            return "The doctor is live now. Use Join Queue to book.";
        }
        AgentRequest request = new AgentRequest();
        request.setPatientId(SecurityUtils.currentUserId());
        request.setDoctorId(doctor.getId());
        request.setStatus("PENDING");
        request.setCreatedAt(LocalDateTime.now(clock));
        agentRepo.save(request);
        return "Request saved. You will be booked if the doctor goes live today.";
    }
}
