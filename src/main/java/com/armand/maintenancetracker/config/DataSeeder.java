package com.armand.maintenancetracker.config;

import com.armand.maintenancetracker.entity.AppUser;
import com.armand.maintenancetracker.entity.Equipment;
import com.armand.maintenancetracker.entity.MaintenanceRecord;
import com.armand.maintenancetracker.entity.MaintenanceSchedule;
import com.armand.maintenancetracker.entity.Technician;
import com.armand.maintenancetracker.enums.EquipmentStatus;
import com.armand.maintenancetracker.enums.MaintenanceFrequency;
import com.armand.maintenancetracker.enums.MaintenanceStatus;
import com.armand.maintenancetracker.enums.MaintenanceType;
import com.armand.maintenancetracker.enums.Role;
import com.armand.maintenancetracker.repository.AppUserRepository;
import com.armand.maintenancetracker.repository.EquipmentRepository;
import com.armand.maintenancetracker.repository.MaintenanceRecordRepository;
import com.armand.maintenancetracker.repository.MaintenanceScheduleRepository;
import com.armand.maintenancetracker.repository.TechnicianRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Seeds demo data on startup so the portfolio UI is not empty.
 * Toggle with APP_SEED_ENABLED=false; disabled automatically in the test profile.
 */
@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DataSeeder implements CommandLineRunner {

    private final EquipmentRepository equipmentRepository;
    private final TechnicianRepository technicianRepository;
    private final MaintenanceRecordRepository recordRepository;
    private final MaintenanceScheduleRepository scheduleRepository;
    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminPassword;
    private final String technicianPassword;

    public DataSeeder(EquipmentRepository equipmentRepository,
                      TechnicianRepository technicianRepository,
                      MaintenanceRecordRepository recordRepository,
                      MaintenanceScheduleRepository scheduleRepository,
                      AppUserRepository userRepository,
                      PasswordEncoder passwordEncoder,
                      @Value("${app.seed.admin-password}") String adminPassword,
                      @Value("${app.seed.technician-password}") String technicianPassword) {
        this.equipmentRepository = equipmentRepository;
        this.technicianRepository = technicianRepository;
        this.recordRepository = recordRepository;
        this.scheduleRepository = scheduleRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminPassword = adminPassword;
        this.technicianPassword = technicianPassword;
    }

    @Override
    @Transactional
    public void run(String... args) {
        seedUsers();
        if (equipmentRepository.count() > 0) {
            return;
        }
        seedDemoData();
    }

    private void seedUsers() {
        if (userRepository.count() > 0) {
            return;
        }
        AppUser admin = new AppUser();
        admin.setUsername("admin");
        admin.setPassword(passwordEncoder.encode(adminPassword));
        admin.setRole(Role.ADMIN);
        admin.setEnabled(true);

        AppUser technician = new AppUser();
        technician.setUsername("tech");
        technician.setPassword(passwordEncoder.encode(technicianPassword));
        technician.setRole(Role.TECHNICIAN);
        technician.setEnabled(true);

        userRepository.saveAll(List.of(admin, technician));
    }

    private void seedDemoData() {
        Technician ada = technician("Ada", "Lovelace", "ada.lovelace@example.com", "555-0101", "Hydraulics");
        Technician grace = technician("Grace", "Hopper", "grace.hopper@example.com", "555-0102", "Electrical");
        Technician nikola = technician("Nikola", "Tesla", "nikola.tesla@example.com", "555-0103", "Calibration");
        technicianRepository.saveAll(List.of(ada, grace, nikola));

        Equipment press = equipment("Hydraulic Press", "Press", "HP-1001", "Acme Industrial",
                "P-500", "Plant A - Bay 3", LocalDate.of(2021, 3, 15),
                EquipmentStatus.OPERATIONAL, "Primary forming press.");
        Equipment mill = equipment("CNC Mill", "Machining", "CM-2002", "Precision Tools",
                "VMC-850", "Plant A - Bay 1", LocalDate.of(2022, 7, 1),
                EquipmentStatus.OPERATIONAL, null);
        Equipment compressor = equipment("Air Compressor", "Utility", "AC-3003", "Atlas Copco",
                "GA-30", "Utility Room", LocalDate.of(2019, 11, 20),
                EquipmentStatus.UNDER_MAINTENANCE, "Scheduled for bearing replacement.");
        Equipment forklift = equipment("Forklift", "Logistics", "FL-4004", "Toyota",
                "8FGCU25", "Warehouse", LocalDate.of(2020, 5, 10),
                EquipmentStatus.OUT_OF_SERVICE, "Waiting on replacement battery.");
        equipmentRepository.saveAll(List.of(press, mill, compressor, forklift));

        recordRepository.saveAll(List.of(
                record(press, ada, MaintenanceType.PREVENTIVE, MaintenanceStatus.COMPLETED,
                        LocalDate.now().minusDays(40), LocalDate.now().minusDays(39),
                        "Quarterly hydraulic inspection", "Replaced fluid and filter",
                        new BigDecimal("180.00")),
                record(mill, grace, MaintenanceType.INSPECTION, MaintenanceStatus.COMPLETED,
                        LocalDate.now().minusDays(12), LocalDate.now().minusDays(12),
                        "Spindle runout check", "Within tolerance", new BigDecimal("75.00")),
                record(compressor, nikola, MaintenanceType.CORRECTIVE, MaintenanceStatus.IN_PROGRESS,
                        LocalDate.now().minusDays(2), null,
                        "Excessive vibration", "Bearing replacement underway",
                        new BigDecimal("420.00")),
                record(forklift, grace, MaintenanceType.CORRECTIVE, MaintenanceStatus.SCHEDULED,
                        LocalDate.now().plusDays(4), null,
                        "Battery not holding charge", null, null)
        ));

        scheduleRepository.saveAll(List.of(
                schedule(press, MaintenanceFrequency.MONTHLY,
                        LocalDate.now().minusDays(25), LocalDate.now().plusDays(5),
                        true, "Monthly hydraulic check"),
                schedule(mill, MaintenanceFrequency.QUARTERLY,
                        LocalDate.now().minusDays(70), LocalDate.now().plusDays(20),
                        true, "Quarterly calibration"),
                schedule(compressor, MaintenanceFrequency.ANNUALLY,
                        LocalDate.now().minusYears(1).minusDays(3), LocalDate.now().minusDays(3),
                        true, "Annual overhaul (overdue)"),
                schedule(forklift, MaintenanceFrequency.SEMI_ANNUALLY,
                        LocalDate.now().minusMonths(4), LocalDate.now().plusMonths(2),
                        true, "Inspect charging system")
        ));
    }

    private Technician technician(String firstName, String lastName, String email,
                                  String phone, String specialty) {
        Technician technician = new Technician();
        technician.setFirstName(firstName);
        technician.setLastName(lastName);
        technician.setEmail(email);
        technician.setPhone(phone);
        technician.setSpecialty(specialty);
        technician.setActive(true);
        return technician;
    }

    private Equipment equipment(String name, String category, String serialNumber, String manufacturer,
                                String model, String location, LocalDate purchaseDate,
                                EquipmentStatus status, String notes) {
        Equipment equipment = new Equipment();
        equipment.setName(name);
        equipment.setCategory(category);
        equipment.setSerialNumber(serialNumber);
        equipment.setManufacturer(manufacturer);
        equipment.setModel(model);
        equipment.setLocation(location);
        equipment.setPurchaseDate(purchaseDate);
        equipment.setStatus(status);
        equipment.setNotes(notes);
        return equipment;
    }

    private MaintenanceRecord record(Equipment equipment, Technician technician, MaintenanceType type,
                                     MaintenanceStatus status, LocalDate scheduledDate,
                                     LocalDate completedDate, String description,
                                     String workPerformed, BigDecimal cost) {
        MaintenanceRecord record = new MaintenanceRecord();
        record.setEquipment(equipment);
        record.setTechnician(technician);
        record.setType(type);
        record.setStatus(status);
        record.setScheduledDate(scheduledDate);
        record.setCompletedDate(completedDate);
        record.setDescription(description);
        record.setWorkPerformed(workPerformed);
        record.setCost(cost);
        return record;
    }

    private MaintenanceSchedule schedule(Equipment equipment, MaintenanceFrequency frequency,
                                         LocalDate lastPerformedDate, LocalDate nextDueDate,
                                         boolean active, String notes) {
        MaintenanceSchedule schedule = new MaintenanceSchedule();
        schedule.setEquipment(equipment);
        schedule.setFrequency(frequency);
        schedule.setLastPerformedDate(lastPerformedDate);
        schedule.setNextDueDate(nextDueDate);
        schedule.setActive(active);
        schedule.setNotes(notes);
        return schedule;
    }
}
