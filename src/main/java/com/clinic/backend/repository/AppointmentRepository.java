package com.clinic.backend.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.clinic.backend.entity.Appointment;

@Repository
public interface AppointmentRepository
        extends JpaRepository<Appointment, Long> {

   // Check if patient already has appointment on this date
    boolean existsByPatientIdAndAppointmentDateAndStatusNot(Long patientId, LocalDate appointmentDate, String status);

    // Get all appointments of a doctor
    List<Appointment> findByDoctorId(Long doctorId);

    // Get appointments of a doctor by status
    List<Appointment> findByDoctorIdAndStatus(
            Long doctorId,
            String status);

    // Dashboard counts
    long countByStatus(String status);

    long countByDoctorId(Long doctorId);

    long countByDoctorIdAndStatus(Long doctorId, String status);

    Optional<Appointment> findByPatientIdAndAppointmentDateAndStatusNot(Long patientId, LocalDate appointmentDate, String status);

    long countByDoctorIdAndAppointmentDate(
            Long doctorId,
            LocalDate appointmentDate);

    List<Appointment> findByPatientId(Long patientId);

    // Find patient's latest accepted appointment
    // AppointmentRepository.java
        Optional<Appointment> findFirstByPatientIdAndStatusOrderByAppointmentDateDesc(Long patientId, String status);    

   
}

