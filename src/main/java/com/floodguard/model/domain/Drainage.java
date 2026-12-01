package com.floodguard.model.domain;

import com.floodguard.exception.ValidationException;
import com.floodguard.model.DrainageRecord;
import com.floodguard.model.contracts.RiskCalculable;
import com.floodguard.model.contracts.Validatable;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.DrainType;
import com.floodguard.util.ValidationUtils;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * Abstract domain model for a stormwater drainage segment, specializing behavior by hierarchy tier.
 */
public abstract class Drainage extends AbstractGeoAsset implements Validatable, RiskCalculable {

    public static final double LENGTH_SATURATION_METERS = 2000.0;

    private String drainCode;
    private Integer externalObjectId;
    private DrainType drainType;
    private Integer wardNum;
    private String locationName;
    private double computedLengthMeters;
    private Double rawLengthValue;
    private String geometryType = "LineString";
    private String geometrySummary;
    private DrainCondition currentCondition = DrainCondition.UNINSPECTED;
    private LocalDate lastInspectionDate;
    private LocalDate lastMaintenanceDate;
    private String description;

    protected Drainage(String drainCode, DrainType drainType, String locationName,
                       double latitude, double longitude, double computedLengthMeters,
                       DataSourceType dataSource) {
        super(latitude, longitude, dataSource);
        this.drainCode = drainCode;
        this.drainType = drainType;
        this.locationName = locationName;
        this.computedLengthMeters = computedLengthMeters;
    }

    /**
     * Static factory converting a persistence {@link DrainageRecord} into the appropriate {@link Drainage} subclass.
     */
    public static Drainage fromRecord(DrainageRecord rec) {
        Objects.requireNonNull(rec, "DrainageRecord must not be null");
        Drainage domain = switch (rec.getDrainType()) {
            case PRIMARY -> new PrimaryDrainage(rec.getDrainCode(), rec.getLocationName(),
                rec.getCentroidLat(), rec.getCentroidLon(), rec.getComputedLengthMeters(), rec.getDataSource());
            case SECONDARY -> new SecondaryDrainage(rec.getDrainCode(), rec.getLocationName(),
                rec.getCentroidLat(), rec.getCentroidLon(), rec.getComputedLengthMeters(), rec.getDataSource());
            case TERTIARY -> new TertiaryDrainage(rec.getDrainCode(), rec.getLocationName(),
                rec.getCentroidLat(), rec.getCentroidLon(), rec.getComputedLengthMeters(), rec.getDataSource());
        };
        domain.setId(rec.getDrainId());
        domain.setExternalObjectId(rec.getExternalObjectId());
        domain.setWardNum(rec.getWardNum());
        domain.setRawLengthValue(rec.getRawLengthValue());
        domain.setGeometryType(rec.getGeometryType());
        domain.setGeometrySummary(rec.getGeometrySummary());
        domain.setCurrentCondition(rec.getCurrentCondition());
        domain.setLastInspectionDate(rec.getLastInspectionDate());
        domain.setLastMaintenanceDate(rec.getLastMaintenanceDate());
        domain.setDescription(rec.getDescription());
        return domain;
    }

    /**
     * Converts this domain entity back into a {@link DrainageRecord} for JDBC persistence.
     */
    public DrainageRecord toRecord() {
        DrainageRecord rec = new DrainageRecord();
        rec.setDrainId(id);
        rec.setDrainCode(drainCode);
        rec.setExternalObjectId(externalObjectId);
        rec.setDrainType(drainType);
        rec.setWardNum(wardNum);
        rec.setLocationName(locationName);
        rec.setCentroidLat(latitude);
        rec.setCentroidLon(longitude);
        rec.setComputedLengthMeters(computedLengthMeters);
        rec.setRawLengthValue(rawLengthValue);
        rec.setGeometryType(geometryType);
        rec.setGeometrySummary(geometrySummary);
        rec.setCurrentCondition(currentCondition);
        rec.setLastInspectionDate(lastInspectionDate);
        rec.setLastMaintenanceDate(lastMaintenanceDate);
        rec.setDescription(description);
        rec.setDataSource(dataSource);
        return rec;
    }

