package com.college.events.config;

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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalTime;

/** Inserts demo users, events and registrations when the database is empty (sql/seed.sql mirrors this). */
@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository userRepository;
    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminPassword;
    private final String organizerPassword;
    private final String studentPassword;

    public DataSeeder(UserRepository userRepository, EventRepository eventRepository,
                      RegistrationRepository registrationRepository, PasswordEncoder passwordEncoder,
                      @Value("${app.seed.admin-password}") String adminPassword,
                      @Value("${app.seed.organizer-password}") String organizerPassword,
                      @Value("${app.seed.student-password}") String studentPassword) {
        this.userRepository = userRepository;
        this.eventRepository = eventRepository;
        this.registrationRepository = registrationRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminPassword = adminPassword;
        this.organizerPassword = organizerPassword;
        this.studentPassword = studentPassword;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 0) {
            return;
        }
        User admin = user("Admin User", "admin@college.edu", adminPassword, Role.ADMIN);
        User organizer = user("Dr. Meera Nair", "organizer@college.edu", organizerPassword, Role.ORGANIZER);
        User aarav = user("Aarav Sharma", "aarav@college.edu", studentPassword, Role.STUDENT);
        User diya = user("Diya Patel", "diya@college.edu", studentPassword, Role.STUDENT);
        User rohan = user("Rohan Iyer", "rohan@college.edu", studentPassword, Role.STUDENT);

        Event workshop = event(organizer, admin, "AI and Machine Learning Workshop",
                "A hands-on introduction to machine learning with Python: data preparation, training and evaluating a first model.",
                days(10, 10), "Seminar Hall A", 40, EventCategory.WORKSHOP, EventStatus.PUBLISHED);
        Event hackathon = event(organizer, admin, "Tech Fest Hackathon 2026",
                "A 24-hour team hackathon. Build something useful, demo it to the judges and win prizes.",
                days(20, 9), "Main Auditorium", 100, EventCategory.TECHNICAL, EventStatus.PUBLISHED);
        Event openMic = event(organizer, admin, "Open Mic Night",
                "Music, poetry and stand-up. Only a few performer slots are available.",
                days(15, 18), "Open Air Theatre", 2, EventCategory.CULTURAL, EventStatus.PUBLISHED);
        Event pastWorkshop = event(organizer, admin, "Python Bootcamp (completed)",
                "A one-day Python bootcamp for first-year students. Attendance has been taken for part of the group.",
                days(-7, 10), "Computer Lab 2", 30, EventCategory.WORKSHOP, EventStatus.PUBLISHED);
        event(organizer, null, "Career Guidance Seminar",
                "Industry speakers talk about internships, placements and building a portfolio.",
                days(30, 11), "Seminar Hall B", 150, EventCategory.SEMINAR, EventStatus.PENDING_APPROVAL);
        event(organizer, null, "Photography Walk",
                "A sunrise walk around the campus. Bring your own camera or phone.",
                days(25, 6), "Main Gate", 25, EventCategory.OTHER, EventStatus.DRAFT);

        registration(workshop, aarav, RegistrationStatus.PENDING, false, null);
        registration(workshop, rohan, RegistrationStatus.APPROVED, false, admin);
        registration(openMic, diya, RegistrationStatus.APPROVED, false, admin);
        registration(openMic, rohan, RegistrationStatus.PENDING, false, null);   // the event is now full (2/2)
        registration(pastWorkshop, aarav, RegistrationStatus.APPROVED, true, admin);   // certificate ready
        registration(pastWorkshop, diya, RegistrationStatus.APPROVED, false, admin);   // organizer can mark attendance
        log.info("Demo data inserted (users, events, registrations). Hackathon event id={}", hackathon.getId());
    }

    private static LocalDateTime days(int offset, int hour) {
        return LocalDateTime.now().toLocalDate().plusDays(offset).atTime(LocalTime.of(hour, 0));
    }

    private User user(String name, String email, String rawPassword, Role role) {
        User u = new User();
        u.setFullName(name);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode(rawPassword));
        u.setRole(role);
        return userRepository.save(u);
    }

    private Event event(User organizer, User reviewer, String title, String description, LocalDateTime when,
                        String venue, int capacity, EventCategory category, EventStatus status) {
        Event e = new Event();
        e.setTitle(title);
        e.setDescription(description);
        e.setEventDateTime(when);
        e.setVenue(venue);
        e.setCapacity(capacity);
        e.setCategory(category);
        e.setStatus(status);
        e.setOrganizer(organizer);
        if (status != EventStatus.DRAFT) {
            e.setSubmittedAt(LocalDateTime.now().minusDays(3));
        }
        if (status == EventStatus.PUBLISHED) {
            e.setReviewedBy(reviewer);
            e.setReviewedAt(LocalDateTime.now().minusDays(2));
        }
        return eventRepository.save(e);
    }

    private void registration(Event event, User student, RegistrationStatus status, boolean attended, User reviewer) {
        Registration r = new Registration();
        r.setEvent(event);
        r.setStudent(student);
        r.setStatus(status);
        r.setRegisteredAt(LocalDateTime.now().minusDays(1));
        if (reviewer != null) {
            r.setReviewedBy(reviewer);
            r.setReviewedAt(LocalDateTime.now().minusHours(12));
        }
        if (attended) {
            r.setAttended(true);
            r.setAttendanceMarkedAt(LocalDateTime.now().minusDays(6));
        }
        registrationRepository.save(r);
    }
}
