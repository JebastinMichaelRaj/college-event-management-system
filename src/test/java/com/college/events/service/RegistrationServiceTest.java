package com.college.events.service;

import com.college.events.dto.CertificateFile;
import com.college.events.dto.RegistrationResponse;
import com.college.events.entity.Event;
import com.college.events.entity.EventCategory;
import com.college.events.entity.EventStatus;
import com.college.events.entity.Registration;
import com.college.events.entity.RegistrationStatus;
import com.college.events.entity.Role;
import com.college.events.entity.User;
import com.college.events.exception.ConflictException;
import com.college.events.repository.EventRepository;
import com.college.events.repository.RegistrationRepository;
import com.college.events.repository.UserRepository;
import com.college.events.security.AppUserDetails;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest {

    @Mock RegistrationRepository registrationRepository;
    @Mock EventRepository eventRepository;
    @Mock UserRepository userRepository;

    private RegistrationService service;
    private User organizerUser;
    private User studentUser;
    private User adminUser;
    private AppUserDetails student;
    private AppUserDetails organizer;
    private AppUserDetails otherOrganizer;
    private AppUserDetails admin;

    @BeforeEach
    void setUp() {
        service = new RegistrationService(registrationRepository, eventRepository, userRepository,
                new CertificateService());
        organizerUser = user(1L, "Dr. Meera Nair", Role.ORGANIZER);
        studentUser = user(7L, "Aarav Sharma", Role.STUDENT);
        adminUser = user(9L, "Admin User", Role.ADMIN);
        student = AppUserDetails.from(studentUser);
        organizer = AppUserDetails.from(organizerUser);
        otherOrganizer = AppUserDetails.from(user(2L, "Other Organizer", Role.ORGANIZER));
        admin = AppUserDetails.from(adminUser);
    }

    // ------------------------------------------------------------------ register

    @Test
    void register_createsAPendingRegistration() {
        Event event = event(5L, EventStatus.PUBLISHED, 3, 10);
        when(eventRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndStudentId(5L, 7L)).thenReturn(Optional.empty());
        when(registrationRepository.countByEventIdAndStatusIn(eq(5L), anyCollection())).thenReturn(4L);
        when(userRepository.findById(7L)).thenReturn(Optional.of(studentUser));
        when(registrationRepository.saveAndFlush(any(Registration.class))).thenAnswer(inv -> {
            Registration r = inv.getArgument(0);
            r.setId(100L);
            return r;
        });

        RegistrationResponse response = service.register(student, 5L);

        assertEquals(RegistrationStatus.PENDING, response.status());
        assertEquals(5L, response.eventId());
        assertEquals(7L, response.studentId());
        assertFalse(response.attended());
    }

    @Test
    void register_forAnEventThatIsNotPublished_isConflict() {
        when(eventRepository.findByIdForUpdate(5L))
                .thenReturn(Optional.of(event(5L, EventStatus.PENDING_APPROVAL, 3, 10)));

        assertThrows(ConflictException.class, () -> service.register(student, 5L));
        verify(registrationRepository, never()).saveAndFlush(any());
    }

    @Test
    void register_forAnEventThatAlreadyStarted_isConflict() {
        when(eventRepository.findByIdForUpdate(5L))
                .thenReturn(Optional.of(event(5L, EventStatus.PUBLISHED, -1, 10)));

        assertThrows(ConflictException.class, () -> service.register(student, 5L));
    }

    @Test
    void register_whenTheEventIsFull_isConflict() {
        when(eventRepository.findByIdForUpdate(5L))
                .thenReturn(Optional.of(event(5L, EventStatus.PUBLISHED, 3, 2)));
        when(registrationRepository.findByEventIdAndStudentId(5L, 7L)).thenReturn(Optional.empty());
        when(registrationRepository.countByEventIdAndStatusIn(eq(5L), anyCollection())).thenReturn(2L);

        ConflictException ex = assertThrows(ConflictException.class, () -> service.register(student, 5L));
        assertTrue(ex.getMessage().contains("full"));
        verify(registrationRepository, never()).saveAndFlush(any());
    }

    @Test
    void register_twice_isConflict() {
        Event event = event(5L, EventStatus.PUBLISHED, 3, 10);
        when(eventRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndStudentId(5L, 7L))
                .thenReturn(Optional.of(registration(100L, event, RegistrationStatus.PENDING)));

        assertThrows(ConflictException.class, () -> service.register(student, 5L));
    }

    @Test
    void register_afterCancelling_reactivatesTheSameRow() {
        Event event = event(5L, EventStatus.PUBLISHED, 3, 10);
        Registration cancelled = registration(100L, event, RegistrationStatus.CANCELLED);
        cancelled.setRemarks("Cancelled by the student");
        when(eventRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndStudentId(5L, 7L)).thenReturn(Optional.of(cancelled));
        when(registrationRepository.countByEventIdAndStatusIn(eq(5L), anyCollection())).thenReturn(1L);
        when(registrationRepository.saveAndFlush(cancelled)).thenReturn(cancelled);

        RegistrationResponse response = service.register(student, 5L);

        assertEquals(100L, response.id());
        assertEquals(RegistrationStatus.PENDING, response.status());
        assertEquals(null, cancelled.getRemarks());
    }

    // ------------------------------------------------------------------ approval workflow

    @Test
    void approve_marksApprovedAndStampsTheReviewer() {
        Registration r = registration(100L, event(5L, EventStatus.PUBLISHED, 3, 10), RegistrationStatus.PENDING);
        when(registrationRepository.findById(100L)).thenReturn(Optional.of(r));
        when(userRepository.findById(9L)).thenReturn(Optional.of(adminUser));
        when(registrationRepository.saveAndFlush(r)).thenReturn(r);

        RegistrationResponse response = service.approve(admin, 100L);

        assertEquals(RegistrationStatus.APPROVED, response.status());
        assertNotNull(response.reviewedAt());
        assertEquals("Admin User", response.reviewedByName());
    }

    @Test
    void approve_registrationThatIsNotPending_isConflict() {
        Registration r = registration(100L, event(5L, EventStatus.PUBLISHED, 3, 10), RegistrationStatus.APPROVED);
        when(registrationRepository.findById(100L)).thenReturn(Optional.of(r));

        assertThrows(ConflictException.class, () -> service.approve(admin, 100L));
    }

    @Test
    void reject_storesTheReasonAndReleasesTheSeat() {
        Registration r = registration(100L, event(5L, EventStatus.PUBLISHED, 3, 10), RegistrationStatus.PENDING);
        when(registrationRepository.findById(100L)).thenReturn(Optional.of(r));
        when(userRepository.findById(9L)).thenReturn(Optional.of(adminUser));
        when(registrationRepository.saveAndFlush(r)).thenReturn(r);

        RegistrationResponse response = service.reject(admin, 100L, "Not eligible");

        assertEquals(RegistrationStatus.REJECTED, response.status());
        assertEquals("Not eligible", response.remarks());
        assertFalse(RegistrationStatus.ACTIVE.contains(response.status()));
    }

    @Test
    void cancel_byAnotherStudent_isForbidden() {
        Registration r = registration(100L, event(5L, EventStatus.PUBLISHED, 3, 10), RegistrationStatus.PENDING);
        when(registrationRepository.findById(100L)).thenReturn(Optional.of(r));
        AppUserDetails stranger = AppUserDetails.from(user(8L, "Someone Else", Role.STUDENT));

        assertThrows(AccessDeniedException.class, () -> service.cancel(stranger, 100L));
    }

    // ------------------------------------------------------------------ attendance and certificates

    @Test
    void markAttendance_beforeTheEventStarts_isConflict() {
        Registration r = registration(100L, event(5L, EventStatus.PUBLISHED, 2, 10), RegistrationStatus.APPROVED);
        when(registrationRepository.findById(100L)).thenReturn(Optional.of(r));

        assertThrows(ConflictException.class, () -> service.markAttendance(organizer, 100L, true));
    }

    @Test
    void markAttendance_byAnotherOrganizer_isForbidden() {
        Registration r = registration(100L, event(5L, EventStatus.PUBLISHED, -2, 10), RegistrationStatus.APPROVED);
        when(registrationRepository.findById(100L)).thenReturn(Optional.of(r));

        assertThrows(AccessDeniedException.class, () -> service.markAttendance(otherOrganizer, 100L, true));
    }

    @Test
    void markAttendance_forAPendingRegistration_isConflict() {
        Registration r = registration(100L, event(5L, EventStatus.PUBLISHED, -2, 10), RegistrationStatus.PENDING);
        when(registrationRepository.findById(100L)).thenReturn(Optional.of(r));

        assertThrows(ConflictException.class, () -> service.markAttendance(organizer, 100L, true));
    }

    @Test
    void markAttendance_afterTheEventStarted_marksAndTimestamps() {
        Registration r = registration(100L, event(5L, EventStatus.PUBLISHED, -2, 10), RegistrationStatus.APPROVED);
        when(registrationRepository.findById(100L)).thenReturn(Optional.of(r));
        when(registrationRepository.saveAndFlush(r)).thenReturn(r);

        RegistrationResponse response = service.markAttendance(organizer, 100L, true);

        assertTrue(response.attended());
        assertNotNull(response.attendanceMarkedAt());
        assertTrue(response.certificateAvailable());
    }

    @Test
    void certificate_forAStudentWhoDidNotAttend_isConflict() {
        Registration r = registration(100L, event(5L, EventStatus.PUBLISHED, -2, 10), RegistrationStatus.APPROVED);
        when(registrationRepository.findById(100L)).thenReturn(Optional.of(r));

        assertThrows(ConflictException.class, () -> service.certificate(student, 100L));
    }

    @Test
    void certificate_forSomeoneElsesRegistration_isForbidden() {
        Registration r = registration(100L, event(5L, EventStatus.PUBLISHED, -2, 10), RegistrationStatus.APPROVED);
        r.setAttended(true);
        when(registrationRepository.findById(100L)).thenReturn(Optional.of(r));
        AppUserDetails stranger = AppUserDetails.from(user(8L, "Someone Else", Role.STUDENT));

        assertThrows(AccessDeniedException.class, () -> service.certificate(stranger, 100L));
    }

    @Test
    void certificate_forAnEligibleParticipant_returnsAPdf() {
        Registration r = registration(100L, event(5L, EventStatus.PUBLISHED, -2, 10), RegistrationStatus.APPROVED);
        r.setAttended(true);
        when(registrationRepository.findById(100L)).thenReturn(Optional.of(r));
        when(registrationRepository.saveAndFlush(r)).thenReturn(r);

        CertificateFile file = service.certificate(student, 100L);

        assertEquals("certificate-100.pdf", file.filename());
        assertTrue(new String(file.content(), 0, 5, StandardCharsets.ISO_8859_1).startsWith("%PDF"));
        assertNotNull(r.getCertificateIssuedAt());
    }

    // ------------------------------------------------------------------ builders

    private static User user(Long id, String name, Role role) {
        User u = new User();
        u.setId(id);
        u.setFullName(name);
        u.setEmail(name.toLowerCase().replace(' ', '.').replace("..", ".") + "@college.edu");
        u.setRole(role);
        return u;
    }

    private Event event(Long id, EventStatus status, int daysFromNow, int capacity) {
        Event e = new Event();
        e.setId(id);
        e.setTitle("Python Bootcamp");
        e.setDescription("Description");
        e.setEventDateTime(LocalDateTime.now().plusDays(daysFromNow));
        e.setVenue("Computer Lab 2");
        e.setCapacity(capacity);
        e.setCategory(EventCategory.WORKSHOP);
        e.setStatus(status);
        e.setOrganizer(organizerUser);
        return e;
    }

    private Registration registration(Long id, Event event, RegistrationStatus status) {
        Registration r = new Registration();
        r.setId(id);
        r.setEvent(event);
        r.setStudent(studentUser);
        r.setStatus(status);
        r.setRegisteredAt(LocalDateTime.now().minusDays(5));
        return r;
    }
}
