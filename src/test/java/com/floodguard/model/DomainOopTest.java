package com.floodguard.model;

import com.floodguard.exception.ValidationException;
import com.floodguard.model.contracts.RiskCalculable;
import com.floodguard.model.domain.Drainage;
import com.floodguard.model.domain.FloodIncident;
import com.floodguard.model.domain.LowLyingFloodIncident;
import com.floodguard.model.domain.PrimaryDrainage;
import com.floodguard.model.domain.RoadFloodIncident;
import com.floodguard.model.domain.SecondaryDrainage;
import com.floodguard.model.domain.TertiaryDrainage;
import com.floodguard.model.domain.ZoneMappedFloodIncident;
import com.floodguard.model.enums.BlockageSeverity;
import com.floodguard.model.enums.DamageSeverity;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.InspectionStatus;
import com.floodguard.model.enums.SeverityLevel;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests verifying Phase 4 OOP domain inheritance, polymorphism, contracts,
 * overloaded constructors, and validation constraints.
 */
class DomainOopTest {

    @Test
    void testDrainagePolymorphismAndInspectionIntervals() {
        List<Drainage> drains = List.of(
            new PrimaryDrainage("SWD-PRI-T1", "Primary Trunk", 12.9716, 77.5946, 2000.0, DataSourceType.SYNTHETIC_DEMO),
            new SecondaryDrainage("SWD-SEC-T1", "Secondary Feeder", 12.9720, 77.5950, 1000.0, DataSourceType.SYNTHETIC_DEMO),
            new TertiaryDrainage("SWD-TER-T1", "Tertiary Street", 12.9725, 77.5955, 500.0, DataSourceType.SYNTHETIC_DEMO)
        );

        LocalDate today = LocalDate.of(2026, 11, 30);
        for (Drainage d : drains) {
            d.validate();
            assertTrue(d instanceof RiskCalculable);
            d.setCurrentCondition(DrainCondition.GOOD);
            d.setLastInspectionDate(today.minusDays(100));
        }

        // Primary (90d interval) is overdue at 100 days; Secondary (180d) & Tertiary (365d) are not
        assertTrue(drains.get(0).isInspectionOverdue(today));
        assertFalse(drains.get(1).isInspectionOverdue(today));
        assertFalse(drains.get(2).isInspectionOverdue(today));

        assertTrue(drains.get(0).calculateImpactBaseScore() > drains.get(1).calculateImpactBaseScore());
        assertTrue(drains.get(1).calculateImpactBaseScore() > drains.get(2).calculateImpactBaseScore());
    }

    @Test
    void testFloodIncidentSubtypesAndPolymorphicMultipliers() {
        FloodIncident zone = new ZoneMappedFloodIncident(
            "Koramangala 4th Block", 12.9352, 77.6245, SeverityLevel.HIGH,
            DataSourceType.PUBLIC_DATASET, 151, "South");
        FloodIncident road = new RoadFloodIncident(
            "KR Circle Underpass", 12.9756, 77.5855, SeverityLevel.HIGH,
            DataSourceType.MANUAL_ENTRY);
        FloodIncident low = new LowLyingFloodIncident(
            "Bellandur Valley Low Point", 12.9304, 77.6784, SeverityLevel.MODERATE,
            DataSourceType.PUBLIC_DATASET, "BBMP LOW LYING AREAS.kml");

        assertTrue(road.getSeverityMultiplier() > zone.getSeverityMultiplier());
        assertTrue(low.getOperationalGuidance().contains("outfall"));
        assertTrue(zone.getOperationalGuidance().contains("South"));

        zone.validate();
        road.validate();
        low.validate();
    }

    @Test
    void testValidationRejectsInvalidInputs() {
        PrimaryDrainage badCoords = new PrimaryDrainage(
            "SWD-BAD-1", "Out of bounds", 28.6139, 77.2090, 100.0, DataSourceType.MANUAL_ENTRY);
        assertThrows(ValidationException.class, badCoords::validate);

        InspectionRecord badInsp = new InspectionRecord();
        badInsp.setDrainId(1L);
        badInsp.setInspectorName("Inspector A");
        badInsp.setInspectionDate(LocalDate.now().plusDays(2));
        badInsp.setStatus(InspectionStatus.COMPLETED);
        badInsp.setBlockageSeverity(BlockageSeverity.HIGH);
        badInsp.setDamageSeverity(DamageSeverity.MINOR);
        badInsp.setOverallCondition(DrainCondition.POOR);
        assertThrows(ValidationException.class, badInsp::validate);
    }
}
