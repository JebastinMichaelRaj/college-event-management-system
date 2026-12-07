package com.college.events.service;

import com.college.events.dto.EventRequest;
import com.college.events.dto.EventResponse;
import com.college.events.dto.PageResponse;
import com.college.events.entity.Event;
import com.college.events.entity.EventCategory;
import com.college.events.entity.EventStatus;
import com.college.events.entity.Registration;
import com.college.events.entity.RegistrationStatus;
import com.college.events.entity.User;
import com.college.events.exception.ConflictException;
import com.college.events.exception.ResourceNotFoundException;
import com.college.events.repository.EventRepository;
import com.college.events.repository.EventSpecifications;
import com.college.events.repository.RegistrationRepository;
import com.college.events.repository.UserRepository;
import com.college.events.security.AppUserDetails;
import com.college.events.util.Paging;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Event lifecycle:
 * DRAFT --submit--> PENDING_APPROVAL --approve--> PUBLISHED
 *                                    \--reject--> REJECTED --edit--> DRAFT
 * Any non-cancelled future event can be CANCELLED by its organizer or an administrator.
 */
@Service
@Transactional
public class EventService {

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final UserRepository userRepository;

    public EventService(EventRepository eventRepository, RegistrationRepository registrationRepository,
                        UserRepository userRepository) {
        this.eventRepository = eventRepository;
        this.registrationRepository = registrationRepository;
        this.userRepository = userRepository;
    }

    // ---------------------------------------------------------------- organizer actions

    public EventResponse create(AppUserDetails actor, EventRequest request) {
        Event event = new Event();
        apply(event, request);
        event.setOrganizer(loadUser(actor.getId()));
        event.setStatus(EventStatus.DRAFT);
        return toResponse(eventRepository.saveAndFlush(event));
    }

    public EventResponse update(AppUserDetails actor, Long id, EventRequest request) {
        Event event = findEvent(id);
        requireOwner(actor, event);
        if (event.getStatus() != EventStatus.DRAFT && event.getStatus() != EventStatus.REJECTED) {
            throw new ConflictException("Only draft or rejected events can be edited");
        }
        apply(event, request);
        event.setStatus(EventStatus.DRAFT);
        event.setRejectionReason(null);
        return toResponse(eventRepository.saveAndFlush(event));
    }

    /** "Publish" from the organizer's side: sends the draft to the administrators for approval. */
    public EventResponse submit(AppUserDetails actor, Long id) {
        Event event = findEvent(id);
        requireOwner(actor, event);
        if (event.getStatus() != EventStatus.DRAFT) {
            throw new ConflictException("Only draft events can be submitted for approval");
        }
        if (!event.getEventDateTime().isAfter(LocalDateTime.now())) {
            throw new ConflictException("The event date is in the past; edit the event before submitting");
        }
        event.setStatus(EventStatus.PENDING_APPROVAL);
        event.setSubmittedAt(LocalDateTime.now());
        return toResponse(eventRepository.saveAndFlush(event));
    }

