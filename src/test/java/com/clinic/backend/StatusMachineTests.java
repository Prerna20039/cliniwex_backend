package com.clinic.backend;

import com.clinic.backend.entity.Appointment;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StatusMachineTests {

    @Test
    void finishedAppointmentsCannotChange() {
        Appointment appointment = new Appointment();
        appointment.setStatus("PENDING");
        appointment.moveTo("ACCEPTED");
        appointment.moveTo("COMPLETED");
        assertThrows(ResponseStatusException.class, () -> appointment.moveTo("CANCELLED"));
        assertEquals("COMPLETED", appointment.getStatus());
    }
}
