package com.clinic.backend.controller;

import com.clinic.backend.dto.*;
import com.clinic.backend.entity.Appointment;
import com.clinic.backend.entity.Queue;
import com.clinic.backend.service.AgentService;
import com.clinic.backend.service.AppointmentService;
import com.clinic.backend.service.DoctorService;
import com.clinic.backend.service.QueueService;
import com.clinic.backend.util.SecurityUtils;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Every endpoint except register, login and public acts on the logged-in doctor only. */
@RestController
@RequestMapping("/api/doctors")
public class DoctorController {

    private final DoctorService doctorService;
    private final AppointmentService appointmentService;
    private final QueueService queueService;
    private final AgentService agentService;

    public DoctorController(DoctorService doctorService,
                            AppointmentService appointmentService,
                            QueueService queueService,
                            AgentService agentService) {
        this.doctorService = doctorService;
        this.appointmentService = appointmentService;
        this.queueService = queueService;
        this.agentService = agentService;
    }

    @PostMapping("/register")
    public String registerDoctor(@RequestBody RegisterRequest request) {
        return doctorService.registerDoctor(request.getName(), request.getEmail(),
                request.getPassword(), request.getSpecialty(), request.getPhone());
    }

    @PostMapping("/login")
    public DoctorService.DoctorLogin loginDoctor(@RequestBody LoginRequest request) {
        return doctorService.loginDoctor(request.getEmail(), request.getPassword());
    }

    @GetMapping("/public")
    public List<DoctorService.PublicDoctor> listDoctors() {
        return doctorService.listPublic();
    }

    @GetMapping("/appointments")
    public List<Appointment> getAppointments() {
        return appointmentService.getAllAppointments(me());
    }

    @PutMapping("/appointments/{id}/status")
    public Appointment updateStatus(@PathVariable Long id, @RequestBody StatusUpdateRequest request) {
        return appointmentService.updateStatus(me(), id, request.getStatus());
    }

    @GetMapping("/dashboard")
    public DashboardResponse dashboard() {
        return doctorService.getDashboardStats(me());
    }

    @GetMapping("/queue")
    public List<Queue> queue() {
        return queueService.getQueue(me());
    }

    @PutMapping("/queue/call-next")
    public Queue callNextPatient() {
        return queueService.callNextPatient(me());
    }

    @PutMapping("/queue/complete/{queueId}")
    public Queue completeConsultation(@PathVariable Long queueId) {
        return queueService.completeConsultation(me(), queueId);
    }

    @GetMapping("/queue/stats")
    public Map<String, Long> queueStats() {
        return doctorService.getQueueStats(me());
    }

    @PatchMapping("/live")
    public ResponseEntity<?> toggleLive() {
        Long doctorId = me();
        boolean live = doctorService.toggleLive(doctorId);
        if (live) {
            agentService.processDoctorLive(doctorId);
        }
        return ResponseEntity.ok(Map.of("isLive", live));
    }

    @GetMapping("/profile")
    public DoctorProfileResponse getProfile() {
        return doctorService.getDoctorProfileByEmail(SecurityUtils.currentUser().email());
    }

    @PutMapping("/profile")
    public DoctorProfileResponse updateProfile(@RequestBody DoctorUpdateRequest request) {
        return doctorService.updateDoctorProfileByEmail(SecurityUtils.currentUser().email(), request);
    }

    @GetMapping("/analytics")
    public AnalyticsResponse analytics() {
        return doctorService.getAnalytics(me());
    }

    private static Long me() {
        return SecurityUtils.currentUserId();
    }
}
