package com.clinic.backend.service;

/** Carries "this queue changed" to every backend instance. */
public interface QueueSignalBus {
    void publish(QueueChanged change);
}
