package com.college.events.repository;

import com.college.events.entity.Registration;
import com.college.events.entity.RegistrationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RegistrationRepository extends JpaRepository<Registration, Long> {

    Optional<Registration> findByEventIdAndStudentId(Long eventId, Long studentId);

    long countByEventIdAndStatusIn(Long eventId, Collection<RegistrationStatus> statuses);

    List<Registration> findByEventIdAndStatusIn(Long eventId, Collection<RegistrationStatus> statuses);

    @EntityGraph(attributePaths = {"event", "student"})
    Page<Registration> findByStudentId(Long studentId, Pageable pageable);

    @EntityGraph(attributePaths = {"event", "student"})
    Page<Registration> findByStudentIdAndStatus(Long studentId, RegistrationStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"event", "student"})
    Page<Registration> findByEventId(Long eventId, Pageable pageable);

    @EntityGraph(attributePaths = {"event", "student"})
    Page<Registration> findByEventIdAndStatus(Long eventId, RegistrationStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"event", "student"})
    Page<Registration> findByStatus(RegistrationStatus status, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"event", "student"})
    Page<Registration> findAll(Pageable pageable);

    long countByStatus(RegistrationStatus status);

    long countByStudentIdAndStatus(Long studentId, RegistrationStatus status);

    long countByStudentIdAndStatusAndAttendedTrue(Long studentId, RegistrationStatus status);
}
