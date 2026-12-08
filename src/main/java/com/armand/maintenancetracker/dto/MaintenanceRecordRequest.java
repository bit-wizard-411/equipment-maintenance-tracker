package com.armand.maintenancetracker.dto;

import com.armand.maintenancetracker.enums.MaintenanceStatus;
import com.armand.maintenancetracker.enums.MaintenanceType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record MaintenanceRecordRequest(
        @NotNull Long equipmentId,
        Long technicianId,
        @NotNull MaintenanceType type,
        MaintenanceStatus status,
        LocalDate scheduledDate,
        LocalDate completedDate,
        @Size(max = 2000) String description,
        @Size(max = 2000) String workPerformed,
        @DecimalMin("0.0") @Digits(integer = 10, fraction = 2) BigDecimal cost
) {
}
