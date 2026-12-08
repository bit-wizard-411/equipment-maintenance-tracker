package com.armand.maintenancetracker.controller;

import com.armand.maintenancetracker.dto.EquipmentRequest;
import com.armand.maintenancetracker.dto.EquipmentResponse;
import com.armand.maintenancetracker.dto.PageResponse;
import com.armand.maintenancetracker.enums.EquipmentStatus;
import com.armand.maintenancetracker.service.EquipmentService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/equipment")
public class EquipmentController {

    private final EquipmentService equipmentService;

    public EquipmentController(EquipmentService equipmentService) {
        this.equipmentService = equipmentService;
    }

    @GetMapping
    public PageResponse<EquipmentResponse> list(
            @RequestParam(value = "status", required = false) EquipmentStatus status,
            @RequestParam(value = "search", required = false) String search,
            @PageableDefault(size = 20, sort = "name") Pageable pageable) {
        return equipmentService.findAll(status, search, pageable);
    }

    @GetMapping("/{id}")
    public EquipmentResponse get(@PathVariable("id") Long id) {
        return equipmentService.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EquipmentResponse create(@Valid @RequestBody EquipmentRequest request) {
        return equipmentService.create(request);
    }

    @PutMapping("/{id}")
    public EquipmentResponse update(@PathVariable("id") Long id,
                                    @Valid @RequestBody EquipmentRequest request) {
        return equipmentService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("id") Long id) {
        equipmentService.delete(id);
    }
}
