package com.armand.maintenancetracker.service;

import com.armand.maintenancetracker.dto.MaintenanceRecordRequest;
import com.armand.maintenancetracker.dto.MaintenanceRecordResponse;
import com.armand.maintenancetracker.dto.PageResponse;
import com.armand.maintenancetracker.entity.Equipment;
import com.armand.maintenancetracker.entity.MaintenanceRecord;
import com.armand.maintenancetracker.entity.Technician;
import com.armand.maintenancetracker.enums.MaintenanceStatus;
import com.armand.maintenancetracker.exception.ResourceNotFoundException;
import com.armand.maintenancetracker.mapper.MaintenanceRecordMapper;
import com.armand.maintenancetracker.repository.EquipmentRepository;
import com.armand.maintenancetracker.repository.MaintenanceRecordRepository;
import com.armand.maintenancetracker.repository.TechnicianRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MaintenanceRecordService {

    private final MaintenanceRecordRepository recordRepository;
    private final EquipmentRepository equipmentRepository;
    private final TechnicianRepository technicianRepository;

    public MaintenanceRecordService(MaintenanceRecordRepository recordRepository,
                                    EquipmentRepository equipmentRepository,
                                    TechnicianRepository technicianRepository) {
        this.recordRepository = recordRepository;
        this.equipmentRepository = equipmentRepository;
        this.technicianRepository = technicianRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<MaintenanceRecordResponse> findAll(Long equipmentId,
                                                           Long technicianId,
                                                           MaintenanceStatus status,
                                                           Pageable pageable) {
        Page<MaintenanceRecord> page;
        if (equipmentId != null && status != null) {
            page = recordRepository.findByEquipmentIdAndStatus(equipmentId, status, pageable);
        } else if (equipmentId != null) {
            page = recordRepository.findByEquipmentId(equipmentId, pageable);
        } else if (technicianId != null) {
            page = recordRepository.findByTechnicianId(technicianId, pageable);
        } else if (status != null) {
            page = recordRepository.findByStatus(status, pageable);
        } else {
            page = recordRepository.findAll(pageable);
        }
        return PageResponse.from(page.map(MaintenanceRecordMapper::toResponse));
    }

    @Transactional(readOnly = true)
    public MaintenanceRecordResponse findById(Long id) {
        return MaintenanceRecordMapper.toResponse(getRecord(id));
    }

    @Transactional
    public MaintenanceRecordResponse create(MaintenanceRecordRequest request) {
        MaintenanceRecord record = new MaintenanceRecord();
        apply(record, request);
        return MaintenanceRecordMapper.toResponse(recordRepository.save(record));
    }

    @Transactional
    public MaintenanceRecordResponse update(Long id, MaintenanceRecordRequest request) {
        MaintenanceRecord record = getRecord(id);
        apply(record, request);
        return MaintenanceRecordMapper.toResponse(recordRepository.save(record));
    }

    @Transactional
    public void delete(Long id) {
        recordRepository.delete(getRecord(id));
    }

    private void apply(MaintenanceRecord record, MaintenanceRecordRequest request) {
        Equipment equipment = equipmentRepository.findById(request.equipmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Equipment", request.equipmentId()));
        record.setEquipment(equipment);

        if (request.technicianId() != null) {
            Technician technician = technicianRepository.findById(request.technicianId())
                    .orElseThrow(() -> new ResourceNotFoundException("Technician", request.technicianId()));
            record.setTechnician(technician);
        } else {
            record.setTechnician(null);
        }

        record.setType(request.type());
        if (request.status() != null) {
            record.setStatus(request.status());
        }
        record.setScheduledDate(request.scheduledDate());
        record.setCompletedDate(request.completedDate());
        record.setDescription(request.description());
        record.setWorkPerformed(request.workPerformed());
        record.setCost(request.cost());
    }

    private MaintenanceRecord getRecord(Long id) {
        return recordRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Maintenance record", id));
    }
}
