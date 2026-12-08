package com.armand.maintenancetracker.mapper;

import com.armand.maintenancetracker.dto.EquipmentRequest;
import com.armand.maintenancetracker.dto.EquipmentResponse;
import com.armand.maintenancetracker.entity.Equipment;

public final class EquipmentMapper {

    private EquipmentMapper() {
    }

    public static EquipmentResponse toResponse(Equipment equipment) {
        return new EquipmentResponse(
                equipment.getId(),
                equipment.getName(),
                equipment.getCategory(),
                equipment.getSerialNumber(),
                equipment.getManufacturer(),
                equipment.getModel(),
                equipment.getLocation(),
                equipment.getPurchaseDate(),
                equipment.getStatus(),
                equipment.getNotes(),
                equipment.getCreatedAt(),
                equipment.getUpdatedAt()
        );
    }

    public static void apply(Equipment equipment, EquipmentRequest request) {
        equipment.setName(request.name());
        equipment.setCategory(request.category());
        equipment.setSerialNumber(request.serialNumber());
        equipment.setManufacturer(request.manufacturer());
        equipment.setModel(request.model());
        equipment.setLocation(request.location());
        equipment.setPurchaseDate(request.purchaseDate());
        if (request.status() != null) {
            equipment.setStatus(request.status());
        }
        equipment.setNotes(request.notes());
    }
}
