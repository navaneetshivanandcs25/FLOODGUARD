package com.floodguard.model.domain;

import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainType;

/**
 * Primary stormwater trunk drain (rajakaluve / valley carrier) with highest criticality and quarterly inspection cycle.
 */
public class PrimaryDrainage extends Drainage {

    public static final double CRITICALITY_SCORE = 90.0;
    public static final int INSPECTION_INTERVAL_DAYS = 90;

    public PrimaryDrainage(String drainCode, String locationName,
                           double latitude, double longitude, double computedLengthMeters,
                           DataSourceType dataSource) {
        super(drainCode, DrainType.PRIMARY, locationName, latitude, longitude, computedLengthMeters, dataSource);
    }

    @Override
    public double getHierarchyCriticalityScore() {
        return CRITICALITY_SCORE;
    }

    @Override
    public int getRecommendedInspectionIntervalDays() {
        return INSPECTION_INTERVAL_DAYS;
    }
}
