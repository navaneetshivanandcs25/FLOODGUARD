package com.floodguard.qa;

import com.floodguard.dao.DatabaseConnection;
import com.floodguard.dao.DrainageDao;
import com.floodguard.exception.BusinessRuleException;
import com.floodguard.exception.EntityNotFoundException;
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
import com.floodguard.model.enums.PriorityCategory;
import com.floodguard.model.risk.RiskBreakdown;
import com.floodguard.service.DrainageService;
import com.floodguard.service.FloodIncidentService;
import com.floodguard.service.InspectionService;
import com.floodguard.service.MaintenanceService;
import com.floodguard.service.PriorityRankingService;
import com.floodguard.util.CsvUtils;
import com.floodguard.util.PdfReportExporter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 8 QA suite verifying service state-transition guards, relational deletion checks,
 * CSV/PDF edge cases, bounded PriorityQueue boundary behavior, and live dataset sanity.
 */
class QualityAssuranceEdgeCaseTest {

    private static final String QA_DRAIN_CODE = "SWD-QA-TEST-9997";

    private static DatabaseConnection db;
    private static DrainageDao drainageDao;
    private static DrainageService drainageService;
    private static FloodIncidentService floodService;
    private static InspectionService inspectionService;
    private static MaintenanceService maintenanceService;
    private static PriorityRankingService rankingService;

    @BeforeAll
    static void setUp() {
        db = new DatabaseConnection();
        drainageDao = new DrainageDao(db);
        drainageService = new DrainageService(db);
        floodService = new FloodIncidentService(db);
        inspectionService = new InspectionService(db);
        maintenanceService = new MaintenanceService(db);
        rankingService = new PriorityRankingService(db);
        cleanUpQaDrain();
    }

    @AfterEach
    void tearDown() {
        cleanUpQaDrain();
    }

    private static void cleanUpQaDrain() {
        drainageDao.findByCode(QA_DRAIN_CODE).ifPresent(d -> drainageDao.deleteById(d.getDrainId()));
    }

    private static PrimaryDrainage createValidQaDrain() {
        return new PrimaryDrainage(
            QA_DRAIN_CODE,
            "QA Verification Drain Segment",
            12.9716,
            77.5946,
            185.0,
            DataSourceType.SYNTHETIC_DEMO
        );
    }

    @Test
    void testMaintenanceStateTransitionGuardsAndPrePostEdgeCases() {
        long drainId = drainageService.registerDrain(createValidQaDrain());
        LocalDate schedDate = LocalDate.now().minusDays(2);

        MaintenanceRecordEntity order = new MaintenanceRecordEntity();
        order.setDrainId(drainId);
        order.setWorkType(MaintenanceWorkType.DESILTING);
        order.setStatus(MaintenanceStatus.PENDING);
        order.setScheduledDate(schedDate);
        order.setPreCondition(DrainCondition.POOR);
        order.setCostEstimate(new BigDecimal("12500.00"));
        order.setAssignedTeam("QA Crew A");
        order.setDataSource(DataSourceType.SYNTHETIC_DEMO);
        long orderId = maintenanceService.createWorkOrder(order);

        // Cannot jump directly to COMPLETED via updateStatus
        assertThrows(BusinessRuleException.class,
            () -> maintenanceService.updateStatus(orderId, MaintenanceStatus.COMPLETED));

        // Complete validation guards
        assertThrows(ValidationException.class,
            () -> maintenanceService.completeWorkOrder(orderId, null, DrainCondition.GOOD, "Missing date"));
        assertThrows(ValidationException.class,
            () -> maintenanceService.completeWorkOrder(orderId, schedDate.minusDays(1), DrainCondition.GOOD, "Before sched"));
        assertThrows(ValidationException.class,
            () -> maintenanceService.completeWorkOrder(orderId, LocalDate.now(), DrainCondition.UNINSPECTED, "Bad state"));

        // Valid completion works and locks status
        maintenanceService.completeWorkOrder(orderId, LocalDate.now(), DrainCondition.GOOD, "Cleared");
        assertThrows(BusinessRuleException.class,
            () -> maintenanceService.completeWorkOrder(orderId, LocalDate.now(), DrainCondition.FAIR, "Double complete"));
        assertThrows(BusinessRuleException.class,
            () -> maintenanceService.updateStatus(orderId, MaintenanceStatus.IN_PROGRESS));

        var comp = maintenanceService.comparePrePostCondition(orderId);
        assertTrue(comp.isPresent());
        assertTrue(comp.get().improved(), "POOR -> GOOD must count as improved");
    }

