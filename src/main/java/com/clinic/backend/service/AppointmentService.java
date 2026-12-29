package com.clinic.backend.service;

import com.clinic.backend.dto.Patient.AppointmentRequest;
import com.clinic.backend.entity.Appointment;
import com.clinic.backend.security.AuthUser;

import java.util.List;

public interface AppointmentService {
    Appointment bookAppointment(Long patientId, AppointmentRequest request, String idempotencyKey);
    List<Appointment> getMyAppointments(Long patientId);
    void cancelAppointment(AuthUser user, Long appointmentId);
    List<Appointment> getAllAppointments(Long doctorId);
    List<Appointment> getPendingAppointments(Long doctorId);
    Appointment updateStatus(Long doctorId, Long appointmentId, String status);
}
