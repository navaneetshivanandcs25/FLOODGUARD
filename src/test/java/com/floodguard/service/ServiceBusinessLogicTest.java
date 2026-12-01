package com.floodguard.service;

import com.floodguard.dao.DatabaseConnection;
import com.floodguard.dao.DrainageDao;
import com.floodguard.exception.BusinessRuleException;
import com.floodguard.exception.ValidationException;
import com.floodguard.model.InspectionRecord;
import com.floodguard.model.MaintenanceRecordEntity;
import com.floodguard.model.domain.Drainage;
import com.floodguard.model.domain.PrimaryDrainage;
import com.floodguard.model.enums.BlockageSeverity;
import com.floodguard.model.enums.DamageSeverity;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.DrainType;
import com.floodguard.model.enums.InspectionStatus;
import com.floodguard.model.enums.MaintenanceStatus;
import com.floodguard.model.enums.MaintenanceWorkType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests verifying Phase 4 business services, transactional inspection/maintenance
 * synchronization, overloaded search, and business rule exceptions against MySQL.
 */
class ServiceBusinessLogicTest {

    private static final String TEST_CODE = "SWD-SVC-TEST-9998";

    private static DatabaseConnection db;
    private static DrainageDao drainageDao;
    private static DrainageService drainageService;
    private static InspectionService inspectionService;
    private static MaintenanceService maintenanceService;

    @BeforeAll
    static void setUp() {
        db = new DatabaseConnection();
        drainageDao = new DrainageDao(db);
        drainageService = new DrainageService(db);
        inspectionService = new InspectionService(db);
        maintenanceService = new MaintenanceService(db);
        cleanUpTestDrain();
    }

    @AfterEach
    void tearDown() {
        cleanUpTestDrain();
    }

    private static void cleanUpTestDrain() {
        drainageDao.findByCode(TEST_CODE).ifPresent(d -> drainageDao.deleteById(d.getDrainId()));
    }

    @Test
    void testInspectionAndMaintenanceLifecycleSynchronizesDrainState() {
        Drainage drain = new PrimaryDrainage(
            TEST_CODE, "Service Test Primary Drain", 12.9716, 77.5946, 850.0, DataSourceType.SYNTHETIC_DEMO);
        long drainId = drainageService.registerDrain(drain);

        // Overloaded search finds our newly registered drain
        List<Drainage> found = drainageService.search(DrainType.PRIMARY, DrainCondition.UNINSPECTED,
            DataSourceType.SYNTHETIC_DEMO, "Service Test");
        assertEquals(1, found.size());

        // Record COMPLETED inspection -> atomically updates drain condition & last_inspection_date
        InspectionRecord insp = new InspectionRecord();
        insp.setDrainId(drainId);
        insp.setInspectorName("A. Engineer");
        insp.setInspectionDate(LocalDate.of(2026, 11, 20));
        insp.setBlockageSeverity(BlockageSeverity.HIGH);
        insp.setDamageSeverity(DamageSeverity.MODERATE);
        insp.setOverallCondition(DrainCondition.POOR);
        insp.setStatus(InspectionStatus.COMPLETED);
        insp.setDataSource(DataSourceType.SYNTHETIC_DEMO);
        long inspId = inspectionService.recordInspection(insp);
        assertTrue(inspId > 0);

        Drainage afterInsp = drainageService.getById(drainId);
        assertEquals(DrainCondition.POOR, afterInsp.getCurrentCondition());
        assertEquals(LocalDate.of(2026, 11, 20), afterInsp.getLastInspectionDate());

        // Guarded deletion blocks deleting drain with inspection history unless forceCascade=true
        assertThrows(BusinessRuleException.class, () -> drainageService.deleteDrain(drainId, false));

        // Create maintenance work order (auto-captures preCondition = POOR)
        MaintenanceRecordEntity order = new MaintenanceRecordEntity();
        order.setDrainId(drainId);
        order.setWorkType(MaintenanceWorkType.DESILTING);
        order.setStatus(MaintenanceStatus.PENDING);
        order.setScheduledDate(LocalDate.of(2026, 11, 22));
        order.setCostEstimate(new BigDecimal("25000.00"));
        order.setDataSource(DataSourceType.SYNTHETIC_DEMO);
        long maintId = maintenanceService.createWorkOrder(order);
        assertEquals(DrainCondition.POOR, order.getPreCondition());

        // Invalid completion date before scheduledDate throws ValidationException
        assertThrows(ValidationException.class, () -> maintenanceService.completeWorkOrder(
            maintId, LocalDate.of(2026, 11, 21), DrainCondition.GOOD, "Invalid date"));

        // Valid completion updates drain last_maintenance_date & current_condition -> GOOD
        maintenanceService.completeWorkOrder(
            maintId, LocalDate.of(2026, 11, 25), DrainCondition.GOOD, "Desilted & cleared");

        Drainage afterMaint = drainageService.getById(drainId);
        assertEquals(DrainCondition.GOOD, afterMaint.getCurrentCondition());
        assertEquals(LocalDate.of(2026, 11, 25), afterMaint.getLastMaintenanceDate());

        // Re-completing a COMPLETED work order throws BusinessRuleException
        assertThrows(BusinessRuleException.class, () -> maintenanceService.completeWorkOrder(
            maintId, LocalDate.of(2026, 11, 26), DrainCondition.GOOD, "Duplicate completion"));

        // Pre/post comparison confirms improvement (POOR -> GOOD)
        MaintenanceService.PrePostComparison cmp = maintenanceService.comparePrePostCondition(maintId).orElseThrow();
        assertEquals(DrainCondition.POOR, cmp.preCondition());
        assertEquals(DrainCondition.GOOD, cmp.postCondition());
        assertTrue(cmp.improved());
    }
}
