package com.armand.maintenancetracker.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CopilotServiceTest {

    @Test
    void treatsProcedureQuestionsAsManualOnly() {
        assertThat(CopilotService.isTrackerQuestion(
                "A centrifugal pump is vibrating and suction pressure is low. What should I check first?"))
                .isFalse();
        assertThat(CopilotService.isTrackerQuestion(
                "The press drifts down when it is stopped. What does that mean?"))
                .isFalse();
        assertThat(CopilotService.isTrackerQuestion(
                "Open the casing and inspect the seal."))
                .isFalse();
        assertThat(CopilotService.isTrackerQuestion(
                "The spindle overheats due to a blocked coolant filter."))
                .isFalse();
    }

    @Test
    void recognisesTrackerQuestions() {
        assertThat(CopilotService.isTrackerQuestion("Which maintenance is overdue right now?")).isTrue();
        assertThat(CopilotService.isTrackerQuestion("What is the status of the air compressor?")).isTrue();
        assertThat(CopilotService.isTrackerQuestion("Show me open work orders.")).isTrue();
        assertThat(CopilotService.isTrackerQuestion("When is the next due date for the forklift?")).isTrue();
        assertThat(CopilotService.isTrackerQuestion("Which equipment is under maintenance?")).isTrue();
    }
}
