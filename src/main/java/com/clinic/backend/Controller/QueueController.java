package com.clinic.backend.controller;

import com.clinic.backend.dto.Patient.QueueResponse;
import com.clinic.backend.service.QueueService;
import com.clinic.backend.util.SecurityUtils;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/queue")
public class QueueController {

    private final QueueService queueService;

    public QueueController(QueueService queueService) {
        this.queueService = queueService;
    }

    @GetMapping("/status/{appointmentId}")
    public QueueResponse getStatus(@PathVariable Long appointmentId) {
        return queueService.getQueueStatus(SecurityUtils.currentUserId(), appointmentId);
    }
}
