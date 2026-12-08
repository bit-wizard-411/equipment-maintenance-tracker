package com.armand.maintenancetracker.mapper;

import com.armand.maintenancetracker.dto.TechnicianRequest;
import com.armand.maintenancetracker.dto.TechnicianResponse;
import com.armand.maintenancetracker.entity.Technician;

public final class TechnicianMapper {

    private TechnicianMapper() {
    }

    public static TechnicianResponse toResponse(Technician technician) {
        return new TechnicianResponse(
                technician.getId(),
                technician.getFirstName(),
                technician.getLastName(),
                technician.getEmail(),
                technician.getPhone(),
                technician.getSpecialty(),
                technician.isActive(),
                technician.getCreatedAt(),
                technician.getUpdatedAt()
        );
    }

    public static void apply(Technician technician, TechnicianRequest request) {
        technician.setFirstName(request.firstName());
        technician.setLastName(request.lastName());
        technician.setEmail(request.email());
        technician.setPhone(request.phone());
        technician.setSpecialty(request.specialty());
        if (request.active() != null) {
            technician.setActive(request.active());
        }
    }
}
