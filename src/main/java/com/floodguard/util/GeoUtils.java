package com.floodguard.util;

import java.util.List;

/**
 * Geographic calculation utilities using WGS84 spherical Haversine distance.
 */
public final class GeoUtils {

    public static final double EARTH_RADIUS_METERS = 6_371_000.0;

    // Generous Bengaluru metropolitan bounding box covering all observed BBMP KML coordinates
    public static final double BLR_MIN_LAT = 12.75;
    public static final double BLR_MAX_LAT = 13.25;
    public static final double BLR_MIN_LON = 77.35;
    public static final double BLR_MAX_LON = 77.90;

    private GeoUtils() {
    }

    /**
     * Computes great-circle distance in meters between two WGS84 points.
     */
    public static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double rLat1 = Math.toRadians(lat1);
        double rLat2 = Math.toRadians(lat2);

        double sinHalfLat = Math.sin(dLat / 2.0);
        double sinHalfLon = Math.sin(dLon / 2.0);
        double a = sinHalfLat * sinHalfLat
            + Math.cos(rLat1) * Math.cos(rLat2) * sinHalfLon * sinHalfLon;
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0.0, 1.0 - a)));
        return EARTH_RADIUS_METERS * c;
    }

    /**
     * Computes cumulative Haversine length in meters across an ordered list of {@code [lat, lon]} points.
     */
    public static double polylineLengthMeters(List<double[]> points) {
        if (points == null || points.size() < 2) {
            return 0.0;
        }
        double total = 0.0;
        for (int i = 1; i < points.size(); i++) {
            double[] prev = points.get(i - 1);
            double[] curr = points.get(i);
            total += haversineMeters(prev[0], prev[1], curr[0], curr[1]);
        }
        return total;
    }

    /**
     * Computes the arithmetic mean centroid {@code [lat, lon]} of a coordinate list.
     */
    public static double[] centroid(List<double[]> points) {
        if (points == null || points.isEmpty()) {
            throw new IllegalArgumentException("Cannot compute centroid of empty point list");
        }
        double sumLat = 0.0;
        double sumLon = 0.0;
        for (double[] p : points) {
            sumLat += p[0];
            sumLon += p[1];
        }
        return new double[] { sumLat / points.size(), sumLon / points.size() };
    }

    /**
     * Checks if coordinates fall within valid WGS84 Bengaluru metropolitan bounds.
     */
    public static boolean isWithinBengaluruBounds(double lat, double lon) {
        return Double.isFinite(lat) && Double.isFinite(lon)
            && lat >= BLR_MIN_LAT && lat <= BLR_MAX_LAT
            && lon >= BLR_MIN_LON && lon <= BLR_MAX_LON;
    }

    /**
     * Checks general WGS84 latitude/longitude validity.
     */
    public static boolean isValidWgs84(double lat, double lon) {
        return Double.isFinite(lat) && Double.isFinite(lon)
            && lat >= -90.0 && lat <= 90.0
            && lon >= -180.0 && lon <= 180.0;
    }
}
