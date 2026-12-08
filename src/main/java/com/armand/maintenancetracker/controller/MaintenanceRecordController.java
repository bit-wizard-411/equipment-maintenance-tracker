package com.armand.maintenancetracker.controller;

import com.armand.maintenancetracker.dto.MaintenanceRecordRequest;
import com.armand.maintenancetracker.dto.MaintenanceRecordResponse;
import com.armand.maintenancetracker.dto.PageResponse;
import com.armand.maintenancetracker.enums.MaintenanceStatus;
import com.armand.maintenancetracker.service.MaintenanceRecordService;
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
@RequestMapping("/api/maintenance-records")
public class MaintenanceRecordController {

    private final MaintenanceRecordService recordService;

    public MaintenanceRecordController(MaintenanceRecordService recordService) {
        this.recordService = recordService;
    }

    @GetMapping
    public PageResponse<MaintenanceRecordResponse> list(
            @RequestParam(value = "equipmentId", required = false) Long equipmentId,
            @RequestParam(value = "technicianId", required = false) Long technicianId,
            @RequestParam(value = "status", required = false) MaintenanceStatus status,
            @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return recordService.findAll(equipmentId, technicianId, status, pageable);
    }

    @GetMapping("/{id}")
    public MaintenanceRecordResponse get(@PathVariable("id") Long id) {
        return recordService.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MaintenanceRecordResponse create(@Valid @RequestBody MaintenanceRecordRequest request) {
        return recordService.create(request);
    }

    @PutMapping("/{id}")
    public MaintenanceRecordResponse update(@PathVariable("id") Long id,
                                            @Valid @RequestBody MaintenanceRecordRequest request) {
        return recordService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("id") Long id) {
        recordService.delete(id);
    }
}
