package com.clinic.backend.service;

/** Published inside a transaction; patients are notified only after it commits. */
public record QueueChanged(Long doctorId, Long alsoNotifyPatientId) {}
