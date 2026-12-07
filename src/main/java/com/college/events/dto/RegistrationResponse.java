package com.college.events.dto;

import com.college.events.entity.RegistrationStatus;

import java.time.LocalDateTime;

public record RegistrationResponse(Long id, Long eventId, String eventTitle, LocalDateTime eventDateTime,
                                   String venue, Long studentId, String studentName, String studentEmail,
                                   RegistrationStatus status, boolean attended, LocalDateTime attendanceMarkedAt,
                                   LocalDateTime registeredAt, LocalDateTime reviewedAt, String reviewedByName,
                                   String remarks, boolean certificateAvailable) {
}
