package com.clinic.backend.controller;

import com.clinic.backend.dto.Patient.AppointmentRequest;
import com.clinic.backend.entity.Appointment;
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

    public AppointmentController(AppointmentService appointmentService) {
        this.appointmentService = appointmentService;
    }

    // Patient books for themself; the id comes from the token
    @PostMapping("/book")
    public ResponseEntity<?> bookAppointment(
            @RequestBody AppointmentRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        Appointment appointment = appointmentService.bookAppointment(
                SecurityUtils.currentUserId(), request, idempotencyKey);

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
