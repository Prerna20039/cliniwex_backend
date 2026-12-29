package com.clinic.backend.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Single instance: no Redis needed. */
@Component
@ConditionalOnProperty(name = "app.events.transport", havingValue = "local", matchIfMissing = true)
public class LocalSignalBus implements QueueSignalBus {

    private final QueueNotifier notifier;

    public LocalSignalBus(QueueNotifier notifier) {
        this.notifier = notifier;
    }

    @Override
    public void publish(QueueChanged change) {
        notifier.push(change);
    }
}
