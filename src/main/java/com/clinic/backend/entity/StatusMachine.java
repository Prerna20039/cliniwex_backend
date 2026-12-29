package com.clinic.backend.entity;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Set;

/** Every allowed status change, in one place. Anything not listed is rejected. */
public final class StatusMachine {

    private static final Map<String, Set<String>> APPOINTMENT = Map.of(
            "PENDING", Set.of("ACCEPTED", "CANCELLED"),
            "ACCEPTED", Set.of("COMPLETED", "CANCELLED"),
            "COMPLETED", Set.of(),
            "CANCELLED", Set.of());

    private static final Map<String, Set<String>> QUEUE = Map.of(
            "WAITING", Set.of("IN_PROGRESS", "CANCELLED"),
            "IN_PROGRESS", Set.of("DONE"),
            "DONE", Set.of(),
            "CANCELLED", Set.of());

    private StatusMachine() {}

    static String appointment(String from, String to) {
        return check(APPOINTMENT, from, to);
    }

    static String queue(String from, String to) {
        return check(QUEUE, from, to);
    }

    private static String check(Map<String, Set<String>> rules, String from, String to) {
        if (from == null || !rules.getOrDefault(from, Set.of()).contains(to)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot change status from " + from + " to " + to);
        }
        return to;
    }
}
