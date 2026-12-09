package com.armand.maintenancetracker.dto;

import com.armand.maintenancetracker.enums.MaintenanceType;

import java.time.LocalDate;
import java.util.List;

/**
 * Suggested work order. The user must confirm it before it is persisted through the
 * normal maintenance-record endpoint.
 */
public record WorkOrderDraftResponse(
        Long equipmentId,
        String equipmentName,
        MaintenanceType type,
        LocalDate scheduledDate,
        String description,
        String source,
        List<Citation> citations,
        String model,
        long latencyMs
) {
}
