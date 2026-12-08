package com.armand.maintenancetracker.dto;

import com.armand.maintenancetracker.enums.EquipmentStatus;

import java.time.Instant;
import java.time.LocalDate;

public record EquipmentResponse(
        Long id,
        String name,
        String category,
        String serialNumber,
        String manufacturer,
        String model,
        String location,
        LocalDate purchaseDate,
        EquipmentStatus status,
        String notes,
        Instant createdAt,
        Instant updatedAt
) {
}
