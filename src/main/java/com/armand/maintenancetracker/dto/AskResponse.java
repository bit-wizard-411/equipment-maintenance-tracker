package com.armand.maintenancetracker.dto;

import java.util.List;

public record AskResponse(
        String answer,
        List<Citation> citations,
        String model,
        long latencyMs
) {
}
