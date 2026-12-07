package com.college.events.integration;

import com.college.events.entity.Event;
import com.college.events.entity.EventCategory;
import com.college.events.entity.EventStatus;
import com.college.events.entity.Registration;
import com.college.events.entity.RegistrationStatus;
import com.college.events.entity.Role;
import com.college.events.entity.User;
import com.college.events.repository.EventRepository;
import com.college.events.repository.RegistrationRepository;
import com.college.events.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end flow through the real security filter chain, controllers, services and an in-memory
 * H2 database (MySQL mode): create -> submit -> approve event -> register -> capacity -> approve registration
 * -> attendance -> certificate.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RegistrationFlowIntegrationTest {

    private static final String PASSWORD = "Passw0rd!";

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired EventRepository events;
    @Autowired RegistrationRepository registrations;
    @Autowired PasswordEncoder encoder;

    private User organizer;
    private User student1;

    @BeforeEach
    void setUp() {
        registrations.deleteAll();
        events.deleteAll();
        users.deleteAll();
        createUser("admin@test.edu", "Test Admin", Role.ADMIN);
        organizer = createUser("organizer@test.edu", "Test Organizer", Role.ORGANIZER);
        student1 = createUser("student1@test.edu", "Student One", Role.STUDENT);
        createUser("student2@test.edu", "Student Two", Role.STUDENT);
    }

    @Test
    void fullRegistrationWorkflow_respectsApprovalsCapacityAndRoles() throws Exception {
        MockHttpSession organizerSession = login("organizer@test.edu");
        MockHttpSession adminSession = login("admin@test.edu");
        MockHttpSession student1Session = login("student1@test.edu");
        MockHttpSession student2Session = login("student2@test.edu");

        // organizer creates a draft with capacity 1
        String eventJson = """
                {"title":"Robotics Workshop","description":"Build a line follower.",
                 "eventDateTime":"%s","venue":"Lab 3","capacity":1,"category":"WORKSHOP"}
                """.formatted(LocalDateTime.now().plusDays(10).withNano(0));
        MvcResult created = mvc.perform(post("/api/events").session(organizerSession)
                        .contentType(MediaType.APPLICATION_JSON).content(eventJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();
        long eventId = idOf(created);

        // drafts cannot be registered for
        mvc.perform(post("/api/events/{id}/registrations", eventId).session(student1Session))
                .andExpect(status().isConflict());

        // organizer submits; a student cannot approve; the admin can
        mvc.perform(post("/api/events/{id}/submit", eventId).session(organizerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"));
        mvc.perform(post("/api/admin/events/{id}/approve", eventId).session(student1Session))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/events/{id}/approve", eventId).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.availableSeats").value(1));

        // the published event shows up in the public search
        mvc.perform(get("/api/events").param("keyword", "robotics").session(student1Session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        // student 1 registers: PENDING, and the seat is reserved
        MvcResult registered = mvc.perform(post("/api/events/{id}/registrations", eventId).session(student1Session))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        long registrationId = idOf(registered);

        // duplicate registration and a second student on a full event are both rejected
        mvc.perform(post("/api/events/{id}/registrations", eventId).session(student1Session))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/events/{id}/registrations", eventId).session(student2Session))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("full")));

        // admin approves the registration with an audit timestamp
        mvc.perform(post("/api/admin/registrations/{id}/approve", registrationId).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.reviewedByName").value("Test Admin"))
                .andExpect(jsonPath("$.reviewedAt").exists());

        // before the event: no attendance, no certificate
        mvc.perform(patch("/api/registrations/{id}/attendance", registrationId).session(organizerSession)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"attended\":true}"))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/registrations/{id}/certificate", registrationId).session(student1Session))
                .andExpect(status().isConflict());
    }

    @Test
    void attendanceAndCertificate_afterTheEvent() throws Exception {
        Event past = new Event();
        past.setTitle("Python Bootcamp");
        past.setDescription("Completed workshop");
        past.setEventDateTime(LocalDateTime.now().minusDays(3));
        past.setVenue("Computer Lab 2");
        past.setCapacity(30);
        past.setCategory(EventCategory.WORKSHOP);
        past.setStatus(EventStatus.PUBLISHED);
        past.setOrganizer(organizer);
        past = events.save(past);

        Registration registration = new Registration();
        registration.setEvent(past);
        registration.setStudent(student1);
        registration.setStatus(RegistrationStatus.APPROVED);
        registration = registrations.save(registration);
        long registrationId = registration.getId();

        MockHttpSession organizerSession = login("organizer@test.edu");
        MockHttpSession student1Session = login("student1@test.edu");
        MockHttpSession student2Session = login("student2@test.edu");

        // not attended yet -> no certificate
        mvc.perform(get("/api/registrations/{id}/certificate", registrationId).session(student1Session))
                .andExpect(status().isConflict());

        // the organizer marks attendance
        mvc.perform(patch("/api/registrations/{id}/attendance", registrationId).session(organizerSession)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"attended\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attended").value(true))
                .andExpect(jsonPath("$.certificateAvailable").value(true));

        // the student downloads a real PDF; another student cannot
        MvcResult pdf = mvc.perform(get("/api/registrations/{id}/certificate", registrationId).session(student1Session))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn();
        byte[] bytes = pdf.getResponse().getContentAsByteArray();
        assertEquals("%PDF", new String(bytes, 0, 4, StandardCharsets.ISO_8859_1));
        assertTrue(bytes.length > 500);
        mvc.perform(get("/api/registrations/{id}/certificate", registrationId).session(student2Session))
                .andExpect(status().isForbidden());
    }

    @Test
    void validationErrorsAndAuthenticationUseTheStandardErrorShape() throws Exception {
        mvc.perform(get("/api/events"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        MockHttpSession organizerSession = login("organizer@test.edu");
        mvc.perform(post("/api/events").session(organizerSession).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"","description":"x","eventDateTime":"2020-01-01T10:00",
                                 "venue":"Hall","capacity":0,"category":"SPORTS"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.title").exists())
                .andExpect(jsonPath("$.fieldErrors.eventDateTime").exists())
                .andExpect(jsonPath("$.fieldErrors.capacity").exists());

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"student1@test.edu\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    // ------------------------------------------------------------------ helpers

    private User createUser(String email, String name, Role role) {
        User u = new User();
        u.setEmail(email);
        u.setFullName(name);
        u.setRole(role);
        u.setPassword(encoder.encode(PASSWORD));
        return users.save(u);
    }

    private MockHttpSession login(String email) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private static long idOf(MvcResult result) throws Exception {
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }
}
