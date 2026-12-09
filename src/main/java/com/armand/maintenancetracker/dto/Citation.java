package com.armand.maintenancetracker.dto;

/**
 * A manual excerpt used to ground an answer, with enough provenance for the UI to
 * show where the information came from.
 */
public record Citation(
        String source,
        Integer page,
        String snippet,
        Double score
) {
}
