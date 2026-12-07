package com.college.events.service;

import com.college.events.entity.EventStatus;
import com.college.events.entity.RegistrationStatus;
import com.college.events.repository.EventRepository;
import com.college.events.repository.RegistrationRepository;
import com.college.events.repository.UserRepository;
import com.college.events.security.AppUserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/** Role-specific numbers shown on each dashboard. */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final UserRepository userRepository;

    public DashboardService(EventRepository eventRepository, RegistrationRepository registrationRepository,
                            UserRepository userRepository) {
        this.eventRepository = eventRepository;
        this.registrationRepository = registrationRepository;
        this.userRepository = userRepository;
    }

    public Map<String, Long> stats(AppUserDetails actor) {
        Map<String, Long> stats = new LinkedHashMap<>();
        Long id = actor.getId();
        switch (actor.getRole()) {
            case STUDENT -> {
                stats.put("upcomingEvents",
                        eventRepository.countByStatusAndEventDateTimeAfter(EventStatus.PUBLISHED, LocalDateTime.now()));
                stats.put("pendingRegistrations",
                        registrationRepository.countByStudentIdAndStatus(id, RegistrationStatus.PENDING));
                stats.put("approvedRegistrations",
                        registrationRepository.countByStudentIdAndStatus(id, RegistrationStatus.APPROVED));
                stats.put("certificatesEarned",
                        registrationRepository.countByStudentIdAndStatusAndAttendedTrue(id, RegistrationStatus.APPROVED));
            }
            case ORGANIZER -> {
                stats.put("totalEvents", eventRepository.countByOrganizerId(id));
                stats.put("drafts", eventRepository.countByOrganizerIdAndStatus(id, EventStatus.DRAFT));
                stats.put("pendingApproval",
                        eventRepository.countByOrganizerIdAndStatus(id, EventStatus.PENDING_APPROVAL));
                stats.put("published", eventRepository.countByOrganizerIdAndStatus(id, EventStatus.PUBLISHED));
                stats.put("rejected", eventRepository.countByOrganizerIdAndStatus(id, EventStatus.REJECTED));
            }
            case ADMIN -> {
                stats.put("eventsAwaitingApproval", eventRepository.countByStatus(EventStatus.PENDING_APPROVAL));
                stats.put("registrationsAwaitingApproval",
                        registrationRepository.countByStatus(RegistrationStatus.PENDING));
                stats.put("publishedEvents", eventRepository.countByStatus(EventStatus.PUBLISHED));
                stats.put("totalUsers", userRepository.count());
            }
        }
        return stats;
    }
}
