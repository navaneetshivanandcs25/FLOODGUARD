package com.floodguard.service;

import com.floodguard.app.RiskConfig;
import com.floodguard.exception.RiskCalculationException;
import com.floodguard.model.InspectionRecord;
import com.floodguard.model.Ward;
import com.floodguard.model.domain.Drainage;
import com.floodguard.model.domain.FloodIncident;
import com.floodguard.model.domain.PrimaryDrainage;
import com.floodguard.model.domain.TertiaryDrainage;
import com.floodguard.model.enums.BlockageSeverity;
import com.floodguard.model.enums.DamageSeverity;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.IncidentCategory;
import com.floodguard.model.enums.InspectionStatus;
import com.floodguard.model.enums.PriorityCategory;
import com.floodguard.model.enums.SeverityLevel;
import com.floodguard.model.risk.RiskBreakdown;
import com.floodguard.model.risk.RiskContext;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit, boundary, missing-data, and sensitivity tests for {@link RiskAssessmentEngine} and {@link RiskConfig}.
 */
class RiskAssessmentEngineTest {

    private static final LocalDate REF_DATE = LocalDate.of(2026, 12, 1);

    @Test
    void testWorkedExampleMatchesMethodologySpecification() {
        PrimaryDrainage drain = new PrimaryDrainage(
            "SWD-PRI-0012", "Worked Example Drain", 12.9716, 77.5946, 1500.0, DataSourceType.SYNTHETIC_DEMO);
        drain.setId(12L);
        drain.setWardNum(150);
        drain.setLastMaintenanceDate(REF_DATE.minusDays(240));

        Ward ward = new Ward(150, "Bellandur", "Mahadevapura", 80_000, DataSourceType.PUBLIC_DATASET);
        ward.setOpenDrainPct(new BigDecimal("15.00"));
        ward.setNoDrainPct(new BigDecimal("3.00"));

        // Flood points at ~100m and ~250m North of drain centroid
        FloodIncident f1 = new FloodIncident("Hotspot 1", 12.9725, 77.5946,
            SeverityLevel.UNKNOWN, IncidentCategory.GENERAL, DataSourceType.PUBLIC_DATASET);
        FloodIncident f2 = new FloodIncident("Hotspot 2", 12.97385, 77.5946,
            SeverityLevel.UNKNOWN, IncidentCategory.GENERAL, DataSourceType.PUBLIC_DATASET);

        InspectionRecord insp = new InspectionRecord();
        insp.setDrainId(12L);
        insp.setBlockageSeverity(BlockageSeverity.HIGH);
        insp.setDamageSeverity(DamageSeverity.MODERATE);
        insp.setOverallCondition(DrainCondition.POOR);
        insp.setStatus(InspectionStatus.COMPLETED);

        RiskAssessmentEngine engine = new RiskAssessmentEngine();
        RiskBreakdown b = engine.evaluate(drain, new RiskContext(ward, List.of(f1, f2), insp, false, REF_DATE));

        assertEquals(43.33, b.floodScoreF(), 0.25);
        assertEquals(68.00, b.conditionScoreC(), 0.01);
        assertEquals(72.45, b.impactScoreI(), 0.01);
        assertEquals(65.75, b.maintenanceDelayM(), 0.05);
        assertEquals(75.00, b.populationScoreP(), 0.01);
        assertEquals(61.85, b.totalDps(), 0.10);
        assertEquals(PriorityCategory.HIGH, b.priorityCategory());
        assertFalse(b.uninspected());
        assertFalse(b.wardUnmapped());
        assertFalse(b.missingMaintenanceHistory());
        assertTrue(b.explanationSummary().contains("relative maintenance prioritisation index"));
    }

    @Test
    void testMissingDataDefaultsAndOverdueModifier() {
        TertiaryDrainage drain = new TertiaryDrainage(
            "SWD-TER-0001", "Uninspected Drain", 12.9716, 77.5946, 200.0, DataSourceType.PUBLIC_DATASET);
        drain.setId(1L);

        RiskAssessmentEngine engine = new RiskAssessmentEngine();
        RiskBreakdown b = engine.evaluate(drain, new RiskContext(null, List.of(), null, true, REF_DATE));

        assertEquals(0.0, b.floodScoreF(), 0.01);
        assertEquals(50.0, b.conditionScoreC(), 0.01);
        assertEquals(80.0, b.maintenanceDelayM(), 0.01); // 60 baseline + 20 overdue
        assertEquals(50.0, b.populationScoreP(), 0.01);
        assertTrue(b.uninspected());
        assertTrue(b.wardUnmapped());
        assertTrue(b.missingMaintenanceHistory());
        assertTrue(b.explanationSummary().contains("UNINSPECTED"));
    }

