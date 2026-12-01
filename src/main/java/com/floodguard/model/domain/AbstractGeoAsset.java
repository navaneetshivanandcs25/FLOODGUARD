package com.floodguard.model.domain;

import com.floodguard.model.enums.DataSourceType;
import com.floodguard.util.GeoUtils;
import com.floodguard.util.ValidationUtils;

import java.util.Objects;

/**
 * Abstract base class for all georeferenced infrastructure and hazard entities in FLOODGUARD.
 */
public abstract class AbstractGeoAsset {

    protected long id;
    protected double latitude;
    protected double longitude;
    protected DataSourceType dataSource;

    protected AbstractGeoAsset(double latitude, double longitude, DataSourceType dataSource) {
        this(0L, latitude, longitude, dataSource);
    }

    protected AbstractGeoAsset(long id, double latitude, double longitude, DataSourceType dataSource) {
        this.id = id;
        this.latitude = latitude;
        this.longitude = longitude;
        this.dataSource = dataSource == null ? DataSourceType.MANUAL_ENTRY : dataSource;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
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

    public DataSourceType getDataSource() {
        return dataSource;
    }

    public void setDataSource(DataSourceType dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource must not be null");
    }

    /**
     * Computes WGS84 Haversine distance in meters to another georeferenced asset.
     */
    public double distanceToMeters(AbstractGeoAsset other) {
        Objects.requireNonNull(other, "Target geo asset must not be null");
        return GeoUtils.haversineMeters(this.latitude, this.longitude, other.latitude, other.longitude);
    }

    protected void validateCoordinates() {
        ValidationUtils.requireValidBengaluruCoords(latitude, longitude);
    }
}
