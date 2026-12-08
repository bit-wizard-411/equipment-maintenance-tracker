package com.armand.maintenancetracker.mapper;

import com.armand.maintenancetracker.dto.MaintenanceRecordResponse;
import com.armand.maintenancetracker.entity.Equipment;
import com.armand.maintenancetracker.entity.MaintenanceRecord;
import com.armand.maintenancetracker.entity.Technician;

public final class MaintenanceRecordMapper {

    private MaintenanceRecordMapper() {
    }

    public static MaintenanceRecordResponse toResponse(MaintenanceRecord record) {
        Equipment equipment = record.getEquipment();
        Technician technician = record.getTechnician();

        return new MaintenanceRecordResponse(
                record.getId(),
                equipment != null ? equipment.getId() : null,
                equipment != null ? equipment.getName() : null,
                technician != null ? technician.getId() : null,
                technician != null ? technician.getFullName() : null,
                record.getType(),
                record.getStatus(),
                record.getScheduledDate(),
                record.getCompletedDate(),
                record.getDescription(),
                record.getWorkPerformed(),
                record.getCost(),
                record.getCreatedAt(),
                record.getUpdatedAt()
        );
    }
}
