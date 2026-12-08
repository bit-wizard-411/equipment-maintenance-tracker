package com.armand.maintenancetracker.repository;

import com.armand.maintenancetracker.entity.MaintenanceRecord;
import com.armand.maintenancetracker.enums.MaintenanceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MaintenanceRecordRepository extends JpaRepository<MaintenanceRecord, Long> {

    @Override
    @EntityGraph(attributePaths = {"equipment", "technician"})
    Page<MaintenanceRecord> findAll(Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"equipment", "technician"})
    Optional<MaintenanceRecord> findById(Long id);

    @EntityGraph(attributePaths = {"equipment", "technician"})
    Page<MaintenanceRecord> findByEquipmentId(Long equipmentId, Pageable pageable);

    @EntityGraph(attributePaths = {"equipment", "technician"})
    Page<MaintenanceRecord> findByTechnicianId(Long technicianId, Pageable pageable);

    @EntityGraph(attributePaths = {"equipment", "technician"})
    Page<MaintenanceRecord> findByStatus(MaintenanceStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"equipment", "technician"})
    Page<MaintenanceRecord> findByEquipmentIdAndStatus(Long equipmentId,
                                                       MaintenanceStatus status,
                                                       Pageable pageable);

    long countByEquipmentId(Long equipmentId);
}
