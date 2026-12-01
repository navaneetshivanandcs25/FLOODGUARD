package com.floodguard.model;

import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.IncidentCategory;
import com.floodguard.model.enums.SeverityLevel;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Persistence entity representing a flood-prone or low-lying incident location in {@code flood_incidents}.
 */
public class FloodIncidentRecord {

    private long incidentId;
    private Integer externalId;
    private String locationName;
    private Integer wardNum;
    private String zoneName;
    private double latitude;
    private double longitude;
    private SeverityLevel severityLevel = SeverityLevel.UNKNOWN;
    private IncidentCategory incidentCategory = IncidentCategory.GENERAL;
    private Long linkedDrainId;
    private Double linkDistanceMeters;
    private LocalDate incidentDate;
    private String sourceFile;
    private DataSourceType dataSource = DataSourceType.MANUAL_ENTRY;
    private String notes;
    private Instant createdAt;

    public long getIncidentId() {
        return incidentId;
    }

    public void setIncidentId(long incidentId) {
        this.incidentId = incidentId;
    }

    public Integer getExternalId() {
        return externalId;
    }

    public void setExternalId(Integer externalId) {
        this.externalId = externalId;
    }

    public String getLocationName() {
        return locationName;
    }

    public void setLocationName(String locationName) {
        this.locationName = locationName;
    }

    public Integer getWardNum() {
        return wardNum;
    }

    public void setWardNum(Integer wardNum) {
        this.wardNum = wardNum;
    }

    public String getZoneName() {
        return zoneName;
    }

    public void setZoneName(String zoneName) {
        this.zoneName = zoneName;
    }

    public double getLatitude() {
        return latitude;
    }

    public void setLatitude(double latitude) {
        this.latitude = latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public void setLongitude(double longitude) {
        this.longitude = longitude;
    }

    public SeverityLevel getSeverityLevel() {
        return severityLevel;
    }

    public void setSeverityLevel(SeverityLevel severityLevel) {
        this.severityLevel = severityLevel;
    }

    public IncidentCategory getIncidentCategory() {
        return incidentCategory;
    }

    public void setIncidentCategory(IncidentCategory incidentCategory) {
        this.incidentCategory = incidentCategory;
    }

    public Long getLinkedDrainId() {
        return linkedDrainId;
    }

    public void setLinkedDrainId(Long linkedDrainId) {
        this.linkedDrainId = linkedDrainId;
    }

    public Double getLinkDistanceMeters() {
        return linkDistanceMeters;
    }

    public void setLinkDistanceMeters(Double linkDistanceMeters) {
        this.linkDistanceMeters = linkDistanceMeters;
    }

    public LocalDate getIncidentDate() {
        return incidentDate;
    }

    public void setIncidentDate(LocalDate incidentDate) {
        this.incidentDate = incidentDate;
    }

    public String getSourceFile() {
        return sourceFile;
    }

    public void setSourceFile(String sourceFile) {
        this.sourceFile = sourceFile;
    }

    public DataSourceType getDataSource() {
        return dataSource;
    }

    public void setDataSource(DataSourceType dataSource) {
        this.dataSource = dataSource;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
