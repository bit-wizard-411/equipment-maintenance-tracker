package com.armand.maintenancetracker.dto;

import com.armand.maintenancetracker.enums.MaintenanceStatus;
import com.armand.maintenancetracker.enums.MaintenanceType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record MaintenanceRecordResponse(
        Long id,
        Long equipmentId,
        String equipmentName,
        Long technicianId,
        String technicianName,
        MaintenanceType type,
        MaintenanceStatus status,
        LocalDate scheduledDate,
        LocalDate completedDate,
        String description,
        String workPerformed,
        BigDecimal cost,
        Instant createdAt,
        Instant updatedAt
) {
}
