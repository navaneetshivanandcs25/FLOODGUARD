package com.floodguard.service;

import com.floodguard.dao.DatabaseConnection;
import com.floodguard.dao.DrainageDao;
import com.floodguard.dao.FloodIncidentDao;
import com.floodguard.exception.EntityNotFoundException;
import com.floodguard.model.DrainageRecord;
import com.floodguard.model.FloodIncidentRecord;
import com.floodguard.model.domain.FloodIncident;
import com.floodguard.model.enums.SeverityLevel;
import com.floodguard.util.GeoUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Business service managing historical and manual flood incidents, spatial linking to drains,
 * and overloaded search/grouping analytics.
 */
public class FloodIncidentService {

    public static final double MAX_PROXIMITY_LINK_METERS = 500.0;

    private final FloodIncidentDao floodDao;
    private final DrainageDao drainageDao;

    public FloodIncidentService(DatabaseConnection db) {
        this(new FloodIncidentDao(db), new DrainageDao(db));
    }

    public FloodIncidentService(FloodIncidentDao floodDao, DrainageDao drainageDao) {
        this.floodDao = Objects.requireNonNull(floodDao);
        this.drainageDao = Objects.requireNonNull(drainageDao);
    }

    public long recordIncident(FloodIncident incident, boolean autoLinkNearestDrain) {
        Objects.requireNonNull(incident, "FloodIncident must not be null");
        incident.validate();
        if (autoLinkNearestDrain && incident.getLinkedDrainId() == null) {
            attachNearestDrain(incident);
        }
        FloodIncidentRecord rec = incident.toRecord();
        long id = floodDao.save(rec);
        incident.setId(id);
        return id;
    }

    public boolean updateIncident(FloodIncident incident) {
        Objects.requireNonNull(incident, "FloodIncident must not be null");
        incident.validate();
        floodDao.findById(incident.getId())
            .orElseThrow(() -> new EntityNotFoundException("Flood incident not found with ID: " + incident.getId()));
        return floodDao.update(incident.toRecord());
    }

    public boolean deleteIncident(long incidentId) {
        floodDao.findById(incidentId)
            .orElseThrow(() -> new EntityNotFoundException("Flood incident not found with ID: " + incidentId));
        return floodDao.deleteById(incidentId);
    }

    public List<FloodIncident> findAllAsDomain() {
        return floodDao.findAll().stream()
            .map(FloodIncident::fromRecord)
            .toList();
    }

    public List<FloodIncident> search(String keyword) {
        return search(null, null, keyword);
    }

    public List<FloodIncident> search(SeverityLevel severity, String zone, String keyword) {
        return floodDao.search(severity, zone, keyword).stream()
            .map(FloodIncident::fromRecord)
            .toList();
    }

    public Map<String, Long> countByZone() {
        return findAllAsDomain().stream()
            .collect(Collectors.groupingBy(
                f -> f.getZoneName() == null || f.getZoneName().isBlank() ? "Unassigned Zone" : f.getZoneName(),
                Collectors.counting()
            ));
    }

    private void attachNearestDrain(FloodIncident incident) {
        DrainageRecord nearest = null;
        double bestDist = Double.MAX_VALUE;
        for (DrainageRecord d : drainageDao.findAll()) {
            double dist = GeoUtils.haversineMeters(
                incident.getLatitude(), incident.getLongitude(), d.getCentroidLat(), d.getCentroidLon());
            if (dist < bestDist) {
                bestDist = dist;
                nearest = d;
            }
        }
        if (nearest != null && bestDist <= MAX_PROXIMITY_LINK_METERS) {
            incident.setLinkedDrainId(nearest.getDrainId());
            incident.setLinkDistanceMeters(Math.round(bestDist * 100.0) / 100.0);
        }
    }
}
