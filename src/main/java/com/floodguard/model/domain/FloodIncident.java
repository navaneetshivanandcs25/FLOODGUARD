package com.floodguard.model.domain;

import com.floodguard.exception.ValidationException;
import com.floodguard.model.FloodIncidentRecord;
import com.floodguard.model.contracts.Validatable;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.model.enums.IncidentCategory;
import com.floodguard.model.enums.SeverityLevel;
import com.floodguard.util.ValidationUtils;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Domain model for flood-prone and waterlogging locations, supporting specialized hazard subtypes.
 */
public class FloodIncident extends AbstractGeoAsset implements Validatable {

    private Integer externalId;
    private String locationName;
    private Integer wardNum;
    private String zoneName;
    private SeverityLevel severityLevel = SeverityLevel.UNKNOWN;
    private IncidentCategory incidentCategory = IncidentCategory.GENERAL;
    private Long linkedDrainId;
    private Double linkDistanceMeters;
    private LocalDate incidentDate;
    private String sourceFile;
    private String notes;

    public FloodIncident(String locationName, double latitude, double longitude,
                         SeverityLevel severityLevel, DataSourceType dataSource) {
        this(locationName, latitude, longitude, severityLevel, IncidentCategory.GENERAL, dataSource);
    }

    public FloodIncident(String locationName, double latitude, double longitude,
                         SeverityLevel severityLevel, IncidentCategory category,
                         DataSourceType dataSource) {
        super(latitude, longitude, dataSource);
        this.locationName = locationName;
        this.severityLevel = severityLevel == null ? SeverityLevel.UNKNOWN : severityLevel;
        this.incidentCategory = category == null ? IncidentCategory.GENERAL : category;
    }

    /**
     * Static factory converting a persistence {@link FloodIncidentRecord} into the appropriate domain subtype.
     */
    public static FloodIncident fromRecord(FloodIncidentRecord rec) {
        Objects.requireNonNull(rec, "FloodIncidentRecord must not be null");
        FloodIncident domain;
        if (rec.getIncidentCategory() == IncidentCategory.ROAD_FLOOD) {
            domain = new RoadFloodIncident(rec.getLocationName(), rec.getLatitude(), rec.getLongitude(),
                rec.getSeverityLevel(), rec.getDataSource());
        } else if (rec.getIncidentCategory() == IncidentCategory.LOW_LYING
            || rec.getIncidentCategory() == IncidentCategory.LAKE_OVERFLOW) {
            domain = new LowLyingFloodIncident(rec.getLocationName(), rec.getLatitude(), rec.getLongitude(),
                rec.getSeverityLevel(), rec.getDataSource(), rec.getSourceFile());
            domain.setIncidentCategory(rec.getIncidentCategory());
        } else if (rec.getWardNum() != null && rec.getZoneName() != null) {
            domain = new ZoneMappedFloodIncident(rec.getLocationName(), rec.getLatitude(), rec.getLongitude(),
                rec.getSeverityLevel(), rec.getDataSource(), rec.getWardNum(), rec.getZoneName());
        } else {
            domain = new FloodIncident(rec.getLocationName(), rec.getLatitude(), rec.getLongitude(),
                rec.getSeverityLevel(), rec.getIncidentCategory(), rec.getDataSource());
        }
        domain.setId(rec.getIncidentId());
        domain.setExternalId(rec.getExternalId());
        domain.setWardNum(rec.getWardNum());
        domain.setZoneName(rec.getZoneName());
        domain.setLinkedDrainId(rec.getLinkedDrainId());
        domain.setLinkDistanceMeters(rec.getLinkDistanceMeters());
        domain.setIncidentDate(rec.getIncidentDate());
        domain.setSourceFile(rec.getSourceFile());
        domain.setNotes(rec.getNotes());
        return domain;
    }

    public FloodIncidentRecord toRecord() {
        FloodIncidentRecord rec = new FloodIncidentRecord();
        rec.setIncidentId(id);
        rec.setExternalId(externalId);
        rec.setLocationName(locationName);
        rec.setWardNum(wardNum);
        rec.setZoneName(zoneName);
        rec.setLatitude(latitude);
        rec.setLongitude(longitude);
        rec.setSeverityLevel(severityLevel);
        rec.setIncidentCategory(incidentCategory);
        rec.setLinkedDrainId(linkedDrainId);
        rec.setLinkDistanceMeters(linkDistanceMeters);
        rec.setIncidentDate(incidentDate);
        rec.setSourceFile(sourceFile);
        rec.setDataSource(dataSource);
        rec.setNotes(notes);
        return rec;
    }

    /**
     * Returns the severity multiplier applied to historical flood vulnerability scoring.
     */
    public double getSeverityMultiplier() {
        return switch (severityLevel) {
            case SEVERE -> 1.25;
            case HIGH -> 1.15;
            case MODERATE, UNKNOWN -> 1.00;
            case LOW -> 0.75;
        };
    }

    public String getOperationalGuidance() {
        return "Inspect nearest drainage inlet and verify runoff path.";
    }

    @Override
    public void validate() {
        ValidationUtils.requireNonBlank(locationName, "Flood location name");
        validateCoordinates();
        if (severityLevel == null || incidentCategory == null) {
            throw new ValidationException("Severity level and incident category must not be null.");
        }
        ValidationUtils.requireNotFutureDate(incidentDate, "Incident date");
        if (linkDistanceMeters != null) {
            ValidationUtils.requireNonNegative(linkDistanceMeters, "Link distance");
        }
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

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
