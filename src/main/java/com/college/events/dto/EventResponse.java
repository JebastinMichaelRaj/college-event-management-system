package com.college.events.dto;

import com.college.events.entity.EventCategory;
import com.college.events.entity.EventStatus;

import java.time.LocalDateTime;

public record EventResponse(Long id, String title, String description, LocalDateTime eventDateTime, String venue,
                            int capacity, int seatsTaken, int availableSeats, EventCategory category,
                            EventStatus status, Long organizerId, String organizerName, String rejectionReason,
                            LocalDateTime createdAt, LocalDateTime updatedAt, LocalDateTime submittedAt,
                            LocalDateTime reviewedAt, LocalDateTime cancelledAt) {
}
