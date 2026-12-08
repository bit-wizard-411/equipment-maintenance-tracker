package com.armand.maintenancetracker.controller;

import com.armand.maintenancetracker.dto.MaintenanceScheduleRequest;
import com.armand.maintenancetracker.dto.MaintenanceScheduleResponse;
import com.armand.maintenancetracker.dto.PageResponse;
import com.armand.maintenancetracker.service.MaintenanceScheduleService;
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

import java.util.List;

@RestController
@RequestMapping("/api/maintenance-schedules")
public class MaintenanceScheduleController {

    private final MaintenanceScheduleService scheduleService;

    public MaintenanceScheduleController(MaintenanceScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @GetMapping
    public PageResponse<MaintenanceScheduleResponse> list(
            @RequestParam(value = "active", required = false) Boolean active,
            @RequestParam(value = "equipmentId", required = false) Long equipmentId,
            @PageableDefault(size = 20, sort = "nextDueDate") Pageable pageable) {
        return scheduleService.findAll(active, equipmentId, pageable);
    }

    @GetMapping("/due")
    public List<MaintenanceScheduleResponse> due(
            @RequestParam(value = "withinDays", defaultValue = "0") int withinDays) {
        return scheduleService.findDue(withinDays);
    }

    @GetMapping("/{id}")
    public MaintenanceScheduleResponse get(@PathVariable("id") Long id) {
        return scheduleService.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MaintenanceScheduleResponse create(@Valid @RequestBody MaintenanceScheduleRequest request) {
        return scheduleService.create(request);
    }

    @PutMapping("/{id}")
    public MaintenanceScheduleResponse update(@PathVariable("id") Long id,
                                              @Valid @RequestBody MaintenanceScheduleRequest request) {
        return scheduleService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("id") Long id) {
        scheduleService.delete(id);
    }
}