    @Test
    void testDrainageAndInspectionGuardrailsAndOverloadedSearch() {
        long drainId = drainageService.registerDrain(createValidQaDrain());

        // Duplicate code rejected on register and on update to another drain's code
        assertThrows(BusinessRuleException.class, () -> drainageService.registerDrain(createValidQaDrain()));
        Drainage renameDup = createValidQaDrain();
        renameDup.setId(drainId);
        renameDup.setDrainCode("SWD-PRI-0001");
        assertThrows(BusinessRuleException.class, () -> drainageService.updateDrain(renameDup));

        // Missing drain rejected
        assertThrows(EntityNotFoundException.class, () -> drainageService.getById(-999L));

        // Future inspection date rejected
        InspectionRecord futureInsp = new InspectionRecord();
        futureInsp.setDrainId(drainId);
        futureInsp.setInspectorName("QA Inspector");
        futureInsp.setInspectionDate(LocalDate.now().plusDays(1));
        futureInsp.setBlockageSeverity(BlockageSeverity.LOW);
        futureInsp.setDamageSeverity(DamageSeverity.NONE);
        futureInsp.setOverallCondition(DrainCondition.FAIR);
        futureInsp.setStatus(InspectionStatus.COMPLETED);
        futureInsp.setDataSource(DataSourceType.SYNTHETIC_DEMO);
        assertThrows(ValidationException.class, () -> inspectionService.recordInspection(futureInsp));

        // Non-positive drain ID rejected by validation; positive nonexistent drain ID rejected cleanly
        InspectionRecord missingDrainInsp = new InspectionRecord();
        missingDrainInsp.setDrainId(-999L);
        missingDrainInsp.setInspectorName("QA Inspector");
        missingDrainInsp.setInspectionDate(LocalDate.now());
        missingDrainInsp.setBlockageSeverity(BlockageSeverity.LOW);
        missingDrainInsp.setDamageSeverity(DamageSeverity.NONE);
        missingDrainInsp.setOverallCondition(DrainCondition.FAIR);
        missingDrainInsp.setStatus(InspectionStatus.COMPLETED);
        missingDrainInsp.setDataSource(DataSourceType.SYNTHETIC_DEMO);
        assertThrows(ValidationException.class, () -> inspectionService.recordInspection(missingDrainInsp));

        missingDrainInsp.setDrainId(999_999_999L);
        assertThrows(EntityNotFoundException.class, () -> inspectionService.recordInspection(missingDrainInsp));

        // Valid inspection creates dependency blocking non-cascade delete
        futureInsp.setInspectionDate(LocalDate.now());
        inspectionService.recordInspection(futureInsp);
        assertThrows(BusinessRuleException.class, () -> drainageService.deleteDrain(drainId, false));
        assertTrue(drainageService.deleteDrain(drainId, true));

        // Overloaded search consistency on live Bengaluru dataset
        List<Drainage> secMatch = drainageService.search("SWD-SEC-0550");
        assertEquals(1, secMatch.size());
        assertEquals(DrainType.SECONDARY, secMatch.get(0).getDrainType());
        assertFalse(floodService.search(null, "East", null).isEmpty());
        assertFalse(drainageService.search(DrainType.PRIMARY, null, DataSourceType.PUBLIC_DATASET, null).isEmpty());
    }

    @Test
    void testCsvAndPdfEdgeCasesIncludingBomQuotesAndEmptyRows(@TempDir Path tempDir) throws IOException {
        Path bomCsv = tempDir.resolve("bom_quotes.csv");
        String content = "\uFEFFcol1,col2,col3\n\"Bengaluru, East\",\"Quoted \"\"Drain\"\"\",";
        Files.writeString(bomCsv, content, StandardCharsets.UTF_8);

        List<List<String>> parsed = CsvUtils.readAll(bomCsv);
        assertEquals(2, parsed.size());
        assertEquals("col1", parsed.get(0).get(0), "UTF-8 BOM must be stripped cleanly");
        assertEquals("Bengaluru, East", parsed.get(1).get(0));
        assertEquals("Quoted \"Drain\"", parsed.get(1).get(1));
        assertEquals("", parsed.get(1).get(2));

        // Empty row list & null values must still produce a valid %PDF- file
        Path emptyPdf = tempDir.resolve("empty_table.pdf");
        PdfReportExporter.writeTableReport(emptyPdf, "QA Empty Table", "No rows test",
            List.of("Col A", "Col B"), List.of());
        assertTrue(Files.exists(emptyPdf));
        assertTrue(Files.size(emptyPdf) > 500);
        String header = new String(Files.readAllBytes(emptyPdf), 0, 5, StandardCharsets.US_ASCII);
        assertEquals("%PDF-", header);
    }

    @Test
    void testPriorityQueueTopKEdgeCases() {
        assertTrue(rankingService.topKWithPriorityQueue(List.of(), 5).isEmpty());
        assertTrue(rankingService.topKWithPriorityQueue(null, 5).isEmpty());

        RiskBreakdown sampleA = new RiskBreakdown(
            1L, "D-1", 40, 50, 60, 40, 50, 12, 12.5, 12, 6, 5, 47.5,
            PriorityCategory.MODERATE, false, false, false, 1, "A");
        RiskBreakdown sampleB = new RiskBreakdown(
            2L, "D-2", 80, 70, 60, 50, 50, 24, 17.5, 12, 7.5, 5, 66.0,
            PriorityCategory.HIGH, false, false, false, 4, "B");
        RiskBreakdown sampleC = new RiskBreakdown(
            3L, "D-3", 80, 70, 60, 50, 50, 24, 17.5, 12, 7.5, 5, 66.0,
            PriorityCategory.HIGH, false, false, false, 4, "C");

        assertTrue(rankingService.topKWithPriorityQueue(List.of(sampleA, sampleB), 0).isEmpty());
        List<RiskBreakdown> allWhenKLarger = rankingService.topKWithPriorityQueue(
            List.of(sampleA, sampleC, sampleB), 10);
        assertEquals(3, allWhenKLarger.size());
        assertEquals("D-2", allWhenKLarger.get(0).drainCode(), "Tie on DPS must break cleanly by lower drainId");
        assertEquals("D-3", allWhenKLarger.get(1).drainCode());
        assertEquals("D-1", allWhenKLarger.get(2).drainCode());
    }
}
