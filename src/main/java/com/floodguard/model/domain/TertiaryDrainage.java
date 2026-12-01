package com.floodguard.model.domain;

import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainType;

/**
 * Tertiary roadside stormwater drain collecting localized surface runoff.
 */
public class TertiaryDrainage extends Drainage {

    public static final double CRITICALITY_SCORE = 40.0;
    public static final int INSPECTION_INTERVAL_DAYS = 365;

    public TertiaryDrainage(String drainCode, String locationName,
                            double latitude, double longitude, double computedLengthMeters,
                            DataSourceType dataSource) {
        super(drainCode, DrainType.TERTIARY, locationName, latitude, longitude, computedLengthMeters, dataSource);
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
