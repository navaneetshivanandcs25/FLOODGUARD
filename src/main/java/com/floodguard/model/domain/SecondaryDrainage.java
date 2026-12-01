package com.floodguard.model.domain;

import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainType;

/**
 * Secondary stormwater feeder drain linking street catchments to primary valley channels.
 */
public class SecondaryDrainage extends Drainage {

    public static final double CRITICALITY_SCORE = 65.0;
    public static final int INSPECTION_INTERVAL_DAYS = 180;

    public SecondaryDrainage(String drainCode, String locationName,
                             double latitude, double longitude, double computedLengthMeters,
                             DataSourceType dataSource) {
        super(drainCode, DrainType.SECONDARY, locationName, latitude, longitude, computedLengthMeters, dataSource);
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
