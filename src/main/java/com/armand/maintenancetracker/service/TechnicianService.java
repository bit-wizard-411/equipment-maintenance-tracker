package com.armand.maintenancetracker.service;

import com.armand.maintenancetracker.dto.TechnicianRequest;
import com.armand.maintenancetracker.dto.TechnicianResponse;
import com.armand.maintenancetracker.dto.PageResponse;
import com.armand.maintenancetracker.entity.Technician;
import com.armand.maintenancetracker.exception.DuplicateResourceException;
import com.armand.maintenancetracker.exception.ResourceNotFoundException;
import com.armand.maintenancetracker.mapper.TechnicianMapper;
import com.armand.maintenancetracker.repository.TechnicianRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TechnicianService {

    private final TechnicianRepository technicianRepository;

    public TechnicianService(TechnicianRepository technicianRepository) {
        this.technicianRepository = technicianRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<TechnicianResponse> findAll(Boolean active, Pageable pageable) {
        Page<Technician> page = active != null
                ? technicianRepository.findByActive(active, pageable)
                : technicianRepository.findAll(pageable);
        return PageResponse.from(page.map(TechnicianMapper::toResponse));
    }

    @Transactional(readOnly = true)
    public TechnicianResponse findById(Long id) {
        return TechnicianMapper.toResponse(getTechnician(id));
    }

    @Transactional
    public TechnicianResponse create(TechnicianRequest request) {
        if (technicianRepository.existsByEmail(request.email())) {
            throw new DuplicateResourceException(
                    "Technician with email '" + request.email() + "' already exists");
        }
        Technician technician = new Technician();
        TechnicianMapper.apply(technician, request);
        return TechnicianMapper.toResponse(technicianRepository.save(technician));
    }

    @Transactional
    public TechnicianResponse update(Long id, TechnicianRequest request) {
        Technician technician = getTechnician(id);
        if (technicianRepository.existsByEmailAndIdNot(request.email(), id)) {
            throw new DuplicateResourceException(
                    "Technician with email '" + request.email() + "' already exists");
        }
        TechnicianMapper.apply(technician, request);
        return TechnicianMapper.toResponse(technicianRepository.save(technician));
    }

    @Transactional
    public void delete(Long id) {
        technicianRepository.delete(getTechnician(id));
    }

    private Technician getTechnician(Long id) {
        return technicianRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Technician", id));
    }
}
