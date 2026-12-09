package com.armand.maintenancetracker.repository;

import com.armand.maintenancetracker.entity.AiAuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiAuditLogRepository extends JpaRepository<AiAuditLog, Long> {

    @Override
    Page<AiAuditLog> findAll(Pageable pageable);
}
