package com.armand.maintenancetracker.service;

import com.armand.maintenancetracker.config.AiProperties;
import com.armand.maintenancetracker.dto.AskResponse;
import com.armand.maintenancetracker.dto.AiStatusResponse;
import com.armand.maintenancetracker.dto.Citation;
import com.armand.maintenancetracker.dto.WorkOrderDraftResponse;
import com.armand.maintenancetracker.entity.Equipment;
import com.armand.maintenancetracker.enums.AiAction;
import com.armand.maintenancetracker.enums.MaintenanceType;
import com.armand.maintenancetracker.exception.AiUnavailableException;
import com.armand.maintenancetracker.exception.ResourceNotFoundException;
import com.armand.maintenancetracker.repository.EquipmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The maintenance copilot: retrieval-augmented answers with citations, plus draft work
 * orders that the user must confirm. Everything runs against a local Ollama model.
 */
@Service
public class CopilotService {

    private static final Logger log = LoggerFactory.getLogger(CopilotService.class);

    private static final String SYSTEM_PROMPT = """
            You are the Maintenance Copilot inside an equipment maintenance tracker.
            Follow these rules exactly:
            - TRACKER DATA is the only source for site facts: equipment status, due dates,
              overdue items, and work orders. Never invent dates, updates, or a reason for a status.
              If TRACKER DATA says it was not requested, do not state any status or due date.
            - Only schedules listed under OVERDUE are overdue. Work orders are not schedules:
              a work order, even one with a past or future date, must never be called overdue or
              used as evidence that maintenance is overdue. When asked what is overdue, list only
              the OVERDUE entries and do not mention upcoming schedules or work orders.
            - MANUAL EXCERPTS are the only source for procedures and specifications. Cite each
              excerpt you use inline next to the relevant step, for example [SOP-PUMP-05, page 1],
              using only a source label that appears verbatim in the excerpts.
            - Answer the exact symptom or question asked. If several fault sections are present,
              use the one that matches the question and ignore the others.
            - Only mention equipment named in the question or directly involved in it. Do not
              restate unrelated assets, work orders, or raw status lines from TRACKER DATA.
            - If the question names an asset that is not listed in TRACKER DATA, say it is not
              tracked. Never transfer another asset's status, due date, or work order to it.
            - If the excerpts say no relevant excerpt, do not answer from general knowledge. Do not
              supply a procedure, specification, pressure rating, torque, interval, or other value
              from memory. Say "I don't have that in the available manuals or tracker data."
              You may suggest asking an admin to upload the manual or raising an inspection.
              After refusing, do not supply procedures, steps, or values anyway.
            - When excerpts are present, use only those excerpts for the answer. Never attach a
              manual citation to a tracker fact, or a tracker fact to a manual citation.
            - Never invent equipment, sources, pages, steps, or specifications.
            - Be concise: at most about 120 words. Use short numbered steps for a procedure.
            - You are advisory only. Remind the user to follow site lockout/tagout and safety
              procedures, and to involve a qualified technician for safety-critical work.
            """;

    private static final String DRAFT_SYSTEM_PROMPT = """
            You draft maintenance work orders for an equipment maintenance tracker.
            Use only the supplied manual excerpts and tracker data. Today is %s.
            Return only a JSON object with exactly these fields:
            {
              "equipmentName": "name of the equipment, copied from the tracker data when possible",
              "type": "one of PREVENTIVE, CORRECTIVE, INSPECTION, CALIBRATION",
              "scheduledDate": "YYYY-MM-DD, between today and 14 days from today",
              "description": "concise work-order description with the concrete checks to perform, under 35 words",
              "source": "the manual source label used, for example SOP-PUMP-01"
            }
            Do not include markdown, commentary, or any extra fields.
            """;

    /**
     * Only tracker questions need the live snapshot. Sending assets and recent work orders
     * with a pure procedure question invites the model to attach an unrelated asset's fault
     * to the question, so procedural answers get the manual excerpts alone.
     */
    private static final Pattern TRACKER_QUERY = Pattern.compile(
            "(?i)\\b(status|state|overdue|upcoming|coming up|next due|due(?!\\s+to)|schedule[sd]?|"
                    + "work orders?|maintenance records?|technicians?|assigned|in progress|"
                    + "completed work|out of service|under maintenance|operational|retired|"
                    + "history|last serviced|how many|which assets?|equipment list)\\b");

    private static final Pattern OVERDUE_QUERY = Pattern.compile("(?i)\\boverdue\\b|\\bpast due\\b");

    private final ChatClient chatClient;
    private final ManualKnowledgeBase knowledgeBase;
    private final BusinessContextService businessContextService;
    private final AiAuditService auditService;
    private final EquipmentRepository equipmentRepository;
    private final AiProperties properties;
    private final String ollamaBaseUrl;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .build();