    @Test
    void testBoundaryThresholdsAndSaturation() {
        RiskConfig cfg = RiskConfig.defaults();
        assertEquals(PriorityCategory.LOW, cfg.classify(34.99));
        assertEquals(PriorityCategory.MODERATE, cfg.classify(35.00));
        assertEquals(PriorityCategory.MODERATE, cfg.classify(54.99));
        assertEquals(PriorityCategory.HIGH, cfg.classify(55.00));
        assertEquals(PriorityCategory.HIGH, cfg.classify(74.99));
        assertEquals(PriorityCategory.CRITICAL, cfg.classify(75.00));

        // Maximum saturated CRITICAL drain
        PrimaryDrainage maxDrain = new PrimaryDrainage(
            "SWD-MAX", "Max Risk", 12.9716, 77.5946, 5000.0, DataSourceType.SYNTHETIC_DEMO);
        maxDrain.setId(99L);
        maxDrain.setWardNum(1);
        maxDrain.setLastMaintenanceDate(REF_DATE.minusDays(500));

        Ward maxWard = new Ward(1, "Dense Ward", "East", 120_000, DataSourceType.PUBLIC_DATASET);
        maxWard.setOpenDrainPct(new BigDecimal("60.00"));
        maxWard.setNoDrainPct(new BigDecimal("25.00"));

        List<FloodIncident> severeFloods = List.of(
            new FloodIncident("F1", 12.9716, 77.5946, SeverityLevel.SEVERE, IncidentCategory.ROAD_FLOOD, DataSourceType.SYNTHETIC_DEMO),
            new FloodIncident("F2", 12.9717, 77.5946, SeverityLevel.SEVERE, IncidentCategory.ROAD_FLOOD, DataSourceType.SYNTHETIC_DEMO),
            new FloodIncident("F3", 12.9718, 77.5946, SeverityLevel.SEVERE, IncidentCategory.ROAD_FLOOD, DataSourceType.SYNTHETIC_DEMO)
        );
        InspectionRecord severeInsp = new InspectionRecord();
        severeInsp.setBlockageSeverity(BlockageSeverity.SEVERE);
        severeInsp.setDamageSeverity(DamageSeverity.COLLAPSED);

        RiskBreakdown maxB = new RiskAssessmentEngine(cfg).evaluate(
            maxDrain, new RiskContext(maxWard, severeFloods, severeInsp, true, REF_DATE));
        assertEquals(98.90, maxB.totalDps(), 0.01);
        assertEquals(PriorityCategory.CRITICAL, maxB.priorityCategory());

        // Minimum LOW drain
        TertiaryDrainage minDrain = new TertiaryDrainage(
            "SWD-MIN", "Low Risk", 12.9716, 77.5946, 50.0, DataSourceType.SYNTHETIC_DEMO);
        minDrain.setId(100L);
        minDrain.setLastMaintenanceDate(REF_DATE);
        Ward minWard = new Ward(2, "Sparse Ward", "South", 20_000, DataSourceType.PUBLIC_DATASET);
        minWard.setOpenDrainPct(BigDecimal.ZERO);
        minWard.setNoDrainPct(BigDecimal.ZERO);
        InspectionRecord cleanInsp = new InspectionRecord();
        cleanInsp.setBlockageSeverity(BlockageSeverity.NONE);
        cleanInsp.setDamageSeverity(DamageSeverity.NONE);

        RiskBreakdown minB = new RiskAssessmentEngine(cfg).evaluate(
            minDrain, new RiskContext(minWard, List.of(), cleanInsp, false, REF_DATE));
        assertTrue(minB.totalDps() < 10.0);
        assertEquals(PriorityCategory.LOW, minB.priorityCategory());
    }

    @Test
    void testInvalidRiskConfigThrowsException() {
        assertThrows(RiskCalculationException.class,
            () -> RiskConfig.withWeights(0.40, 0.25, 0.20, 0.15, 0.10)); // sum = 1.10
        assertThrows(RiskCalculationException.class,
            () -> RiskConfig.of(0.30, 0.25, 0.20, 0.15, 0.10, 500, 3.0, 365, 50, 60, 35)); // inverted thresholds
    }

    @Test
    void testSensitivityAnalyzerReturnsTenPerturbations() {
        Drainage d1 = new PrimaryDrainage("D1", "D1", 12.9716, 77.5946, 1500, DataSourceType.SYNTHETIC_DEMO);
        d1.setId(1L);
        Drainage d2 = new TertiaryDrainage("D2", "D2", 12.9720, 77.5950, 200, DataSourceType.SYNTHETIC_DEMO);
        d2.setId(2L);
        d2.setLastMaintenanceDate(REF_DATE);
        Drainage d3 = new PrimaryDrainage("D3", "D3", 12.9300, 77.6200, 900, DataSourceType.SYNTHETIC_DEMO);
        d3.setId(3L);

        List<RiskSensitivityAnalyzer.DrainScenario> scenarios = List.of(
            new RiskSensitivityAnalyzer.DrainScenario(d1, new RiskContext(null, List.of(), null, true, REF_DATE)),
            new RiskSensitivityAnalyzer.DrainScenario(d2, new RiskContext(null, List.of(), null, false, REF_DATE)),
            new RiskSensitivityAnalyzer.DrainScenario(d3, new RiskContext(null, List.of(), null, false, REF_DATE))
        );
        var results = RiskSensitivityAnalyzer.analyze(scenarios, RiskConfig.defaults(), 0.10, 2);
        assertEquals(10, results.size());
        results.forEach(r -> assertTrue(r.topNOverlapPct() >= 0.0 && r.topNOverlapPct() <= 100.0));
    }
}
