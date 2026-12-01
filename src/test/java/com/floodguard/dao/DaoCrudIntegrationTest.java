package com.floodguard.dao;

import com.floodguard.exception.DatabaseException;
import com.floodguard.model.DrainageRecord;
import com.floodguard.model.FloodIncidentRecord;
import com.floodguard.model.ImportLogRecord;
import com.floodguard.model.InspectionRecord;
import com.floodguard.model.MaintenanceRecordEntity;
import com.floodguard.model.RiskAssessmentRecord;
import com.floodguard.model.Ward;
import com.floodguard.model.enums.BlockageSeverity;
import com.floodguard.model.enums.DamageSeverity;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.DrainType;
import com.floodguard.model.enums.ImportStatus;
import com.floodguard.model.enums.IncidentCategory;
import com.floodguard.model.enums.InspectionStatus;
import com.floodguard.model.enums.MaintenanceStatus;
import com.floodguard.model.enums.MaintenanceWorkType;
import com.floodguard.model.enums.PriorityCategory;
import com.floodguard.model.enums.SeverityLevel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests verifying JDBC connectivity, PreparedStatement CRUD across all 7 tables,
 * foreign-key integrity, view querying, and transaction rollback on MySQL.
 */
class DaoCrudIntegrationTest {

    private static final int TEST_WARD_NUM = 9999;
    private static final String TEST_DRAIN_CODE = "SWD-TEST-9999";

    private static DatabaseConnection db;
    private static WardDao wardDao;
    private static DrainageDao drainageDao;
    private static FloodIncidentDao floodDao;
    private static InspectionDao inspectionDao;
    private static MaintenanceDao maintenanceDao;
    private static RiskAssessmentDao riskDao;
    private static ImportLogDao importLogDao;

    private Long createdImportLogId;

    @BeforeAll
    static void setUp() {
        db = new DatabaseConnection();
        assertTrue(db.testConnection(), "MySQL connection must succeed before running CRUD tests");
        wardDao = new WardDao(db);
        drainageDao = new DrainageDao(db);
        floodDao = new FloodIncidentDao(db);
        inspectionDao = new InspectionDao(db);
        maintenanceDao = new MaintenanceDao(db);
        riskDao = new RiskAssessmentDao(db);
        importLogDao = new ImportLogDao(db);
        cleanUpTestRows();
    }

    @AfterEach
    void tearDown() {
        cleanUpTestRows();
        if (createdImportLogId != null) {
            importLogDao.deleteById(createdImportLogId);
            createdImportLogId = null;
        }
    }

    private static void cleanUpTestRows() {
        drainageDao.findByCode(TEST_DRAIN_CODE).ifPresent(d -> drainageDao.deleteById(d.getDrainId()));
        wardDao.findById(TEST_WARD_NUM).ifPresent(w -> wardDao.deleteById(w.getWardNum()));
    }

