package com.armand.maintenancetracker.dto;

import java.time.Instant;

public record ManualResponse(
        Long id,
        String title,
        String filename,
        int chunkCount,
        String uploadedBy,
        Instant uploadedAt
) {
}
