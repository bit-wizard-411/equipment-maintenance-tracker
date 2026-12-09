package com.armand.maintenancetracker.controller;

import com.armand.maintenancetracker.config.AiProperties;
import com.armand.maintenancetracker.dto.AiAuditResponse;
import com.armand.maintenancetracker.dto.AiStatusResponse;
import com.armand.maintenancetracker.dto.AskRequest;
import com.armand.maintenancetracker.dto.AskResponse;
import com.armand.maintenancetracker.dto.ManualResponse;
import com.armand.maintenancetracker.dto.PageResponse;
import com.armand.maintenancetracker.dto.WorkOrderDraftRequest;
import com.armand.maintenancetracker.dto.WorkOrderDraftResponse;
import com.armand.maintenancetracker.entity.ManualDocument;
import com.armand.maintenancetracker.enums.AiAction;
import com.armand.maintenancetracker.service.AiAuditService;
import com.armand.maintenancetracker.service.CopilotService;
import com.armand.maintenancetracker.service.ManualKnowledgeBase;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final CopilotService copilotService;
    private final ManualKnowledgeBase knowledgeBase;
    private final AiAuditService auditService;
    private final AiProperties properties;

    public AiController(CopilotService copilotService,
                        ManualKnowledgeBase knowledgeBase,
                        AiAuditService auditService,
                        AiProperties properties) {
        this.copilotService = copilotService;
        this.knowledgeBase = knowledgeBase;
        this.auditService = auditService;
        this.properties = properties;
    }

    @GetMapping("/status")
    public AiStatusResponse status() {
        return copilotService.status();
    }

    @PostMapping("/ask")
    public AskResponse ask(@Valid @RequestBody AskRequest request, Authentication authentication) {
        return copilotService.ask(request.question(), request.equipmentId(), authentication.getName());
    }

    @PostMapping("/draft-work-order")
    public WorkOrderDraftResponse draftWorkOrder(@Valid @RequestBody WorkOrderDraftRequest request,
                                                 Authentication authentication) {
        return copilotService.draftWorkOrder(request.request(), request.equipmentId(), authentication.getName());
    }

    @GetMapping("/manuals")
    public List<ManualResponse> manuals() {
        return knowledgeBase.listManuals().stream()
                .map(this::toResponse)
                .toList();
    }

    @PostMapping("/manuals")
    @ResponseStatus(HttpStatus.CREATED)
    public ManualResponse upload(@RequestParam("file") MultipartFile file,
                                 @RequestParam(value = "title", required = false) String title,
                                 Authentication authentication) {
        long started = System.nanoTime();
        ManualDocument manual = knowledgeBase.ingest(file, title, authentication.getName());
        long latencyMs = (System.nanoTime() - started) / 1_000_000;
        auditService.record(authentication.getName(), AiAction.INGEST_MANUAL,
                properties.getEmbeddingModel(), "Index manual: " + manual.getTitle(),
                "Indexed " + manual.getChunkCount() + " chunks from " + manual.getFilename(),
                List.of(), latencyMs);
        return toResponse(manual);
    }

    @GetMapping("/audit")
    public PageResponse<AiAuditResponse> audit(
            @PageableDefault(size = 25, sort = "createdAt") Pageable pageable) {
        return auditService.findRecent(pageable);
    }

    private ManualResponse toResponse(ManualDocument manual) {
        return new ManualResponse(
                manual.getId(),
                manual.getTitle(),
                manual.getFilename(),
                manual.getChunkCount(),
                manual.getUploadedBy(),
                manual.getUploadedAt()
        );
    }
}
