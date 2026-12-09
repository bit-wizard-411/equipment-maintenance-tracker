package com.armand.maintenancetracker.service;

import com.armand.maintenancetracker.dto.AiAuditResponse;
import com.armand.maintenancetracker.dto.Citation;
import com.armand.maintenancetracker.dto.PageResponse;
import com.armand.maintenancetracker.entity.AiAuditLog;
import com.armand.maintenancetracker.enums.AiAction;
import com.armand.maintenancetracker.repository.AiAuditLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AiAuditService {

    private static final Logger log = LoggerFactory.getLogger(AiAuditService.class);

    private final AiAuditLogRepository auditRepository;

    public AiAuditService(AiAuditLogRepository auditRepository) {
        this.auditRepository = auditRepository;
    }

    @Transactional
    public void record(String username,
                       AiAction action,
                       String model,
                       String question,
                       String answer,
                       List<Citation> citations,
                       long latencyMs) {
        try {
            AiAuditLog entry = new AiAuditLog();
            entry.setUsername(username);
            entry.setAction(action);
            entry.setModel(model);
            entry.setQuestion(truncate(question, 2000));
            entry.setAnswer(truncate(answer, 4000));
            entry.setCitations(truncate(formatCitations(citations), 1000));
            entry.setLatencyMs(latencyMs);
            auditRepository.save(entry);
        } catch (RuntimeException ex) {
            // Auditing must never break the user-facing request.
            log.warn("Could not write AI audit entry", ex);
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<AiAuditResponse> findRecent(Pageable pageable) {
        return PageResponse.from(auditRepository.findAll(pageable).map(entry -> new AiAuditResponse(
                entry.getId(),
                entry.getUsername(),
                entry.getAction(),
                entry.getModel(),
                entry.getQuestion(),
                entry.getAnswer(),
                entry.getCitations(),
                entry.getLatencyMs(),
                entry.getCreatedAt()
        )));
    }

    private String formatCitations(List<Citation> citations) {
        if (citations == null || citations.isEmpty()) {
            return "";
        }
        return citations.stream()
                .map(citation -> citation.page() == null
                        ? citation.source()
                        : citation.source() + " p." + citation.page())
                .distinct()
                .reduce((left, right) -> left + "; " + right)
                .orElse("");
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
