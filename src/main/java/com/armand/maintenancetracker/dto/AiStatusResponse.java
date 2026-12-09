package com.armand.maintenancetracker.dto;

public record AiStatusResponse(
        boolean enabled,
        boolean available,
        String chatModel,
        String embeddingModel,
        long manualCount,
        String message
) {
}
