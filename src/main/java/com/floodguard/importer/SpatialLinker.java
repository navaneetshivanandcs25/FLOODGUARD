package com.floodguard.importer;

import com.floodguard.model.DrainageRecord;
import com.floodguard.model.FloodIncidentRecord;
import com.floodguard.util.GeoUtils;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Associates flood incidents with nearby stormwater drains using WGS84 Haversine proximity.
 * Preserves honesty by leaving {@code linkedDrainId} null when no drain exists within threshold distance.
 */
public final class SpatialLinker {

    public static final double DEFAULT_LINK_THRESHOLD_METERS = 500.0;

    private final double maxDistanceMeters;

    public SpatialLinker() {
        this(DEFAULT_LINK_THRESHOLD_METERS);
    }

    public SpatialLinker(double maxDistanceMeters) {
        this.maxDistanceMeters = maxDistanceMeters;
    }

    /**
     * Links each flood point to its closest drain within {@code maxDistanceMeters}, and optionally
     * infers missing drain {@code wardNum} from the nearest ward-tagged flood point within threshold.
     *
     * @return count of flood incidents successfully linked to a drain
     */
    public int linkFloodsToDrains(List<FloodIncidentRecord> floods,
                                   List<DrainageRecord> drains,
                                   Map<String, List<double[]>> sampledVerticesByDrainCode) {
        int linkedCount = 0;
        for (FloodIncidentRecord flood : floods) {
            DrainageRecord bestDrain = null;
            double bestDist = Double.MAX_VALUE;

            for (DrainageRecord drain : drains) {
                // Fast bounding pre-filter (~0.01 deg ~ 1.1 km)
                if (Math.abs(flood.getLatitude() - drain.getCentroidLat()) > 0.03
                    && sampledVerticesByDrainCode.getOrDefault(drain.getDrainCode(), List.of()).size() <= 1) {
                    continue;
                }
                double dist = distanceToDrain(flood.getLatitude(), flood.getLongitude(),
                    drain, sampledVerticesByDrainCode.get(drain.getDrainCode()));
                if (dist < bestDist) {
                    bestDist = dist;
                    bestDrain = drain;
                }
            }

            if (bestDrain != null && bestDist <= maxDistanceMeters) {
                flood.setLinkedDrainId(bestDrain.getDrainId());
                flood.setLinkDistanceMeters(Math.round(bestDist * 100.0) / 100.0);
                linkedCount++;

                if (bestDrain.getWardNum() == null && flood.getWardNum() != null) {
                    bestDrain.setWardNum(flood.getWardNum());
                    String existingDesc = bestDrain.getDescription() == null ? "" : bestDrain.getDescription() + " ";
                    bestDrain.setDescription(existingDesc + String.format(Locale.ROOT,
                        "[ward_num=%d inferred via %.1fm proximity to flood point]",
                        flood.getWardNum(), bestDist));
                }
            }
        }
        return linkedCount;
    }

    private static double distanceToDrain(double lat, double lon, DrainageRecord drain, List<double[]> vertices) {
        double min = GeoUtils.haversineMeters(lat, lon, drain.getCentroidLat(), drain.getCentroidLon());
        if (vertices != null) {
            for (double[] v : vertices) {
                double d = GeoUtils.haversineMeters(lat, lon, v[0], v[1]);
                if (d < min) {
                    min = d;
                }
            }
        }
        return min;
    }
}
