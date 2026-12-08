package com.armand.maintenancetracker.dto;

import com.armand.maintenancetracker.enums.Role;

import java.time.Instant;

public record UserResponse(
        Long id,
        String username,
        Role role,
        boolean enabled,
        Instant createdAt
) {
}