    public CopilotService(ChatClient chatClient,
                          ManualKnowledgeBase knowledgeBase,
                          BusinessContextService businessContextService,
                          AiAuditService auditService,
                          EquipmentRepository equipmentRepository,
                          AiProperties properties,
                          @Value("${spring.ai.ollama.base-url:http://localhost:11434}") String ollamaBaseUrl) {
        this.chatClient = chatClient;
        this.knowledgeBase = knowledgeBase;
        this.businessContextService = businessContextService;
        this.auditService = auditService;
        this.equipmentRepository = equipmentRepository;
        this.properties = properties;
        this.ollamaBaseUrl = ollamaBaseUrl.replaceAll("/+$", "");
    }

    public AskResponse ask(String question, Long equipmentId, String username) {
        requireEnabled();
        long started = System.nanoTime();

        List<Document> documents = knowledgeBase.search(question);
        String businessContext = answerContext(question, equipmentId);
        String userPrompt = buildAnswerPrompt(question, businessContext, documents);

        String answer;
        try {
            answer = chatClient.prompt()
                    .system(SYSTEM_PROMPT)
                    .user(userPrompt)
                    .options(chatOptions(300, 0.2))
                    .call()
                    .content();
        } catch (RuntimeException ex) {
            throw unavailable(ex);
        }

        long latencyMs = (System.nanoTime() - started) / 1_000_000;
        List<Citation> citations = toCitations(documents);
        String cleanAnswer = CitationSanitizer.sanitize(answer, documents);
        auditService.record(username, AiAction.ASK, properties.getChatModel(), question, cleanAnswer, citations, latencyMs);

        return new AskResponse(cleanAnswer, citations, properties.getChatModel(), latencyMs);
    }

    public WorkOrderDraftResponse draftWorkOrder(String request, Long equipmentId, String username) {
        requireEnabled();
        long started = System.nanoTime();

        List<Document> documents = knowledgeBase.search(request);
        String businessContext = businessContextService.buildContext(equipmentId);
        String userPrompt = buildDraftPrompt(request, businessContext, documents);

        DraftPayload payload;
        try {
            payload = chatClient.prompt()
                    .system(DRAFT_SYSTEM_PROMPT.formatted(LocalDate.now()))
                    .user(userPrompt)
                    .options(chatOptions(320, 0.1))
                    .call()
                    .entity(DraftPayload.class);
        } catch (RuntimeException ex) {
            throw unavailable(ex);
        }

        if (payload == null) {
            throw new AiUnavailableException("The local model returned an empty work-order draft. Try rephrasing.");
        }

        long latencyMs = (System.nanoTime() - started) / 1_000_000;
        List<Citation> citations = toCitations(documents);
        Equipment equipment = resolveEquipment(equipmentId, payload.equipmentName());
        MaintenanceType type = parseType(payload.type());
        LocalDate scheduledDate = parseDate(payload.scheduledDate());
        String description = payload.description() == null || payload.description().isBlank()
                ? request
                : payload.description().trim();
        String source = payload.source() == null || payload.source().isBlank()
                ? firstSource(citations)
                : payload.source().trim();
        String requestedSource = source;
        if (requestedSource != null && citations.stream()
                .noneMatch(citation -> requestedSource.equalsIgnoreCase(citation.source()))) {
            // Never let the draft advertise a manual that was not actually retrieved.
            source = firstSource(citations);
        }

        WorkOrderDraftResponse draft = new WorkOrderDraftResponse(
                equipment == null ? null : equipment.getId(),
                equipment == null ? payload.equipmentName() : equipment.getName(),
                type,
                scheduledDate,
                description.length() <= 500 ? description : description.substring(0, 500),
                source,
                citations,
                properties.getChatModel(),
                latencyMs
        );

        auditService.record(username, AiAction.DRAFT_WORK_ORDER, properties.getChatModel(),
                request, description, citations, latencyMs);
        return draft;
    }

    public AiStatusResponse status() {
        if (!properties.isEnabled()) {
            return new AiStatusResponse(false, false, properties.getChatModel(),
                    properties.getEmbeddingModel(), knowledgeBase.listManuals().size(),
                    "AI copilot is disabled (APP_AI_ENABLED=false).");
        }
        boolean available = ollamaAvailable();
        String message = available
                ? "Local Ollama model ready."
                : "Ollama is not reachable at " + ollamaBaseUrl
                        + ". Start Ollama and pull " + properties.getChatModel() + " and "
                        + properties.getEmbeddingModel() + ".";
        return new AiStatusResponse(true, available, properties.getChatModel(),
                properties.getEmbeddingModel(), knowledgeBase.listManuals().size(), message);
    }

