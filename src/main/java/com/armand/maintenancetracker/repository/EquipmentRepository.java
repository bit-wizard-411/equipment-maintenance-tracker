package com.armand.maintenancetracker.repository;

import com.armand.maintenancetracker.entity.Equipment;
import com.armand.maintenancetracker.enums.EquipmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EquipmentRepository extends JpaRepository<Equipment, Long> {

    boolean existsBySerialNumber(String serialNumber);

    boolean existsBySerialNumberAndIdNot(String serialNumber, Long id);

    Page<Equipment> findByStatus(EquipmentStatus status, Pageable pageable);

    long countByStatus(EquipmentStatus status);

    Page<Equipment> findByNameContainingIgnoreCase(String name, Pageable pageable);
}
