package com.clinic.backend.exception;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(DuplicateAppointmentException.class)
    public ResponseEntity<?> handleDuplicate(DuplicateAppointmentException e) {
        return error(409, e.getMessage());
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<?> handleStatus(ResponseStatusException e) {
        return error(e.getStatusCode().value(), e.getReason());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<?> handleBadLogin(AuthenticationException e) {
        return error(401, "Invalid email or password");
    }

    // Fallback: catches database unique constraint violation
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<?> handleDataIntegrity(DataIntegrityViolationException e) {
        if (e.getMessage() != null && e.getMessage().contains("uq_appointment_active_per_day")) {
            return error(409, "You already have an appointment on this date");
        }
        if (e.getMessage() != null && e.getMessage().contains("uq_agent_one_pending")) {
            return error(409, "You already have a pending request for this doctor");
        }
        return error(500, "Database error occurred");
    }

    private static ResponseEntity<?> error(int status, String message) {
        return ResponseEntity.status(status)
                .body(Map.of("success", false, "message", String.valueOf(message)));
    }
}
