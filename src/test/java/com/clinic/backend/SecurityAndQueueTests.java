package com.clinic.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@org.springframework.context.annotation.Import(Containers.class)
@SpringBootTest
@org.springframework.test.annotation.DirtiesContext
@AutoConfigureMockMvc
class SecurityAndQueueTests {

    @Autowired MockMvc mvc;
    final ObjectMapper json = new ObjectMapper();

    record Account(long id, String token) {}

    @Test
    void doctorEndpointsNeedADoctorToken() throws Exception {
        assertEquals(401, status(get("/api/doctors/queue"), null));
        assertEquals(403, status(get("/api/doctors/queue"), patient().token()));
        assertEquals(200, status(get("/api/doctors/queue"), doctor().token()));
    }

    @Test
    void wrongDoctorPasswordIsRejected() throws Exception {
        String email = email();
        register(email);
        assertEquals(401, status(body(post("/api/doctors/login"),
                "{\"email\":\"" + email + "\",\"password\":\"wrong-password\"}"), null));
    }

    @Test
    void patientCannotReadAnotherPatientsQueueStatus() throws Exception {
        Account doctor = doctor();
        goLive(doctor);
        Account owner = patient();
        long appointment = book(owner, doctor);
        accept(doctor, appointment);

        assertEquals(200, status(get("/api/queue/status/" + appointment), owner.token()));
        assertEquals(404, status(get("/api/queue/status/" + appointment), patient().token()));
    }

    @Test
    void simultaneousAcceptsGiveUniqueTokensStartingAtOne() throws Exception {
        Account doctor = doctor();
        goLive(doctor);
        List<Long> appointments = new java.util.ArrayList<>();
        for (int i = 0; i < 20; i++) {
            appointments.add(book(patient(), doctor));
        }

        var pool = Executors.newFixedThreadPool(8);
        try {
            var tasks = appointments.stream()
                    .map(id -> pool.submit(() -> accept(doctor, id)))
                    .toList();
            var tokens = new java.util.ArrayList<Integer>();
            for (var task : tasks) {
                tokens.add(task.get());
            }
            assertEquals(IntStream.rangeClosed(1, 20).boxed().toList(), tokens.stream().sorted().toList());
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void patientCanRebookAfterCancelling() throws Exception {
        Account doctor = doctor();
        goLive(doctor);
        Account patient = patient();
        long first = book(patient, doctor);
        assertEquals(1, accept(doctor, first));
        assertEquals(200, status(cancel(first), patient.token()));
        // The cancelled token is not reused
        assertEquals(2, accept(doctor, book(patient, doctor)));
    }

    @Test
    void cancelRacingAcceptNeverLeavesAGhostInTheQueue() throws Exception {
        Account doctor = doctor();
        goLive(doctor);
        var pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 20; i++) {
                Account patient = patient();
                long id = book(patient, doctor);
                var accept = pool.submit(() -> status(body(put("/api/doctors/appointments/" + id + "/status"),
                        "{\"status\":\"ACCEPTED\"}"), doctor.token()));
                var cancel = pool.submit(() -> status(cancel(id), patient.token()));
                accept.get();
                assertEquals(200, cancel.get());
                assertEquals("CANCELLED", appointmentStatus(patient));
                assertEquals(0, ok(get("/api/doctors/queue"), doctor.token()).size());
            }
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void cancelRacingCallNextLetsExactlyOneWin() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 20; i++) {
                Account doctor = doctor();
                goLive(doctor);
                Account patient = patient();
                long id = book(patient, doctor);
                accept(doctor, id);
                var call = pool.submit(() -> status(put("/api/doctors/queue/call-next"), doctor.token()));
                var cancel = pool.submit(() -> status(cancel(id), patient.token()));
                int called = call.get();
                int cancelled = cancel.get();
                if (called == 200) {
                    assertEquals(409, cancelled);
                    assertEquals("ACCEPTED", appointmentStatus(patient));
                } else {
                    assertEquals(409, called);
                    assertEquals(200, cancelled);
                    assertEquals("CANCELLED", appointmentStatus(patient));
                }
            }
        } finally {
            pool.shutdown();
        }
    }

    // ---- helpers ----

    private static MockHttpServletRequestBuilder cancel(long appointment) {
        return put("/api/appointments/" + appointment + "/cancel");
    }

    private String appointmentStatus(Account patient) throws Exception {
        return ok(get("/api/appointments/my"), patient.token()).get(0).get("status").asText();
    }

    private static String email() {
        return UUID.randomUUID() + "@test.local";
    }

    private static MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, String content) {
        return request.contentType(MediaType.APPLICATION_JSON).content(content);
    }

    private org.springframework.mock.web.MockHttpServletResponse send(
            MockHttpServletRequestBuilder request, String token) throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    private int status(MockHttpServletRequestBuilder request, String token) throws Exception {
        return send(request, token).getStatus();
    }

    private JsonNode ok(MockHttpServletRequestBuilder request, String token) throws Exception {
        var response = send(request, token);
        assertEquals(200, response.getStatus(), response.getContentAsString());
        return json.readTree(response.getContentAsString());
    }

    private void register(String email) throws Exception {
        assertEquals(200, status(body(post("/api/doctors/register"),
                "{\"name\":\"Dr T\",\"email\":\"" + email + "\",\"password\":\"secret123\"}"), null));
    }

    private Account doctor() throws Exception {
        String email = email();
        register(email);
        JsonNode login = ok(body(post("/api/doctors/login"),
                "{\"email\":\"" + email + "\",\"password\":\"secret123\"}"), null);
        return new Account(login.get("doctorId").asLong(), login.get("token").asText());
    }

    private Account patient() throws Exception {
        String email = email();
        assertEquals(200, status(body(post("/api/patient/register"),
                "{\"name\":\"P\",\"age\":30,\"email\":\"" + email + "\",\"password\":\"secret123\"}"), null));
        JsonNode login = ok(body(post("/api/patient/login"),
                "{\"email\":\"" + email + "\",\"password\":\"secret123\"}"), null);
        return new Account(login.get("patientId").asLong(), login.get("token").asText());
    }

    private void goLive(Account doctor) throws Exception {
        ok(patch("/api/doctors/live"), doctor.token());
    }

    private long book(Account patient, Account doctor) throws Exception {
        return ok(body(post("/api/appointments/book"), "{\"doctorId\":" + doctor.id() + "}"),
                patient.token()).get("appointmentId").asLong();
    }

    private int accept(Account doctor, long appointment) throws Exception {
        return ok(body(put("/api/doctors/appointments/" + appointment + "/status"),
                "{\"status\":\"ACCEPTED\"}"), doctor.token()).get("tokenNumber").asInt();
    }
}
