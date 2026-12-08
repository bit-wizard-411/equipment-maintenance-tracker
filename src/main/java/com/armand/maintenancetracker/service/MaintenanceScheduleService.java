package com.armand.maintenancetracker.service;

import com.armand.maintenancetracker.dto.MaintenanceScheduleRequest;
import com.armand.maintenancetracker.dto.MaintenanceScheduleResponse;
import com.armand.maintenancetracker.dto.PageResponse;
import com.armand.maintenancetracker.entity.Equipment;
import com.armand.maintenancetracker.entity.MaintenanceSchedule;
import com.armand.maintenancetracker.exception.ResourceNotFoundException;
import com.armand.maintenancetracker.mapper.MaintenanceScheduleMapper;
import com.armand.maintenancetracker.repository.EquipmentRepository;
import com.armand.maintenancetracker.repository.MaintenanceScheduleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class MaintenanceScheduleService {

    private final MaintenanceScheduleRepository scheduleRepository;
    private final EquipmentRepository equipmentRepository;

    public MaintenanceScheduleService(MaintenanceScheduleRepository scheduleRepository,
                                      EquipmentRepository equipmentRepository) {
        this.scheduleRepository = scheduleRepository;
        this.equipmentRepository = equipmentRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<MaintenanceScheduleResponse> findAll(Boolean active, Long equipmentId, Pageable pageable) {
        Page<MaintenanceSchedule> page;
        if (equipmentId != null) {
            page = scheduleRepository.findByEquipmentId(equipmentId, pageable);
        } else if (active != null) {
            page = scheduleRepository.findByActive(active, pageable);
        } else {
            page = scheduleRepository.findAll(pageable);
        }
        return PageResponse.from(page.map(MaintenanceScheduleMapper::toResponse));
    }

    @Transactional(readOnly = true)
    public List<MaintenanceScheduleResponse> findDue(int withinDays) {
        LocalDate until = LocalDate.now().plusDays(Math.max(withinDays, 0));
        return scheduleRepository.findByActiveTrueAndNextDueDateLessThanEqual(until)
                .stream()
                .map(MaintenanceScheduleMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public MaintenanceScheduleResponse findById(Long id) {
        return MaintenanceScheduleMapper.toResponse(getSchedule(id));
    }

    @Transactional
    public MaintenanceScheduleResponse create(MaintenanceScheduleRequest request) {
        MaintenanceSchedule schedule = new MaintenanceSchedule();
        apply(schedule, request);
        return MaintenanceScheduleMapper.toResponse(scheduleRepository.save(schedule));
    }

    @Transactional
    public MaintenanceScheduleResponse update(Long id, MaintenanceScheduleRequest request) {
        MaintenanceSchedule schedule = getSchedule(id);
        apply(schedule, request);
        return MaintenanceScheduleMapper.toResponse(scheduleRepository.save(schedule));
    }

    @Transactional
    public void delete(Long id) {
        scheduleRepository.delete(getSchedule(id));
    }

    private void apply(MaintenanceSchedule schedule, MaintenanceScheduleRequest request) {
        Equipment equipment = equipmentRepository.findById(request.equipmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Equipment", request.equipmentId()));
        schedule.setEquipment(equipment);
        schedule.setFrequency(request.frequency());
        schedule.setLastPerformedDate(request.lastPerformedDate());
        schedule.setNextDueDate(request.nextDueDate());
        if (request.active() != null) {
            schedule.setActive(request.active());
        }
        schedule.setNotes(request.notes());
    }

    private MaintenanceSchedule getSchedule(Long id) {
        return scheduleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Maintenance schedule", id));
    }
}
