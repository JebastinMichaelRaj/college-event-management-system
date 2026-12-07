package com.college.events.dto;

import jakarta.validation.constraints.NotNull;

public record AttendanceRequest(@NotNull(message = "attended is required") Boolean attended) {
}
