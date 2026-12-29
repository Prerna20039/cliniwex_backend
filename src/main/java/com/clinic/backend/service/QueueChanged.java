package com.clinic.backend.service;

/** Says only which queue changed; receivers read the current state from the database. */
public record QueueChanged(Long doctorId, Long alsoNotifyPatientId) {}
