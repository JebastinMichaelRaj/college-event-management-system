package com.college.events.dto;

import com.college.events.entity.EventCategory;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record EventRequest(
        @NotBlank(message = "Title is required") @Size(max = 150, message = "Title must be at most 150 characters") String title,
        @NotBlank(message = "Description is required") @Size(max = 2000, message = "Description must be at most 2000 characters") String description,
        @NotNull(message = "Date and time are required") @Future(message = "Date and time must be in the future") LocalDateTime eventDateTime,
        @NotBlank(message = "Venue is required") @Size(max = 150, message = "Venue must be at most 150 characters") String venue,
        @NotNull(message = "Capacity is required") @Min(value = 1, message = "Capacity must be at least 1")
        @Max(value = 10000, message = "Capacity must be at most 10000") Integer capacity,
        @NotNull(message = "Category is required") EventCategory category) {
}
