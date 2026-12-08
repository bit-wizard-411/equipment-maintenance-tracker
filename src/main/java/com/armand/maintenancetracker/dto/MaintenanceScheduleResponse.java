package com.armand.maintenancetracker.dto;

import com.armand.maintenancetracker.enums.MaintenanceFrequency;

import java.time.Instant;
import java.time.LocalDate;

public record MaintenanceScheduleResponse(
        Long id,
        Long equipmentId,
        String equipmentName,
        MaintenanceFrequency frequency,
        LocalDate lastPerformedDate,
        LocalDate nextDueDate,
        boolean active,
        String notes,
        Instant createdAt,
        Instant updatedAt
) {
}
