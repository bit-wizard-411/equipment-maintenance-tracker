package com.armand.maintenancetracker.dto;

import com.armand.maintenancetracker.enums.MaintenanceFrequency;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record MaintenanceScheduleRequest(
        @NotNull Long equipmentId,
        @NotNull MaintenanceFrequency frequency,
        LocalDate lastPerformedDate,
        @NotNull LocalDate nextDueDate,
        Boolean active,
        @Size(max = 1000) String notes
) {
}
