package com.clinic.backend.service;

import com.clinic.backend.repository.AppointmentRepository;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.LinkedHashSet;
import java.util.Set;

@Component
public class QueueNotifier {

    private final QueueService queueService;
    private final AppointmentRepository appointments;
    private final SimpMessagingTemplate messaging;

    public QueueNotifier(QueueService queueService,
                         AppointmentRepository appointments,
                         SimpMessagingTemplate messaging) {
        this.queueService = queueService;
        this.appointments = appointments;
        this.messaging = messaging;
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void onQueueChanged(QueueChanged event) {
        Set<Long> patients = new LinkedHashSet<>();
        queueService.getQueue(event.doctorId()).forEach(entry ->
                appointments.findById(entry.getAppointmentId())
                        .ifPresent(a -> patients.add(a.getPatientId())));
        if (event.alsoNotifyPatientId() != null) {
            patients.add(event.alsoNotifyPatientId());
        }
        patients.forEach(id ->
                messaging.convertAndSend("/topic/stats/" + id, queueService.getPatientStats(id)));
    }
}
