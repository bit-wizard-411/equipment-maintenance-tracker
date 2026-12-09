package com.armand.maintenancetracker.service;

import com.armand.maintenancetracker.entity.Equipment;
import com.armand.maintenancetracker.entity.MaintenanceRecord;
import com.armand.maintenancetracker.entity.MaintenanceSchedule;
import com.armand.maintenancetracker.enums.EquipmentStatus;
import com.armand.maintenancetracker.exception.ResourceNotFoundException;
import com.armand.maintenancetracker.repository.EquipmentRepository;
import com.armand.maintenancetracker.repository.MaintenanceRecordRepository;
import com.armand.maintenancetracker.repository.MaintenanceScheduleRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Renders a compact snapshot of live tracker data for the copilot prompt so answers
 * can reference equipment, schedules, and recent work orders.
 *
 * The snapshot is deliberately small: local CPU inference is slow, and every prompt
 * token costs time. Only the fields needed to identify an asset or a due date are kept.
 */
@Service
public class BusinessContextService {

    private static final int MAX_EQUIPMENT_LINES = 8;
    private static final int MAX_OVERDUE_LINES = 3;
    private static final int MAX_UPCOMING_LINES = 3;
    private static final int MAX_RECORD_LINES = 3;
    private static final int MAX_DESCRIPTION_CHARS = 60;

    private final EquipmentRepository equipmentRepository;
    private final MaintenanceScheduleRepository scheduleRepository;
    private final MaintenanceRecordRepository recordRepository;

    public BusinessContextService(EquipmentRepository equipmentRepository,
                                  MaintenanceScheduleRepository scheduleRepository,
                                  MaintenanceRecordRepository recordRepository) {
        this.equipmentRepository = equipmentRepository;
        this.scheduleRepository = scheduleRepository;
        this.recordRepository = recordRepository;
    }

    @Transactional(readOnly = true)
    public String buildContext(Long equipmentId) {
        return buildContext(equipmentId, true);
    }

    @Transactional(readOnly = true)
    public String buildContext(Long equipmentId, boolean includeUpcoming) {
        StringBuilder text = new StringBuilder();
        LocalDate today = LocalDate.now();

        text.append("TRACKER DATA (live, ").append(today).append(")\n");
        text.append("Equipment: ").append(equipmentRepository.count()).append(" total")
                .append(" | OPERATIONAL: ").append(equipmentRepository.countByStatus(EquipmentStatus.OPERATIONAL))
                .append(" | UNDER_MAINTENANCE: ").append(equipmentRepository.countByStatus(EquipmentStatus.UNDER_MAINTENANCE))
                .append(" | OUT_OF_SERVICE: ").append(equipmentRepository.countByStatus(EquipmentStatus.OUT_OF_SERVICE))
                .append(" | RETIRED: ").append(equipmentRepository.countByStatus(EquipmentStatus.RETIRED))
                .append('\n');

        text.append("Assets:\n");
        equipmentRepository.findAll(PageRequest.of(0, MAX_EQUIPMENT_LINES, Sort.by("name")))
                .forEach(equipment -> text.append("- #").append(equipment.getId())
                        .append(' ').append(equipment.getName())
                        .append(" — ").append(equipment.getStatus())
                        .append('\n'));

        List<MaintenanceSchedule> due = scheduleRepository
                .findByActiveTrueAndNextDueDateLessThanEqual(today.plusDays(14));
        due.sort((left, right) -> left.getNextDueDate().compareTo(right.getNextDueDate()));
        List<MaintenanceSchedule> overdue = due.stream()
                .filter(schedule -> schedule.getNextDueDate().isBefore(today))
                .toList();
        List<MaintenanceSchedule> upcoming = due.stream()
                .filter(schedule -> !schedule.getNextDueDate().isBefore(today))
                .toList();
        if (!overdue.isEmpty()) {
            text.append("OVERDUE:\n");
            overdue.stream().limit(MAX_OVERDUE_LINES).forEach(schedule -> appendSchedule(text, schedule, today));
        }
        if (includeUpcoming && !upcoming.isEmpty()) {
            text.append("Due within 14 days:\n");
            upcoming.stream().limit(MAX_UPCOMING_LINES).forEach(schedule -> appendSchedule(text, schedule, today));
        }

        List<MaintenanceRecord> recent = recordRepository
                .findAll(PageRequest.of(0, MAX_RECORD_LINES, Sort.by(Sort.Direction.DESC, "scheduledDate")))
                .getContent();
        if (!recent.isEmpty()) {
            text.append("Recent work orders (scheduled dates are not maintenance due dates):\n");
            for (MaintenanceRecord record : recent) {
                text.append("- #").append(record.getId())
                        .append(' ').append(record.getEquipment().getName())
                        .append(" | ").append(record.getType())
                        .append(" | ").append(record.getStatus())
                        .append(" | ").append(record.getScheduledDate())
                        .append(" | ").append(shorten(record.getDescription()))
                        .append('\n');
            }
        }

        if (equipmentId != null) {
            Equipment selected = equipmentRepository.findById(equipmentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Equipment", equipmentId));
            text.append("Selected equipment:\n");
            text.append("- #").append(selected.getId()).append(' ').append(selected.getName())
                    .append(" (").append(nullSafe(selected.getSerialNumber())).append(')')
                    .append(", ").append(nullSafe(selected.getManufacturer()))
                    .append(' ').append(nullSafe(selected.getModel()))
                    .append(", ").append(nullSafe(selected.getLocation()))
                    .append(", ").append(selected.getStatus())
                    .append('\n');
            if (selected.getNotes() != null && !selected.getNotes().isBlank()) {
                text.append("- Notes: ").append(shorten(selected.getNotes())).append('\n');
            }
        }

        return text.toString();
    }

    private void appendSchedule(StringBuilder text, MaintenanceSchedule schedule, LocalDate today) {
        long days = ChronoUnit.DAYS.between(today, schedule.getNextDueDate());
        String timing = days < 0
                ? "(OVERDUE by " + Math.abs(days) + " days)"
                : days == 0 ? "(due today)" : "(in " + days + " days)";
        text.append("- ").append(schedule.getEquipment().getName())
                .append(": ").append(schedule.getFrequency())
                .append(" due ").append(schedule.getNextDueDate())
                .append(' ').append(timing)
                .append('\n');
    }

    private String shorten(String value) {
        if (value == null || value.isBlank()) {
            return "no description";
        }
        String normalized = value.replaceAll("\\s+", " ").trim();
        return normalized.length() <= MAX_DESCRIPTION_CHARS
                ? normalized
                : normalized.substring(0, MAX_DESCRIPTION_CHARS) + "…";
    }

    private String nullSafe(Object value) {
        return value == null || value.toString().isBlank() ? "unknown" : value.toString();
    }
}