    /**
     * Build the manual index in the background after startup so the first chat question
     * does not pay the embedding cost. If Ollama is absent the failure is logged and the
     * index is retried lazily on the next request.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void warmUpIndex() {
        if (!properties.isEnabled()) {
            return;
        }
        Thread thread = new Thread(() -> {
            try {
                knowledgeBase.ensureReady();
            } catch (RuntimeException ex) {
                log.info("AI index warm-up skipped: {}", ex.getMessage());
            }
        }, "ai-index-warm-up");
        thread.setDaemon(true);
        thread.start();
    }

    private void requireEnabled() {
        if (!properties.isEnabled()) {
            throw new AiUnavailableException(
                    "The AI copilot is disabled. Set APP_AI_ENABLED=true to enable it.");
        }
    }

    private OllamaChatOptions.Builder chatOptions(int maxTokens, double temperature) {
        OllamaChatOptions.Builder builder = OllamaChatOptions.builder();
        builder.numCtx(4096)
                .numPredict(maxTokens)
                .keepAlive(properties.getKeepAlive())
                .temperature(temperature);
        return builder;
    }

    static boolean isTrackerQuestion(String question) {
        return question != null && TRACKER_QUERY.matcher(question).find();
    }

    private String answerContext(String question, Long equipmentId) {
        if (isTrackerQuestion(question)) {
            // A question about overdue work must not see future schedules; otherwise the
            // model tends to list them under the same "overdue" heading.
            boolean includeUpcoming = question == null || !OVERDUE_QUERY.matcher(question).find();
            return businessContextService.buildContext(equipmentId, includeUpcoming);
        }
        return "TRACKER DATA: not requested. This is a manual procedure or specification question.";
    }

    private String buildAnswerPrompt(String question, String businessContext, List<Document> documents) {
        return """
                %s

                MANUAL EXCERPTS:
                %s

                QUESTION: %s
                """.formatted(businessContext, excerpts(documents), question);
    }

    private String buildDraftPrompt(String request, String businessContext, List<Document> documents) {
        return """
                %s

                MANUAL EXCERPTS:
                %s

                WORK REQUEST: %s
                """.formatted(businessContext, excerpts(documents), request);
    }

    private String excerpts(List<Document> documents) {
        StringBuilder text = new StringBuilder();
        int index = 1;
        for (Document document : documents) {
            String source = String.valueOf(document.getMetadata().getOrDefault("source", "unknown manual"));
            Object page = document.getMetadata().get("page");
            String label = page == null ? source : source + ", page " + page;
            String excerpt = document.getText() == null ? "" : document.getText().trim();
            if (excerpt.length() > 900) {
                excerpt = excerpt.substring(0, 900) + "…";
            }
            String block = "[" + index + "] " + label + "\n" + excerpt + "\n\n";
            if (text.length() + block.length() > properties.getMaxContextCharacters()) {
                break;
            }
            text.append(block);
            index++;
        }
        return text.isEmpty() ? "(no relevant manual excerpt was retrieved)" : text.toString();
    }

    private List<Citation> toCitations(List<Document> documents) {
        List<Citation> citations = new ArrayList<>();
        for (Document document : documents) {
            String source = String.valueOf(document.getMetadata().getOrDefault("source", "unknown manual"));
            Integer page = asInteger(document.getMetadata().get("page"));
            citations.add(new Citation(source, page, snippet(document.getText()), document.getScore()));
        }
        return citations;
    }

    private Integer asInteger(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private String snippet(String text) {
        if (text == null) {
            return null;
        }
        String normalized = text.replaceAll("\\s+", " ").trim();
        return normalized.length() <= 240 ? normalized : normalized.substring(0, 240) + "…";
    }

    private Equipment resolveEquipment(Long requestedId, String name) {
        if (requestedId != null) {
            return equipmentRepository.findById(requestedId)
                    .orElseThrow(() -> new ResourceNotFoundException("Equipment", requestedId));
        }
        if (name == null || name.isBlank()) {
            return null;
        }
        String wanted = name.trim().toLowerCase(Locale.ROOT);
        Equipment partial = null;
        for (Equipment equipment : equipmentRepository.findAll()) {
            String candidate = equipment.getName().toLowerCase(Locale.ROOT);
            if (candidate.equals(wanted)) {
                return equipment;
            }
            if (partial == null && (candidate.contains(wanted) || wanted.contains(candidate))) {
                partial = equipment;
            }
        }
        return partial;
    }

    private MaintenanceType parseType(String value) {
        if (value == null) {
            return MaintenanceType.CORRECTIVE;
        }
        try {
            return MaintenanceType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return MaintenanceType.CORRECTIVE;
        }
    }

    private LocalDate parseDate(String value) {
        LocalDate today = LocalDate.now();
        LocalDate fallback = today.plusDays(1);
        if (value == null) {
            return fallback;
        }
        try {
            LocalDate date = LocalDate.parse(value.trim());
            if (date.isBefore(today)) {
                return fallback;
            }
            // Keep drafts inside the review window even if the model overshoots.
            return date.isAfter(today.plusDays(14)) ? today.plusDays(7) : date;
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    private String firstSource(List<Citation> citations) {
        return citations.isEmpty() ? null : citations.get(0).source();
    }

    private AiUnavailableException unavailable(RuntimeException cause) {
        log.warn("Local Ollama request failed: {}", cause.getMessage());
        return new AiUnavailableException(
                "The local model did not respond. Check that Ollama is running and the model '"
                        + properties.getChatModel() + "' is pulled, then try again.", cause);
    }

    private boolean ollamaAvailable() {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(ollamaBaseUrl + "/api/tags"))
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build();
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            return response.statusCode() == 200;
        } catch (Exception ex) {
            return false;
        }
    }

    public record DraftPayload(
            String equipmentName,
            String type,
            String scheduledDate,
            String description,
            String source
    ) {
    }
}
