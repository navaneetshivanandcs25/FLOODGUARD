package com.floodguard.model;

import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.DrainCondition;
import com.floodguard.model.enums.DrainType;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Persistence entity representing a stormwater drainage segment in {@code drainage_locations}.
 * Phase 4 will layer the full polymorphic {@code Drainage} domain hierarchy on top of this schema.
 */
public class DrainageRecord {

    private long drainId;
    private String drainCode;
    private Integer externalObjectId;
    private DrainType drainType;
    private Integer wardNum;
    private String locationName;
    private double centroidLat;
    private double centroidLon;
    private double computedLengthMeters;
    private Double rawLengthValue;
    private String geometryType = "LineString";
    private String geometrySummary;
    private DrainCondition currentCondition = DrainCondition.UNINSPECTED;
    private LocalDate lastInspectionDate;
    private LocalDate lastMaintenanceDate;
    private String description;
    private DataSourceType dataSource = DataSourceType.MANUAL_ENTRY;
    private Instant createdAt;
    private Instant updatedAt;

    public long getDrainId() {
        return drainId;
    }

    public void setDrainId(long drainId) {
        this.drainId = drainId;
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

    public void setDrainType(DrainType drainType) {
        this.drainType = drainType;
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

    public double getCentroidLat() {
        return centroidLat;
    }

    public void setCentroidLat(double centroidLat) {
        this.centroidLat = centroidLat;
    }

    public double getCentroidLon() {
        return centroidLon;
    }

    public void setCentroidLon(double centroidLon) {
        this.centroidLon = centroidLon;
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

    public DataSourceType getDataSource() {
        return dataSource;
    }

    public void setDataSource(DataSourceType dataSource) {
        this.dataSource = dataSource;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
