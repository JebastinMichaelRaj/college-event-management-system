package com.college.events.repository;

import com.college.events.entity.Event;
import com.college.events.entity.EventCategory;
import com.college.events.entity.EventStatus;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;
import java.util.Locale;

/** Small building blocks for the dynamic event search/filter queries. */
public final class EventSpecifications {

    private EventSpecifications() {
    }

    public static Specification<Event> hasStatus(EventStatus status) {
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    public static Specification<Event> hasCategory(EventCategory category) {
        return (root, query, cb) -> cb.equal(root.get("category"), category);
    }

    public static Specification<Event> organizedBy(Long organizerId) {
        return (root, query, cb) -> cb.equal(root.get("organizer").get("id"), organizerId);
    }

    public static Specification<Event> keyword(String keyword) {
        String like = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("title")), like),
                cb.like(cb.lower(root.get("description")), like),
                cb.like(cb.lower(root.get("venue")), like));
    }

    public static Specification<Event> startsAtOrAfter(LocalDateTime time) {
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("eventDateTime"), time);
    }

    public static Specification<Event> startsBefore(LocalDateTime time) {
        return (root, query, cb) -> cb.lessThan(root.get("eventDateTime"), time);
    }
}
