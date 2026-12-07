package com.college.events.service;

import com.college.events.entity.Event;
import com.college.events.entity.Registration;
import com.college.events.entity.User;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CertificateServiceTest {

    private final CertificateService service = new CertificateService();

    @Test
    void generate_producesAPdfDocument() {
        byte[] pdf = service.generate(sample());

        assertTrue(pdf.length > 500);
        assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.ISO_8859_1));
        assertTrue(new String(pdf, StandardCharsets.ISO_8859_1).contains("%%EOF"));
    }

    @Test
    void certificateNumber_combinesEventAndRegistrationIds() {
        assertEquals("CEMS-0005-000100", service.certificateNumber(sample()));
    }

    private static Registration sample() {
        User organizer = new User();
        organizer.setId(1L);
        organizer.setFullName("Dr. Meera Nair");
        User student = new User();
        student.setId(7L);
        student.setFullName("Aarav Sharma");
        Event event = new Event();
        event.setId(5L);
        event.setTitle("Python Bootcamp");
        event.setVenue("Computer Lab 2");
        event.setEventDateTime(LocalDateTime.of(2026, 11, 28, 10, 0));
        event.setOrganizer(organizer);
        Registration r = new Registration();
        r.setId(100L);
        r.setEvent(event);
        r.setStudent(student);
        return r;
    }
}
