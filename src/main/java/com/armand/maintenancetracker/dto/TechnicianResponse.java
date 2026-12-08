package com.armand.maintenancetracker.dto;

import java.time.Instant;

public record TechnicianResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phone,
        String specialty,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
