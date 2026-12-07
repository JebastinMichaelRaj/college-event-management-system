package com.college.events.service;

import com.college.events.dto.EventRequest;
import com.college.events.dto.EventResponse;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    @Mock EventRepository eventRepository;
    @Mock RegistrationRepository registrationRepository;
    @Mock UserRepository userRepository;
    @InjectMocks EventService eventService;

    private User organizerUser;
    private User adminUser;
    private AppUserDetails organizer;
    private AppUserDetails otherOrganizer;
    private AppUserDetails admin;

    @BeforeEach
    void setUp() {
        organizerUser = user(1L, "Dr. Meera", Role.ORGANIZER);
        adminUser = user(9L, "Admin", Role.ADMIN);
        organizer = AppUserDetails.from(organizerUser);
        otherOrganizer = AppUserDetails.from(user(2L, "Other Organizer", Role.ORGANIZER));
        admin = AppUserDetails.from(adminUser);
    }

    @Test
    void create_savesDraftOwnedByTheOrganizer() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(organizerUser));
        when(eventRepository.saveAndFlush(any(Event.class))).thenAnswer(inv -> {
            Event e = inv.getArgument(0);
            e.setId(10L);
            return e;
        });
        when(registrationRepository.countByEventIdAndStatusIn(anyLong(), anyCollection())).thenReturn(0L);

        EventRequest request = new EventRequest("  Hack Night  ", "Build things", LocalDateTime.now().plusDays(5),
                "Lab 1", 30, EventCategory.TECHNICAL);
        EventResponse response = eventService.create(organizer, request);

        assertEquals(EventStatus.DRAFT, response.status());
        assertEquals("Hack Night", response.title());
        assertEquals(1L, response.organizerId());
        assertEquals(30, response.availableSeats());
    }

    @Test
    void update_byAnotherOrganizer_isForbidden() {
        when(eventRepository.findById(10L)).thenReturn(Optional.of(event(10L, EventStatus.DRAFT, 5)));
        EventRequest request = new EventRequest("T", "D", LocalDateTime.now().plusDays(5), "V", 10, EventCategory.OTHER);

        assertThrows(AccessDeniedException.class, () -> eventService.update(otherOrganizer, 10L, request));
    }

    @Test
    void update_publishedEvent_isRejectedAsConflict() {
        when(eventRepository.findById(10L)).thenReturn(Optional.of(event(10L, EventStatus.PUBLISHED, 5)));
        EventRequest request = new EventRequest("T", "D", LocalDateTime.now().plusDays(5), "V", 10, EventCategory.OTHER);

        assertThrows(ConflictException.class, () -> eventService.update(organizer, 10L, request));
    }

    @Test
    void update_rejectedEvent_returnsToDraftAndClearsReason() {
        Event event = event(10L, EventStatus.REJECTED, 5);
        event.setRejectionReason("Venue clashes");
        when(eventRepository.findById(10L)).thenReturn(Optional.of(event));
        when(eventRepository.saveAndFlush(event)).thenReturn(event);
        when(registrationRepository.countByEventIdAndStatusIn(anyLong(), anyCollection())).thenReturn(0L);

        eventService.update(organizer, 10L,
                new EventRequest("New", "Desc", LocalDateTime.now().plusDays(6), "Hall", 20, EventCategory.SEMINAR));

        assertEquals(EventStatus.DRAFT, event.getStatus());
        assertEquals(null, event.getRejectionReason());
        assertEquals("New", event.getTitle());
    }

    @Test
    void submit_movesDraftToPendingApproval() {
        Event event = event(10L, EventStatus.DRAFT, 5);
        when(eventRepository.findById(10L)).thenReturn(Optional.of(event));
        when(eventRepository.saveAndFlush(event)).thenReturn(event);
        when(registrationRepository.countByEventIdAndStatusIn(anyLong(), anyCollection())).thenReturn(0L);

        EventResponse response = eventService.submit(organizer, 10L);

        assertEquals(EventStatus.PENDING_APPROVAL, response.status());
        assertNotNull(response.submittedAt());
    }

    @Test
    void submit_eventInThePast_isConflict() {
        when(eventRepository.findById(10L)).thenReturn(Optional.of(event(10L, EventStatus.DRAFT, -1)));

        assertThrows(ConflictException.class, () -> eventService.submit(organizer, 10L));
    }

    @Test
    void approve_publishesAndStampsReviewer() {
        Event event = event(10L, EventStatus.PENDING_APPROVAL, 5);
        when(eventRepository.findById(10L)).thenReturn(Optional.of(event));
        when(userRepository.findById(9L)).thenReturn(Optional.of(adminUser));
        when(eventRepository.saveAndFlush(event)).thenReturn(event);
        when(registrationRepository.countByEventIdAndStatusIn(anyLong(), anyCollection())).thenReturn(0L);

        EventResponse response = eventService.approve(admin, 10L);

        assertEquals(EventStatus.PUBLISHED, response.status());
        assertNotNull(response.reviewedAt());
        assertEquals(adminUser, event.getReviewedBy());
    }

    @Test
    void approve_eventThatIsNotPending_isConflict() {
        when(eventRepository.findById(10L)).thenReturn(Optional.of(event(10L, EventStatus.DRAFT, 5)));

        assertThrows(ConflictException.class, () -> eventService.approve(admin, 10L));
    }

    @Test
    void reject_storesTheReason() {
        Event event = event(10L, EventStatus.PENDING_APPROVAL, 5);
        when(eventRepository.findById(10L)).thenReturn(Optional.of(event));
        when(userRepository.findById(9L)).thenReturn(Optional.of(adminUser));
        when(eventRepository.saveAndFlush(event)).thenReturn(event);
        when(registrationRepository.countByEventIdAndStatusIn(anyLong(), anyCollection())).thenReturn(0L);

        EventResponse response = eventService.reject(admin, 10L, "  Needs a faculty sponsor ");

        assertEquals(EventStatus.REJECTED, response.status());
        assertEquals("Needs a faculty sponsor", response.rejectionReason());
    }

    @Test
    void cancel_cancelsTheEventAndItsActiveRegistrations() {
        Event event = event(10L, EventStatus.PUBLISHED, 5);
        Registration pending = registration(event, RegistrationStatus.PENDING);
        Registration approved = registration(event, RegistrationStatus.APPROVED);
        when(eventRepository.findById(10L)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndStatusIn(eq(10L), anyCollection()))
                .thenReturn(List.of(pending, approved));
        when(eventRepository.saveAndFlush(event)).thenReturn(event);
        when(registrationRepository.countByEventIdAndStatusIn(anyLong(), anyCollection())).thenReturn(0L);

        EventResponse response = eventService.cancel(organizer, 10L);

        assertEquals(EventStatus.CANCELLED, response.status());
        assertEquals(RegistrationStatus.CANCELLED, pending.getStatus());
        assertEquals(RegistrationStatus.CANCELLED, approved.getStatus());
    }

    @Test
    void cancel_startedEvent_isConflict() {
        when(eventRepository.findById(10L)).thenReturn(Optional.of(event(10L, EventStatus.PUBLISHED, -2)));

        assertThrows(ConflictException.class, () -> eventService.cancel(organizer, 10L));
    }

    // ------------------------------------------------------------------ builders

    private static User user(Long id, String name, Role role) {
        User u = new User();
        u.setId(id);
        u.setFullName(name);
        u.setEmail(name.toLowerCase().replace(' ', '.') + "@college.edu");
        u.setRole(role);
        return u;
    }

    private Event event(Long id, EventStatus status, int daysFromNow) {
        Event e = new Event();
        e.setId(id);
        e.setTitle("Workshop");
        e.setDescription("Description");
        e.setEventDateTime(LocalDateTime.now().plusDays(daysFromNow));
        e.setVenue("Hall");
        e.setCapacity(30);
        e.setCategory(EventCategory.WORKSHOP);
        e.setStatus(status);
        e.setOrganizer(organizerUser);
        return e;
    }

    private Registration registration(Event event, RegistrationStatus status) {
        Registration r = new Registration();
        r.setEvent(event);
        r.setStatus(status);
        return r;
    }
}
