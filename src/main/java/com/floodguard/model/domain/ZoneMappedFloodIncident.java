package com.floodguard.model.domain;

import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.IncidentCategory;
import com.floodguard.model.enums.SeverityLevel;

/**
 * Flood incident officially tagged to a BBMP ward and administrative zone (e.g., KGIS flood-prone layer).
 */
public class ZoneMappedFloodIncident extends FloodIncident {

    public ZoneMappedFloodIncident(String locationName, double latitude, double longitude,
                                   SeverityLevel severityLevel, DataSourceType dataSource,
                                   int wardNum, String zoneName) {
        super(locationName, latitude, longitude, severityLevel, IncidentCategory.GENERAL, dataSource);
        setWardNum(wardNum);
        setZoneName(zoneName);
    }

    @Override
    public String getOperationalGuidance() {
        return "Coordinate ward-level desilting in BBMP Zone " + getZoneName() + " (Ward " + getWardNum() + ").";
    }
}
