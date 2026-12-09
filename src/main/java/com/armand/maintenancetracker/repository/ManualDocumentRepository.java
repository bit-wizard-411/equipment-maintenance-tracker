package com.armand.maintenancetracker.repository;

import com.armand.maintenancetracker.entity.ManualDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ManualDocumentRepository extends JpaRepository<ManualDocument, Long> {

    boolean existsByFilename(String filename);

    List<ManualDocument> findAllByOrderByUploadedAtDesc();
}
