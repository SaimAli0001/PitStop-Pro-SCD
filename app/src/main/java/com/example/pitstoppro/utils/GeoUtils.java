package com.example.pitstoppro.utils;

/**
 * Pure-Java geographic distance utility consolidating the Haversine calculation
 * used across GPS filtering, domain location samples, and petrol station proximity checks.
 */
public final class GeoUtils {
    public static final double EARTH_RADIUS_KM = 6371.0;
    public static final double METERS_PER_KM = 1000.0;

    private GeoUtils() {}

    /**
     * Computes great-circle distance in kilometres between two WGS-84 coordinates.
     * Clamps the intermediate Haversine term to {@code [0, 1]} for antipodal floating-point safety.
     */
    public static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double sinLat = Math.sin(dLat / 2.0);
        double sinLng = Math.sin(dLng / 2.0);
        double a = sinLat * sinLat
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * sinLng * sinLng;
        double clampedA = Math.max(0.0, Math.min(1.0, a));
        return EARTH_RADIUS_KM * 2.0 * Math.atan2(Math.sqrt(clampedA), Math.sqrt(1.0 - clampedA));
    }

    /**
     * Computes great-circle distance in metres between two WGS-84 coordinates.
     */
    public static double haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        return haversineKm(lat1, lng1, lat2, lng2) * METERS_PER_KM;
    }
}