    @Test
    void testFullRelationalCrudAcrossAllTables() {
        // 1. Ward CRUD
        Ward ward = new Ward(TEST_WARD_NUM, "Test Ward 9999", "East", 45000, DataSourceType.SYNTHETIC_DEMO);
        ward.setClosedDrainPct(new BigDecimal("72.50"));
        ward.setOpenDrainPct(new BigDecimal("22.50"));
        ward.setNoDrainPct(new BigDecimal("5.00"));
        assertEquals(TEST_WARD_NUM, wardDao.save(ward));

        Optional<Ward> fetchedWard = wardDao.findById(TEST_WARD_NUM);
        assertTrue(fetchedWard.isPresent());
        assertEquals("Test Ward 9999", fetchedWard.get().getWardName());

        ward.setPopulation(46500);
        assertTrue(wardDao.update(ward));
        assertEquals(46500, wardDao.findById(TEST_WARD_NUM).orElseThrow().getPopulation());

        // 2. Drainage CRUD
        DrainageRecord drain = new DrainageRecord();
        drain.setDrainCode(TEST_DRAIN_CODE);
        drain.setDrainType(DrainType.PRIMARY);
        drain.setWardNum(TEST_WARD_NUM);
        drain.setLocationName("Test Primary Drain");
        drain.setCentroidLat(12.9716);
        drain.setCentroidLon(77.5946);
        drain.setComputedLengthMeters(1250.5);
        drain.setCurrentCondition(DrainCondition.UNINSPECTED);
        drain.setDataSource(DataSourceType.SYNTHETIC_DEMO);

        long drainId = drainageDao.save(drain);
        assertTrue(drainId > 0);
        assertEquals(TEST_DRAIN_CODE, drainageDao.findById(drainId).orElseThrow().getDrainCode());

        drain.setCurrentCondition(DrainCondition.POOR);
        assertTrue(drainageDao.update(drain));
        assertEquals(DrainCondition.POOR, drainageDao.findById(drainId).orElseThrow().getCurrentCondition());

        // 3. Flood Incident CRUD
        FloodIncidentRecord flood = new FloodIncidentRecord();
        flood.setLocationName("Test Junction Flood");
        flood.setWardNum(TEST_WARD_NUM);
        flood.setZoneName("East");
        flood.setLatitude(12.9720);
        flood.setLongitude(77.5950);
        flood.setSeverityLevel(SeverityLevel.HIGH);
        flood.setIncidentCategory(IncidentCategory.ROAD_FLOOD);
        flood.setLinkedDrainId(drainId);
        flood.setLinkDistanceMeters(55.0);
        flood.setDataSource(DataSourceType.SYNTHETIC_DEMO);

        long incidentId = floodDao.save(flood);
        assertTrue(incidentId > 0);
        assertEquals(drainId, floodDao.findById(incidentId).orElseThrow().getLinkedDrainId());
        assertTrue(floodDao.deleteById(incidentId));

        // 4. Inspection CRUD
        InspectionRecord insp = new InspectionRecord();
        insp.setDrainId(drainId);
        insp.setInspectorName("Test Engineer");
        insp.setInspectionDate(LocalDate.of(2026, 11, 29));
        insp.setBlockageSeverity(BlockageSeverity.HIGH);
        insp.setDamageSeverity(DamageSeverity.MODERATE);
        insp.setOverallCondition(DrainCondition.POOR);
        insp.setStatus(InspectionStatus.COMPLETED);
        insp.setDataSource(DataSourceType.SYNTHETIC_DEMO);

        long inspId = inspectionDao.save(insp);
        assertTrue(inspId > 0);
        assertEquals(1, inspectionDao.findByDrainId(drainId).size());

        // 5. Maintenance CRUD
        MaintenanceRecordEntity maint = new MaintenanceRecordEntity();
        maint.setDrainId(drainId);
        maint.setWorkType(MaintenanceWorkType.DESILTING);
        maint.setStatus(MaintenanceStatus.PENDING);
        maint.setScheduledDate(LocalDate.of(2026, 12, 1));
        maint.setPreCondition(DrainCondition.POOR);
        maint.setCostEstimate(new BigDecimal("45000.00"));
        maint.setDataSource(DataSourceType.SYNTHETIC_DEMO);

        long maintId = maintenanceDao.save(maint);
        assertTrue(maintId > 0);
        maint.setStatus(MaintenanceStatus.COMPLETED);
        maint.setCompletedDate(LocalDate.of(2026, 12, 2));
        maint.setPostCondition(DrainCondition.GOOD);
        assertTrue(maintenanceDao.update(maint));
        assertEquals(MaintenanceStatus.COMPLETED, maintenanceDao.findById(maintId).orElseThrow().getStatus());

        // 6. Risk Assessment CRUD + v_latest_drain_risk view
        RiskAssessmentRecord risk = new RiskAssessmentRecord();
        risk.setDrainId(drainId);
        risk.setFloodScoreF(70.0);
        risk.setConditionScoreC(68.0);
        risk.setImpactScoreI(72.0);
        risk.setMaintenanceDelayM(50.0);
        risk.setPopulationScoreP(40.0);
        risk.setTotalDps(63.9);
        risk.setPriorityCategory(PriorityCategory.HIGH);
        risk.setUninspected(false);
        risk.setExplanationSummary("Test breakdown");

        long riskId = riskDao.save(risk);
        assertTrue(riskId > 0);
        Optional<RiskAssessmentRecord> latest = riskDao.findLatestByDrainId(drainId);
        assertTrue(latest.isPresent());
        assertEquals(63.9, latest.get().getTotalDps(), 0.001);

        // 7. Import Log CRUD
        ImportLogRecord log = new ImportLogRecord();
        log.setSourceFile("test.kml");
        log.setDatasetType("DRAIN_KML");
        log.setTotalRead(10);
        log.setImportedCount(9);
        log.setDuplicateCount(1);
        log.setInvalidCount(0);
        log.setStatus(ImportStatus.SUCCESS);
        createdImportLogId = importLogDao.save(log);
        assertTrue(createdImportLogId > 0);
        assertTrue(importLogDao.findById(createdImportLogId).isPresent());
    }

    @Test
    void testTransactionRollbackOnFailure() {
        Ward ward = new Ward(TEST_WARD_NUM, "Rollback Ward", "South", 30000, DataSourceType.SYNTHETIC_DEMO);
        assertThrows(DatabaseException.class, () -> db.executeInTransaction(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO wards (ward_num, ward_name, population, data_source) VALUES (?, ?, ?, ?)")) {
                ps.setInt(1, ward.getWardNum());
                ps.setString(2, ward.getWardName());
                ps.setInt(3, ward.getPopulation());
                ps.setString(4, ward.getDataSource().name());
                ps.executeUpdate();
            }
            throw new IllegalStateException("Simulated mid-transaction failure");
        }));

        assertTrue(wardDao.findById(TEST_WARD_NUM).isEmpty(), "Rolled-back ward insert must not persist");
    }
}
