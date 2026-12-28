package com.clinic.backend.controller;

import com.clinic.backend.dto.Patient.AppointmentRequest;
import com.clinic.backend.entity.Appointment;
import com.clinic.backend.entity.Doctor;
import com.clinic.backend.exception.DuplicateAppointmentException;
import com.clinic.backend.repository.DoctorRepository;
import com.clinic.backend.service.AppointmentService;
import com.clinic.backend.util.SecurityUtils;
import com.clinic.backend.security.AuthUser;
import java.util.LinkedHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {

    private final AppointmentService appointmentService;
    private final DoctorRepository doctorRepository;

    public AppointmentController(AppointmentService appointmentService,
                                  DoctorRepository doctorRepository) {
        this.appointmentService = appointmentService;
        this.doctorRepository = doctorRepository;
    }

    // Patient books for themself; the id comes from the token
    @PostMapping("/book")
    public ResponseEntity<?> bookAppointment(@RequestBody AppointmentRequest request) {
        Doctor doctor = doctorRepository.findById(request.getDoctorId())
                .orElse(null);
        if (doctor == null) {
            return ResponseEntity.status(404).body(Map.of("success", false, "message", "Doctor not found"));
        }
        if (!Boolean.TRUE.equals(doctor.getIsLive())) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("success", false, "message", "Doctor is not live. Cannot book appointment."));
        }

        Appointment appointment =
                appointmentService.bookAppointment(SecurityUtils.currentUserId(), request);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("message", "Request sent. You get a token when the doctor accepts.");
        body.put("appointmentId", appointment.getAppointmentId());
        return ResponseEntity.ok(body);
    }

    @GetMapping("/my")
    public List<Appointment> getMyAppointments() {
        return appointmentService.getMyAppointments(SecurityUtils.currentUserId());
    }

    @GetMapping("/doctor/{doctorId}")
    public List<Appointment> getAllAppointments(@PathVariable Long doctorId) {
        requireSelf(doctorId);
        return appointmentService.getAllAppointments(doctorId);
    }

    @GetMapping("/doctor/{doctorId}/pending")
    public List<Appointment> getPendingAppointments(@PathVariable Long doctorId) {
        requireSelf(doctorId);
        return appointmentService.getPendingAppointments(doctorId);
    }

    @PutMapping("/{appointmentId}/status")
    public Appointment updateStatus(@PathVariable Long appointmentId, @RequestParam String status) {
        return appointmentService.updateStatus(SecurityUtils.currentUserId(), appointmentId, status);
    }

    @PutMapping("/{appointmentId}/cancel")
    public ResponseEntity<?> cancelAppointment(@PathVariable Long appointmentId) {
        AuthUser user = SecurityUtils.currentUser();
        appointmentService.cancelAppointment(user, appointmentId);
        return ResponseEntity.ok(Map.of("success", true, "message", "Appointment cancelled successfully"));
    }

    private static void requireSelf(Long doctorId) {
        if (!doctorId.equals(SecurityUtils.currentUserId())) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN, "Not your appointments");
        }
    }
}
