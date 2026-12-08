package com.armand.maintenancetracker;

import com.armand.maintenancetracker.dto.EquipmentRequest;
import com.armand.maintenancetracker.dto.EquipmentResponse;
import com.armand.maintenancetracker.dto.MaintenanceRecordRequest;
import com.armand.maintenancetracker.dto.MaintenanceRecordResponse;
import com.armand.maintenancetracker.dto.MaintenanceScheduleRequest;
import com.armand.maintenancetracker.dto.MaintenanceScheduleResponse;
import com.armand.maintenancetracker.dto.PageResponse;
import com.armand.maintenancetracker.dto.TechnicianRequest;
import com.armand.maintenancetracker.dto.TechnicianResponse;
import com.armand.maintenancetracker.enums.EquipmentStatus;
import com.armand.maintenancetracker.enums.MaintenanceFrequency;
import com.armand.maintenancetracker.enums.MaintenanceStatus;
import com.armand.maintenancetracker.enums.MaintenanceType;
import com.armand.maintenancetracker.service.EquipmentService;
import com.armand.maintenancetracker.service.MaintenanceRecordService;
import com.armand.maintenancetracker.service.MaintenanceScheduleService;
import com.armand.maintenancetracker.service.TechnicianService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MaintenanceFlowIntegrationTest {

    @Autowired
    private EquipmentService equipmentService;

    @Autowired
    private TechnicianService technicianService;

    @Autowired
    private MaintenanceRecordService recordService;

    @Autowired
    private MaintenanceScheduleService scheduleService;

    @Test
    void createsEquipmentTechnicianRecordAndDueSchedule() {
        EquipmentResponse equipment = equipmentService.create(new EquipmentRequest(
                "Hydraulic Press",
                "Press",
                "HP-1001",
                "Acme",
                "P-500",
                "Plant A - Bay 3",
                LocalDate.of(2023, 4, 12),
                EquipmentStatus.OPERATIONAL,
                null
        ));

        TechnicianResponse technician = technicianService.create(new TechnicianRequest(
                "Ada",
                "Lovelace",
                "ada@example.com",
                "555-0100",
                "Hydraulics",
                true
        ));

        MaintenanceRecordResponse record = recordService.create(new MaintenanceRecordRequest(
                equipment.id(),
                technician.id(),
                MaintenanceType.PREVENTIVE,
                MaintenanceStatus.SCHEDULED,
                LocalDate.now().plusDays(5),
                null,
                "Quarterly hydraulic fluid change",
                null,
                new BigDecimal("125.50")
        ));

        assertThat(record.id()).isNotNull();
        assertThat(record.equipmentId()).isEqualTo(equipment.id());
        assertThat(record.equipmentName()).isEqualTo("Hydraulic Press");
        assertThat(record.technicianName()).isEqualTo("Ada Lovelace");

        MaintenanceScheduleResponse schedule = scheduleService.create(new MaintenanceScheduleRequest(
                equipment.id(),
                MaintenanceFrequency.MONTHLY,
                LocalDate.now().minusMonths(1),
                LocalDate.now().plusDays(3),
                true,
                "Monthly inspection"
        ));

        List<MaintenanceScheduleResponse> dueSoon = scheduleService.findDue(7);
        assertThat(dueSoon)
                .extracting(MaintenanceScheduleResponse::id)
                .contains(schedule.id());

        PageResponse<MaintenanceRecordResponse> history =
                recordService.findAll(equipment.id(), null, null, PageRequest.of(0, 20));
        assertThat(history.content()).hasSize(1);
    }
}