    public EventResponse cancel(AppUserDetails actor, Long id) {
        Event event = findEvent(id);
        if (!actor.isAdmin()) {
            requireOwner(actor, event);
        }
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException("The event is already cancelled");
        }
        if (!event.getEventDateTime().isAfter(LocalDateTime.now())) {
            throw new ConflictException("Events that have already started cannot be cancelled");
        }
        event.setStatus(EventStatus.CANCELLED);
        event.setCancelledAt(LocalDateTime.now());
        for (Registration r : registrationRepository.findByEventIdAndStatusIn(id, RegistrationStatus.ACTIVE)) {
            r.setStatus(RegistrationStatus.CANCELLED);
            r.setRemarks("The event was cancelled");
        }
        return toResponse(eventRepository.saveAndFlush(event));
    }

    // ---------------------------------------------------------------- administrator actions

    public EventResponse approve(AppUserDetails admin, Long id) {
        Event event = findEvent(id);
        requirePendingApproval(event);
        event.setStatus(EventStatus.PUBLISHED);
        event.setRejectionReason(null);
        stampReview(event, admin);
        return toResponse(eventRepository.saveAndFlush(event));
    }

    public EventResponse reject(AppUserDetails admin, Long id, String reason) {
        Event event = findEvent(id);
        requirePendingApproval(event);
        event.setStatus(EventStatus.REJECTED);
        event.setRejectionReason(reason.trim());
        stampReview(event, admin);
        return toResponse(eventRepository.saveAndFlush(event));
    }

    // ---------------------------------------------------------------- queries

    @Transactional(readOnly = true)
    public EventResponse get(AppUserDetails actor, Long id) {
        Event event = findEvent(id);
        boolean visible = event.getStatus() == EventStatus.PUBLISHED
                || actor.isAdmin()
                || event.getOrganizer().getId().equals(actor.getId());
        if (!visible) {
            throw new ResourceNotFoundException("Event not found");
        }
        return toResponse(event);
    }

    /** Published events for everyone: keyword, category and date-range filters plus pagination. */
    @Transactional(readOnly = true)
    public PageResponse<EventResponse> searchPublished(String keyword, EventCategory category, LocalDate from,
                                                       LocalDate to, boolean includePast, int page, int size) {
        Specification<Event> spec = EventSpecifications.hasStatus(EventStatus.PUBLISHED);
        if (hasText(keyword)) {
            spec = spec.and(EventSpecifications.keyword(keyword));
        }
        if (category != null) {
            spec = spec.and(EventSpecifications.hasCategory(category));
        }
        if (from != null) {
            spec = spec.and(EventSpecifications.startsAtOrAfter(from.atStartOfDay()));
        } else if (!includePast) {
            spec = spec.and(EventSpecifications.startsAtOrAfter(LocalDateTime.now()));
        }
        if (to != null) {
            spec = spec.and(EventSpecifications.startsBefore(to.plusDays(1).atStartOfDay()));
        }
        Sort sort = includePast ? Sort.by("eventDateTime").descending() : Sort.by("eventDateTime").ascending();
        return toPage(spec, page, size, sort);
    }

    @Transactional(readOnly = true)
    public PageResponse<EventResponse> searchMine(AppUserDetails actor, EventStatus status, String keyword,
                                                  int page, int size) {
        Specification<Event> spec = EventSpecifications.organizedBy(actor.getId());
        if (status != null) {
            spec = spec.and(EventSpecifications.hasStatus(status));
        }
        if (hasText(keyword)) {
            spec = spec.and(EventSpecifications.keyword(keyword));
        }
        return toPage(spec, page, size, Sort.by("updatedAt").descending());
    }

    @Transactional(readOnly = true)
    public PageResponse<EventResponse> searchAll(EventStatus status, String keyword, int page, int size) {
        Specification<Event> spec = (root, query, cb) -> cb.conjunction();
        if (status != null) {
            spec = spec.and(EventSpecifications.hasStatus(status));
        }
        if (hasText(keyword)) {
            spec = spec.and(EventSpecifications.keyword(keyword));
        }
        return toPage(spec, page, size, Sort.by("updatedAt").descending());
    }

    // ---------------------------------------------------------------- helpers

    public EventResponse toResponse(Event e) {
        int taken = (int) registrationRepository.countByEventIdAndStatusIn(e.getId(), RegistrationStatus.ACTIVE);
        return new EventResponse(e.getId(), e.getTitle(), e.getDescription(), e.getEventDateTime(), e.getVenue(),
                e.getCapacity(), taken, Math.max(0, e.getCapacity() - taken), e.getCategory(), e.getStatus(),
                e.getOrganizer().getId(), e.getOrganizer().getFullName(), e.getRejectionReason(),
                e.getCreatedAt(), e.getUpdatedAt(), e.getSubmittedAt(), e.getReviewedAt(), e.getCancelledAt());
    }

    private PageResponse<EventResponse> toPage(Specification<Event> spec, int page, int size, Sort sort) {
        Page<Event> result = eventRepository.findAll(spec, Paging.of(page, size, sort));
        return PageResponse.of(result.map(this::toResponse));
    }

    private void apply(Event event, EventRequest request) {
        event.setTitle(request.title().trim());
        event.setDescription(request.description().trim());
        event.setEventDateTime(request.eventDateTime());
        event.setVenue(request.venue().trim());
        event.setCapacity(request.capacity());
        event.setCategory(request.category());
    }

    private void stampReview(Event event, AppUserDetails admin) {
        event.setReviewedAt(LocalDateTime.now());
        event.setReviewedBy(loadUser(admin.getId()));
    }

    private void requirePendingApproval(Event event) {
        if (event.getStatus() != EventStatus.PENDING_APPROVAL) {
            throw new ConflictException("Only events pending approval can be approved or rejected");
        }
    }

    private void requireOwner(AppUserDetails actor, Event event) {
        if (!event.getOrganizer().getId().equals(actor.getId())) {
            throw new AccessDeniedException("You do not own this event");
        }
    }

    private Event findEvent(Long id) {
        return eventRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Event not found"));
    }

    private User loadUser(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}
