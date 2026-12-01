package com.floodguard.model.domain;

import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.IncidentCategory;
import com.floodguard.model.enums.SeverityLevel;

/**
 * Topographically low-lying or lake-overflow flood point where runoff naturally ponds.
 */
public class LowLyingFloodIncident extends FloodIncident {

    public LowLyingFloodIncident(String locationName, double latitude, double longitude,
                                 SeverityLevel severityLevel, DataSourceType dataSource,
                                 String sourceLayer) {
        super(locationName, latitude, longitude, severityLevel, IncidentCategory.LOW_LYING, dataSource);
        setSourceFile(sourceLayer);
    }

    @Override
    public double getSeverityMultiplier() {
        return Math.min(1.30, super.getSeverityMultiplier() + 0.05);
    }

    @Override
    public String getOperationalGuidance() {
        return "Check downstream primary/secondary outfall blockage and low-elevation retention capacity.";
    }
}