    /**
     * Normalized [0..100] hierarchy criticality score based on stormwater network tier.
     */
    public abstract double getHierarchyCriticalityScore();

    /**
     * Recommended routine inspection cadence in days for this drainage tier.
     */
    public abstract int getRecommendedInspectionIntervalDays();

    /**
     * Returns true if this drain has never been inspected or its latest inspection exceeds the tier interval.
     */
    public boolean isInspectionOverdue(LocalDate asOf) {
        if (lastInspectionDate == null || currentCondition == DrainCondition.UNINSPECTED) {
            return true;
        }
        long daysSince = ChronoUnit.DAYS.between(lastInspectionDate, asOf);
        return daysSince >= getRecommendedInspectionIntervalDays();
    }

    @Override
    public double calculateImpactBaseScore() {
        double lengthScore = Math.min(100.0, 100.0 * (computedLengthMeters / LENGTH_SATURATION_METERS));
        return (0.70 * getHierarchyCriticalityScore()) + (0.30 * lengthScore);
    }

    @Override
    public String getRiskLabel() {
        return drainType.name() + " (" + currentCondition.name() + ")";
    }

    @Override
    public void validate() {
        ValidationUtils.requireNonBlank(drainCode, "Drain code");
        ValidationUtils.requireNonBlank(locationName, "Drain location name");
        if (drainType == null || currentCondition == null) {
            throw new ValidationException("Drain type and current condition must not be null.");
        }
        validateCoordinates();
        ValidationUtils.requireNonNegative(computedLengthMeters, "Drain length (meters)");
        ValidationUtils.requireNotFutureDate(lastInspectionDate, "Last inspection date");
        ValidationUtils.requireNotFutureDate(lastMaintenanceDate, "Last maintenance date");
    }

    public String getDrainCode() {
        return drainCode;
    }

    public void setDrainCode(String drainCode) {
        this.drainCode = drainCode;
    }

    public Integer getExternalObjectId() {
        return externalObjectId;
    }

    public void setExternalObjectId(Integer externalObjectId) {
        this.externalObjectId = externalObjectId;
    }

    public DrainType getDrainType() {
        return drainType;
    }

    public Integer getWardNum() {
        return wardNum;
    }

    public void setWardNum(Integer wardNum) {
        this.wardNum = wardNum;
    }

    public String getLocationName() {
        return locationName;
    }

    public void setLocationName(String locationName) {
        this.locationName = locationName;
    }

    public double getComputedLengthMeters() {
        return computedLengthMeters;
    }

    public void setComputedLengthMeters(double computedLengthMeters) {
        this.computedLengthMeters = computedLengthMeters;
    }

    public Double getRawLengthValue() {
        return rawLengthValue;
    }

    public void setRawLengthValue(Double rawLengthValue) {
        this.rawLengthValue = rawLengthValue;
    }

    public String getGeometryType() {
        return geometryType;
    }

    public void setGeometryType(String geometryType) {
        this.geometryType = geometryType;
    }

    public String getGeometrySummary() {
        return geometrySummary;
    }

    public void setGeometrySummary(String geometrySummary) {
        this.geometrySummary = geometrySummary;
    }

    public DrainCondition getCurrentCondition() {
        return currentCondition;
    }

    public void setCurrentCondition(DrainCondition currentCondition) {
        this.currentCondition = currentCondition;
    }

    public LocalDate getLastInspectionDate() {
        return lastInspectionDate;
    }

    public void setLastInspectionDate(LocalDate lastInspectionDate) {
        this.lastInspectionDate = lastInspectionDate;
    }

    public LocalDate getLastMaintenanceDate() {
        return lastMaintenanceDate;
    }

    public void setLastMaintenanceDate(LocalDate lastMaintenanceDate) {
        this.lastMaintenanceDate = lastMaintenanceDate;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Drainage other)) {
            return false;
        }
        return Objects.equals(drainCode, other.drainCode);
    }

    @Override
    public int hashCode() {
        return Objects.hash(drainCode);
    }

    @Override
    public String toString() {
        return drainCode + " [" + drainType + ", " + currentCondition + "]";
    }
}
