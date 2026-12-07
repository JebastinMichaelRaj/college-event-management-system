package com.college.events.entity;

import java.util.List;

public enum RegistrationStatus {
    PENDING, APPROVED, REJECTED, CANCELLED;

    /** Statuses that occupy a seat. */
    public static final List<RegistrationStatus> ACTIVE = List.of(PENDING, APPROVED);
}
