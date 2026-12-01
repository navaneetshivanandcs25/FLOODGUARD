package com.floodguard.model.domain;

import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.IncidentCategory;
import com.floodguard.model.enums.SeverityLevel;

/**
 * Roadway, junction, or underpass flooding incident with elevated traffic disruption weighting.
 */
public class RoadFloodIncident extends FloodIncident {

    public RoadFloodIncident(String locationName, double latitude, double longitude,
                             SeverityLevel severityLevel, DataSourceType dataSource) {
        super(locationName, latitude, longitude, severityLevel, IncidentCategory.ROAD_FLOOD, dataSource);
    }

    @Override
    public double getSeverityMultiplier() {
        return Math.min(1.30, super.getSeverityMultiplier() + 0.05);
    }

    @Override
    public String getOperationalGuidance() {
        return "Clear roadside grating/culvert inlets and inspect cross-drain capacity before peak traffic.";
    }
}
