package com.armand.maintenancetracker.dto;

import com.armand.maintenancetracker.enums.EquipmentStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record EquipmentRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 80) String category,
        @NotBlank @Size(max = 80) String serialNumber,
        @Size(max = 80) String manufacturer,
        @Size(max = 80) String model,
        @Size(max = 120) String location,
        @PastOrPresent LocalDate purchaseDate,
        EquipmentStatus status,
        @Size(max = 1000) String notes
) {
}
