package com.armand.maintenancetracker.repository;

import com.armand.maintenancetracker.entity.MaintenanceSchedule;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MaintenanceScheduleRepository extends JpaRepository<MaintenanceSchedule, Long> {

    @Override
    @EntityGraph(attributePaths = "equipment")
    Page<MaintenanceSchedule> findAll(Pageable pageable);

    @Override
    @EntityGraph(attributePaths = "equipment")
    Optional<MaintenanceSchedule> findById(Long id);

    @EntityGraph(attributePaths = "equipment")
    Page<MaintenanceSchedule> findByEquipmentId(Long equipmentId, Pageable pageable);

    @EntityGraph(attributePaths = "equipment")
    Page<MaintenanceSchedule> findByActive(boolean active, Pageable pageable);

    @EntityGraph(attributePaths = "equipment")
    List<MaintenanceSchedule> findByActiveTrueAndNextDueDateLessThanEqual(LocalDate date);
}
