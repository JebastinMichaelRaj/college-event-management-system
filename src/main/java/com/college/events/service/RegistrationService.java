package com.college.events.service;

import com.college.events.dto.CertificateFile;
import com.college.events.dto.PageResponse;
import com.college.events.dto.RegistrationResponse;
import com.college.events.entity.Event;
import com.college.events.entity.EventStatus;
import com.college.events.entity.Registration;
import com.college.events.entity.RegistrationStatus;
import com.college.events.entity.User;
import com.college.events.exception.ConflictException;
import com.college.events.exception.ResourceNotFoundException;
import com.college.events.repository.EventRepository;
import com.college.events.repository.RegistrationRepository;
import com.college.events.repository.UserRepository;
import com.college.events.security.AppUserDetails;
import com.college.events.util.Paging;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Registration lifecycle:
 * PENDING --approve--> APPROVED --(attendance marked after the event starts)--> certificate
 *    \--reject--> REJECTED
 * PENDING/APPROVED --student cancels--> CANCELLED (the seat is released)
 * A seat is reserved by PENDING and APPROVED registrations.
 */
@Service
@Transactional
public class RegistrationService {

    private final RegistrationRepository registrationRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final CertificateService certificateService;

    public RegistrationService(RegistrationRepository registrationRepository, EventRepository eventRepository,
                               UserRepository userRepository, CertificateService certificateService) {
        this.registrationRepository = registrationRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.certificateService = certificateService;
    }

    // ---------------------------------------------------------------- student actions

    public RegistrationResponse register(AppUserDetails student, Long eventId) {
        // Pessimistic lock on the event row: concurrent registrations queue up, so capacity can't be oversold.
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found"));
        if (event.getStatus() != EventStatus.PUBLISHED) {
            throw new ConflictException("This event is not open for registration");
        }
        if (!event.getEventDateTime().isAfter(LocalDateTime.now())) {
            throw new ConflictException("Registration is closed because the event has already started");
        }
        Optional<Registration> existing = registrationRepository.findByEventIdAndStudentId(eventId, student.getId());
        if (existing.isPresent() && existing.get().getStatus() != RegistrationStatus.CANCELLED) {
            throw new ConflictException(existing.get().getStatus() == RegistrationStatus.REJECTED
                    ? "Your registration for this event was rejected"
                    : "You are already registered for this event");
        }
        long taken = registrationRepository.countByEventIdAndStatusIn(eventId, RegistrationStatus.ACTIVE);
        if (taken >= event.getCapacity()) {
            throw new ConflictException("The event is full");
        }

        Registration registration = existing.orElseGet(Registration::new);
        if (registration.getId() == null) {
            registration.setEvent(event);
            registration.setStudent(loadUser(student.getId()));
        }
        // A previously cancelled registration is re-activated (the unique key allows one row per student/event).
        registration.setStatus(RegistrationStatus.PENDING);
        registration.setRegisteredAt(LocalDateTime.now());
        registration.setRemarks(null);
        registration.setReviewedAt(null);
        registration.setReviewedBy(null);
        registration.setAttended(false);
        registration.setAttendanceMarkedAt(null);
        return toResponse(registrationRepository.saveAndFlush(registration));
    }

    public RegistrationResponse cancel(AppUserDetails student, Long registrationId) {
        Registration registration = find(registrationId);
        if (!registration.getStudent().getId().equals(student.getId())) {
            throw new AccessDeniedException("This is not your registration");
        }
        if (!RegistrationStatus.ACTIVE.contains(registration.getStatus())) {
            throw new ConflictException("Only pending or approved registrations can be cancelled");
        }
        if (!registration.getEvent().getEventDateTime().isAfter(LocalDateTime.now())) {
            throw new ConflictException("The event has already started");
        }
        registration.setStatus(RegistrationStatus.CANCELLED);
        registration.setRemarks("Cancelled by the student");
        return toResponse(registrationRepository.saveAndFlush(registration));
    }

