package com.armand.maintenancetracker.service;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CitationSanitizerTest {

    private static Document excerpt(String source, int page) {
        return new Document("excerpt", Map.of("source", source, "page", page));
    }

    @Test
    void keepsCitationsThatMatchRetrievedSources() {
        List<Document> documents = List.of(excerpt("SOP-PUMP-05", 1));

        String answer = CitationSanitizer.sanitize(
                "Inspect the suction strainer first [SOP-PUMP-05, page 1].", documents);

        assertThat(answer).contains("[SOP-PUMP-05, page 1]");
    }

    @Test
    void removesInventedCitationsAndBareLabels() {
        List<Document> documents = List.of(excerpt("SOP-COMP-03", 1));

        String answer = CitationSanitizer.sanitize("""
                The compressor is overdue [SOP-COMP-01, page 3]. Check the mounting bolts \
                according to SOP-COMP-03. Also consult SOP-HYD-02 for the setting.""", documents);

        assertThat(answer).doesNotContain("SOP-COMP-01");
        assertThat(answer).doesNotContain("SOP-HYD-02");
        assertThat(answer).contains("SOP-COMP-03");
    }

    @Test
    void rejectsCitationsToPagesThatWereNotRetrieved() {
        List<Document> documents = List.of(excerpt("SOP-PRESS-01", 1));

        String answer = CitationSanitizer.sanitize(
                "Check the relief valve [SOP-PRESS-01, page 3].", documents);

        assertThat(answer).doesNotContain("SOP-PRESS-01");
    }

    @Test
    void removesAllManualCitationsWhenNothingWasRetrieved() {
        String answer = CitationSanitizer.sanitize("""
                I don't have that in the available manuals or tracker data. \
                Please consult [SOP-PUMP-05, page 1] for specifications.""", List.of());

        assertThat(answer).doesNotContain("SOP-PUMP-05");
        assertThat(answer).contains("I don't have that in the available manuals or tracker data.");
    }

    @Test
    void leavesTrackerRecordBracketsUntouched() {
        String answer = CitationSanitizer.sanitize(
                "Recent work order: [CORRECTIVE, SCHEDULED, 2026-12-13, Battery not holding charge].",
                List.of());

        assertThat(answer).contains("[CORRECTIVE, SCHEDULED, 2026-12-13, Battery not holding charge]");
    }
}
