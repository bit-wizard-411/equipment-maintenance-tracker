package com.armand.maintenancetracker.mapper;

import com.armand.maintenancetracker.dto.MaintenanceScheduleResponse;
import com.armand.maintenancetracker.entity.Equipment;
import com.armand.maintenancetracker.entity.MaintenanceSchedule;

public final class MaintenanceScheduleMapper {

    private MaintenanceScheduleMapper() {
    }

    public static MaintenanceScheduleResponse toResponse(MaintenanceSchedule schedule) {
        Equipment equipment = schedule.getEquipment();

        return new MaintenanceScheduleResponse(
                schedule.getId(),
                equipment != null ? equipment.getId() : null,
                equipment != null ? equipment.getName() : null,
                schedule.getFrequency(),
                schedule.getLastPerformedDate(),
                schedule.getNextDueDate(),
                schedule.isActive(),
                schedule.getNotes(),
                schedule.getCreatedAt(),
                schedule.getUpdatedAt()
        );
    }
}
