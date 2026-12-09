package com.armand.maintenancetracker.dto;

import com.armand.maintenancetracker.enums.AiAction;

import java.time.Instant;

public record AiAuditResponse(
        Long id,
        String username,
        AiAction action,
        String model,
        String question,
        String answer,
        String citations,
        long latencyMs,
        Instant createdAt
) {
}
