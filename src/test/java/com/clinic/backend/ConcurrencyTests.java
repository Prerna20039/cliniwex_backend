package com.clinic.backend;

import com.clinic.backend.entity.Patient;
import com.clinic.backend.repository.PatientRepository;
import com.clinic.backend.security.JwtService;
import com.clinic.backend.security.Role;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(Containers.class)
@DirtiesContext
class ConcurrencyTests {

    @Autowired MockMvc mvc;
    @Autowired PatientRepository patients;
    @Autowired JwtService jwt;
    @Autowired JdbcTemplate jdbc;
    final ObjectMapper json = new ObjectMapper();

    record Doctor(long id, String token) {}

    @Test
    void twoHundredBookingsAndAcceptsGiveTokensOneToTwoHundred() throws Exception {
        Doctor doctor = liveDoctor();
        List<Callable<MockHttpServletResponse>> bookings = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            String token = patientToken();
            bookings.add(() -> book(doctor, token, null));
        }
        List<Long> ids = new ArrayList<>();
        for (var response : together(bookings)) {
            assertEquals(200, response.getStatus(), response.getContentAsString());
            ids.add(read(response, "appointmentId"));
        }

        List<Callable<MockHttpServletResponse>> accepts = ids.stream()
                .<Callable<MockHttpServletResponse>>map(id -> () -> send(
                        put("/api/doctors/appointments/" + id + "/status")
                                .contentType("application/json").content("{\"status\":\"ACCEPTED\"}"),
                        doctor.token()))
                .toList();
        List<Long> tokens = new ArrayList<>();
        for (var response : together(accepts)) {
            assertEquals(200, response.getStatus(), response.getContentAsString());
            tokens.add(read(response, "tokenNumber"));
        }
        assertEquals(IntStream.rangeClosed(1, 200).mapToObj(Long::valueOf).toList(),
                tokens.stream().sorted().toList());
    }

    @Test
    void retriesWithOneKeyCreateOneAppointment() throws Exception {
        Doctor doctor = liveDoctor();
        String token = patientToken();
        String key = UUID.randomUUID().toString();
        List<Callable<MockHttpServletResponse>> retries = IntStream.range(0, 50)
                .<Callable<MockHttpServletResponse>>mapToObj(i -> () -> book(doctor, token, key))
                .toList();

        var ids = new java.util.HashSet<Long>();
        for (var response : together(retries)) {
            assertEquals(200, response.getStatus(), response.getContentAsString());
            ids.add(read(response, "appointmentId"));
        }
        assertEquals(1, ids.size());
        assertEquals(1, appointmentsFor(doctor));
    }

    @Test
    void withoutAKeyOnlyOneSimultaneousBookingWins() throws Exception {
        Doctor doctor = liveDoctor();
        String token = patientToken();
        List<Callable<MockHttpServletResponse>> clicks = IntStream.range(0, 50)
                .<Callable<MockHttpServletResponse>>mapToObj(i -> () -> book(doctor, token, null))
                .toList();

        var statuses = together(clicks).stream().map(MockHttpServletResponse::getStatus).toList();
        assertEquals(1, statuses.stream().filter(s -> s == 200).count());
        assertEquals(49, statuses.stream().filter(s -> s == 409).count());
        assertEquals(1, appointmentsFor(doctor));
    }

    // ---- helpers ----

    /** Releases all calls at once. */
    private <T> List<T> together(List<Callable<T>> calls) throws Exception {
        var pool = Executors.newFixedThreadPool(50);
        var start = new CountDownLatch(1);
        try {
            var futures = calls.stream()
                    .map(call -> pool.submit(() -> {
                        start.await();
                        return call.call();
                    }))
                    .toList();
            start.countDown();
            List<T> results = new ArrayList<>();
            for (var future : futures) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdown();
        }
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request, String token) throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    private long read(MockHttpServletResponse response, String field) throws Exception {
        return json.readTree(response.getContentAsString()).get(field).asLong();
    }

    private Doctor liveDoctor() throws Exception {
        String login = "{\"name\":\"Dr C\",\"email\":\"" + UUID.randomUUID()
                + "@test.local\",\"password\":\"secret123\"}";
        send(post("/api/doctors/register").contentType("application/json").content(login), null);
        var response = send(post("/api/doctors/login").contentType("application/json").content(login), null);
        Doctor doctor = new Doctor(read(response, "doctorId"),
                json.readTree(response.getContentAsString()).get("token").asText());
        assertEquals(200, send(patch("/api/doctors/live"), doctor.token()).getStatus());
        return doctor;
    }

    /** Saved directly: hashing 200 passwords would only slow the test down. */
    private String patientToken() {
        Patient patient = new Patient();
        patient.setName("P");
        patient.setAge(30);
        patient.setEmail(UUID.randomUUID() + "@test.local");
        patient.setPassword("unused");
        patient = patients.save(patient);
        return jwt.generate(patient.getId(), Role.PATIENT, patient.getEmail());
    }

    private MockHttpServletResponse book(Doctor doctor, String token, String key) throws Exception {
        var request = post("/api/appointments/book").contentType("application/json")
                .content("{\"doctorId\":" + doctor.id() + "}");
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return send(request, token);
    }

    private int appointmentsFor(Doctor doctor) {
        return jdbc.queryForObject("SELECT count(*) FROM appointments WHERE doctor_id = ?", Integer.class, doctor.id());
    }
}
