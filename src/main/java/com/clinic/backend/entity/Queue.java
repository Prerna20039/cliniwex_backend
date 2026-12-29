package com.clinic.backend.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "queue")
public class Queue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long queueId;

    private Long appointmentId;

    private Long doctorId;

    private Integer tokenNumber;

    // Token numbers restart for each doctor every day
    private java.time.LocalDate queueDate;

    // WAITING, IN_PROGRESS, DONE, CANCELLED (see StatusMachine)
    private String status;

    private final LocalDateTime createdAt;

    public Queue() {
        this.createdAt = LocalDateTime.now();
        this.status = "WAITING";
    }

    public Long getQueueId() {
        return queueId;
    }

    public void setQueueId(Long queueId) {
        this.queueId = queueId;
    }

    public Long getAppointmentId() {
        return appointmentId;
    }

    public void setAppointmentId(Long appointmentId) {
        this.appointmentId = appointmentId;
    }

    public Long getDoctorId() {
        return doctorId;
    }

    public void setDoctorId(Long doctorId) {
        this.doctorId = doctorId;
    }

    public Integer getTokenNumber() {
        return tokenNumber;
    }

    public void setTokenNumber(Integer tokenNumber) {
        this.tokenNumber = tokenNumber;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public void moveTo(String next) {
        this.status = StatusMachine.queue(status, next);
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public java.time.LocalDate getQueueDate() {
        return queueDate;
    }

    public void setQueueDate(java.time.LocalDate queueDate) {
        this.queueDate = queueDate;
    }
}
