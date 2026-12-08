package com.armand.maintenancetracker.controller;

import com.armand.maintenancetracker.dto.TechnicianRequest;
import com.armand.maintenancetracker.dto.TechnicianResponse;
import com.armand.maintenancetracker.dto.PageResponse;
import com.armand.maintenancetracker.service.TechnicianService;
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
@RequestMapping("/api/technicians")
public class TechnicianController {

    private final TechnicianService technicianService;

    public TechnicianController(TechnicianService technicianService) {
        this.technicianService = technicianService;
    }

    @GetMapping
    public PageResponse<TechnicianResponse> list(
            @RequestParam(value = "active", required = false) Boolean active,
            @PageableDefault(size = 20, sort = "lastName") Pageable pageable) {
        return technicianService.findAll(active, pageable);
    }

    @GetMapping("/{id}")
    public TechnicianResponse get(@PathVariable("id") Long id) {
        return technicianService.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TechnicianResponse create(@Valid @RequestBody TechnicianRequest request) {
        return technicianService.create(request);
    }

    @PutMapping("/{id}")
    public TechnicianResponse update(@PathVariable("id") Long id,
                                     @Valid @RequestBody TechnicianRequest request) {
        return technicianService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("id") Long id) {
        technicianService.delete(id);
    }
}