    @Transactional(readOnly = true)
    public Optional<RegistrationResponse> findMine(AppUserDetails student, Long eventId) {
        return registrationRepository.findByEventIdAndStudentId(eventId, student.getId()).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public PageResponse<RegistrationResponse> listMine(AppUserDetails student, RegistrationStatus status,
                                                       int page, int size) {
        Pageable pageable = Paging.of(page, size, Sort.by("registeredAt").descending());
        Page<Registration> result = status == null
                ? registrationRepository.findByStudentId(student.getId(), pageable)
                : registrationRepository.findByStudentIdAndStatus(student.getId(), status, pageable);
        return PageResponse.of(result.map(this::toResponse));
    }

    // ---------------------------------------------------------------- organizer / admin queries

    @Transactional(readOnly = true)
    public PageResponse<RegistrationResponse> listForEvent(AppUserDetails actor, Long eventId,
                                                           RegistrationStatus status, int page, int size) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found"));
        requireEventManager(actor, event);
        Pageable pageable = Paging.of(page, size, Sort.by("registeredAt").ascending());
        Page<Registration> result = status == null
                ? registrationRepository.findByEventId(eventId, pageable)
                : registrationRepository.findByEventIdAndStatus(eventId, status, pageable);
        return PageResponse.of(result.map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public PageResponse<RegistrationResponse> listAll(RegistrationStatus status, int page, int size) {
        Pageable pageable = Paging.of(page, size, Sort.by("registeredAt").ascending());
        Page<Registration> result = status == null
                ? registrationRepository.findAll(pageable)
                : registrationRepository.findByStatus(status, pageable);
        return PageResponse.of(result.map(this::toResponse));
    }

    // ---------------------------------------------------------------- administrator decisions

    public RegistrationResponse approve(AppUserDetails admin, Long registrationId) {
        Registration registration = requirePending(registrationId);
        registration.setStatus(RegistrationStatus.APPROVED);
        registration.setRemarks(null);
        stampReview(registration, admin);
        return toResponse(registrationRepository.saveAndFlush(registration));
    }

    public RegistrationResponse reject(AppUserDetails admin, Long registrationId, String reason) {
        Registration registration = requirePending(registrationId);
        registration.setStatus(RegistrationStatus.REJECTED);
        registration.setRemarks(reason.trim());
        stampReview(registration, admin);
        return toResponse(registrationRepository.saveAndFlush(registration));
    }

    // ---------------------------------------------------------------- attendance and certificates

    public RegistrationResponse markAttendance(AppUserDetails actor, Long registrationId, boolean attended) {
        Registration registration = find(registrationId);
        Event event = registration.getEvent();
        requireEventManager(actor, event);
        if (registration.getStatus() != RegistrationStatus.APPROVED) {
            throw new ConflictException("Attendance can only be marked for approved registrations");
        }
        if (event.getStatus() != EventStatus.PUBLISHED) {
            throw new ConflictException("Attendance can only be marked for published events");
        }
        if (event.getEventDateTime().isAfter(LocalDateTime.now())) {
            throw new ConflictException("Attendance can only be marked once the event has started");
        }
        registration.setAttended(attended);
        registration.setAttendanceMarkedAt(attended ? LocalDateTime.now() : null);
        if (!attended) {
            registration.setCertificateIssuedAt(null);
        }
        return toResponse(registrationRepository.saveAndFlush(registration));
    }

    public CertificateFile certificate(AppUserDetails actor, Long registrationId) {
        Registration registration = find(registrationId);
        boolean isStudent = registration.getStudent().getId().equals(actor.getId());
        if (!isStudent) {
            requireEventManager(actor, registration.getEvent());
        }
        if (!isCertificateAvailable(registration)) {
            throw new ConflictException("A certificate is available only for approved participants who attended "
                    + "an event that has taken place");
        }
        if (registration.getCertificateIssuedAt() == null) {
            registration.setCertificateIssuedAt(LocalDateTime.now());
            registrationRepository.saveAndFlush(registration);
        }
        return new CertificateFile("certificate-" + registration.getId() + ".pdf",
                certificateService.generate(registration));
    }

    // ---------------------------------------------------------------- helpers

    public RegistrationResponse toResponse(Registration r) {
        Event e = r.getEvent();
        User s = r.getStudent();
        return new RegistrationResponse(r.getId(), e.getId(), e.getTitle(), e.getEventDateTime(), e.getVenue(),
                s.getId(), s.getFullName(), s.getEmail(), r.getStatus(), r.isAttended(), r.getAttendanceMarkedAt(),
                r.getRegisteredAt(), r.getReviewedAt(),
                r.getReviewedBy() == null ? null : r.getReviewedBy().getFullName(),
                r.getRemarks(), isCertificateAvailable(r));
    }

    private boolean isCertificateAvailable(Registration r) {
        Event e = r.getEvent();
        return r.getStatus() == RegistrationStatus.APPROVED
                && r.isAttended()
                && e.getStatus() == EventStatus.PUBLISHED
                && !e.getEventDateTime().isAfter(LocalDateTime.now());
    }

    private Registration requirePending(Long registrationId) {
        Registration registration = find(registrationId);
        if (registration.getStatus() != RegistrationStatus.PENDING) {
            throw new ConflictException("Only pending registrations can be approved or rejected");
        }
        if (registration.getEvent().getStatus() != EventStatus.PUBLISHED) {
            throw new ConflictException("The event is no longer published");
        }
        return registration;
    }

    private void stampReview(Registration registration, AppUserDetails admin) {
        registration.setReviewedAt(LocalDateTime.now());
        registration.setReviewedBy(loadUser(admin.getId()));
    }

    /** The event's own organizer, or an administrator. */
    private void requireEventManager(AppUserDetails actor, Event event) {
        if (!actor.isAdmin() && !event.getOrganizer().getId().equals(actor.getId())) {
            throw new AccessDeniedException("You do not manage this event");
        }
    }

    private Registration find(Long id) {
        return registrationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Registration not found"));
    }

    private User loadUser(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
