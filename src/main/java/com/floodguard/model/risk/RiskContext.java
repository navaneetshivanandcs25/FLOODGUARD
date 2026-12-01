package com.floodguard.model.risk;

import com.floodguard.model.InspectionRecord;
import com.floodguard.model.Ward;
import com.floodguard.model.domain.FloodIncident;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

/**
 * Contextual inputs required to evaluate a drain's Drainage Priority Score (DPS).
 */
public record RiskContext(
    Ward ward,
    List<FloodIncident> floodIncidents,
    InspectionRecord latestCompletedInspection,
    boolean hasOverduePendingMaintenance,
    LocalDate asOfDate
) {

    public RiskContext {
        floodIncidents = floodIncidents == null ? List.of() : Collections.unmodifiableList(floodIncidents);
        asOfDate = asOfDate == null ? LocalDate.now() : asOfDate;
    }
}
