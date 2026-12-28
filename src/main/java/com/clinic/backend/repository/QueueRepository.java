package com.clinic.backend.repository;

import com.clinic.backend.entity.Queue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface QueueRepository extends JpaRepository<Queue, Long> {

    Optional<Queue> findByAppointmentId(Long appointmentId);

    List<Queue> findByDoctorIdAndQueueDateAndStatusInOrderByTokenNumberAsc(
            Long doctorId, LocalDate date, List<String> statuses);

    Optional<Queue> findFirstByDoctorIdAndQueueDateAndStatusOrderByTokenNumberAsc(
            Long doctorId, LocalDate date, String status);

    Optional<Queue> findFirstByDoctorIdAndQueueDateOrderByTokenNumberDesc(Long doctorId, LocalDate date);

    long countByDoctorId(Long doctorId);

    long countByDoctorIdAndStatus(Long doctorId, String status);

    long countByDoctorIdAndQueueDateAndStatus(Long doctorId, LocalDate date, String status);

    long countByDoctorIdAndQueueDateAndStatusAndTokenNumberLessThan(
            Long doctorId, LocalDate date, String status, Integer tokenNumber);

    @Modifying
    @Transactional
    @Query(value = """
        DELETE FROM queue
        WHERE created_at < NOW() - INTERVAL '90 days'
    """, nativeQuery = true)
    int deleteQueueOlderThan90Days();
}
