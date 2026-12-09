package com.armand.maintenancetracker.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WorkOrderDraftRequest(
        @NotBlank(message = "Request is required")
        @Size(max = 1000, message = "Request must be at most 1000 characters")
        String request,

        Long equipmentId
) {
}
