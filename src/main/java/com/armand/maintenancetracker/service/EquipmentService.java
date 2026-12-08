package com.armand.maintenancetracker.service;

import com.armand.maintenancetracker.dto.EquipmentRequest;
import com.armand.maintenancetracker.dto.EquipmentResponse;
import com.armand.maintenancetracker.dto.PageResponse;
import com.armand.maintenancetracker.entity.Equipment;
import com.armand.maintenancetracker.enums.EquipmentStatus;
import com.armand.maintenancetracker.exception.DuplicateResourceException;
import com.armand.maintenancetracker.exception.ResourceNotFoundException;
import com.armand.maintenancetracker.mapper.EquipmentMapper;
import com.armand.maintenancetracker.repository.EquipmentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EquipmentService {

    private final EquipmentRepository equipmentRepository;

    public EquipmentService(EquipmentRepository equipmentRepository) {
        this.equipmentRepository = equipmentRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<EquipmentResponse> findAll(EquipmentStatus status, String search, Pageable pageable) {
        Page<Equipment> page;
        if (status != null) {
            page = equipmentRepository.findByStatus(status, pageable);
        } else if (search != null && !search.isBlank()) {
            page = equipmentRepository.findByNameContainingIgnoreCase(search.trim(), pageable);
        } else {
            page = equipmentRepository.findAll(pageable);
        }
        return PageResponse.from(page.map(EquipmentMapper::toResponse));
    }

    @Transactional(readOnly = true)
    public EquipmentResponse findById(Long id) {
        return EquipmentMapper.toResponse(getEquipment(id));
    }

    @Transactional
    public EquipmentResponse create(EquipmentRequest request) {
        if (equipmentRepository.existsBySerialNumber(request.serialNumber())) {
            throw new DuplicateResourceException(
                    "Equipment with serial number '" + request.serialNumber() + "' already exists");
        }
        Equipment equipment = new Equipment();
        EquipmentMapper.apply(equipment, request);
        return EquipmentMapper.toResponse(equipmentRepository.save(equipment));
    }

    @Transactional
    public EquipmentResponse update(Long id, EquipmentRequest request) {
        Equipment equipment = getEquipment(id);
        if (equipmentRepository.existsBySerialNumberAndIdNot(request.serialNumber(), id)) {
            throw new DuplicateResourceException(
                    "Equipment with serial number '" + request.serialNumber() + "' already exists");
        }
        EquipmentMapper.apply(equipment, request);
        return EquipmentMapper.toResponse(equipmentRepository.save(equipment));
    }

    @Transactional
    public void delete(Long id) {
        equipmentRepository.delete(getEquipment(id));
    }

    private Equipment getEquipment(Long id) {
        return equipmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Equipment", id));
    }
}
