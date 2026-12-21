package com.example.pitstoppro.control;

import com.example.pitstoppro.entity.LocationSample;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure-Java route geometry and bounds calculator built strictly from persisted/recorded
 * LocationSample GPS coordinates. Never fabricates coordinates, street names, or map points.
 */
public final class RouteMapGeometry {

    /** Immutable geographic coordinate point with associated recorded speed. */
    public static final class GeoPoint {
        public final double latitude;
        public final double longitude;
        public final double speedKmh;

        /**
         * Creates a geographic point on a recorded route.
         *
         * @param latitude  latitude in decimal degrees
         * @param longitude longitude in decimal degrees
         * @param speedKmh  recorded speed in km/h
         */
        public GeoPoint(double latitude, double longitude, double speedKmh) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.speedKmh = speedKmh;
        }
    }

    private final List<GeoPoint> points;
    private final double minLat;
    private final double maxLat;
    private final double minLng;
    private final double maxLng;

    private RouteMapGeometry(List<GeoPoint> points,
                             double minLat, double maxLat,
                             double minLng, double maxLng) {
        this.points = Collections.unmodifiableList(points);
        this.minLat = minLat;
        this.maxLat = maxLat;
        this.minLng = minLng;
        this.maxLng = maxLng;
    }

    /**
     * Builds route geometry and bounding extents from valid recorded {@link LocationSample} entries,
     * discarding null entries, out-of-range coordinates, and {@code (0, 0)}.
     *
     * @param samples recorded location samples
     * @return immutable {@link RouteMapGeometry}
     */
    public static RouteMapGeometry fromSamples(List<LocationSample> samples) {
        if (samples == null || samples.isEmpty()) {
            return new RouteMapGeometry(Collections.emptyList(), 0, 0, 0, 0);
        }
        List<GeoPoint> valid = new ArrayList<>();
        double minLa = Double.MAX_VALUE;
        double maxLa = -Double.MAX_VALUE;
        double minLn = Double.MAX_VALUE;
        double maxLn = -Double.MAX_VALUE;

        for (LocationSample s : samples) {
            if (s == null) continue;
            double lat = s.getLatitude();
            double lng = s.getLongitude();
            if (!isValidCoordinate(lat, lng)) continue;
            valid.add(new GeoPoint(lat, lng, s.getSpeedKmh()));
            if (lat < minLa) minLa = lat;
            if (lat > maxLa) maxLa = lat;
            if (lng < minLn) minLn = lng;
            if (lng > maxLn) maxLn = lng;
        }
        if (valid.isEmpty()) {
            return new RouteMapGeometry(Collections.emptyList(), 0, 0, 0, 0);
        }
        return new RouteMapGeometry(valid, minLa, maxLa, minLn, maxLn);
    }

    /**
     * Validates that a coordinate pair is finite, within WGS84 bounds, and not the {@code (0, 0)} null-island sentinel.
     *
     * @param lat latitude in decimal degrees
     * @param lng longitude in decimal degrees
     * @return {@code true} if the coordinate is valid
     */
    public static boolean isValidCoordinate(double lat, double lng) {
        if (!Double.isFinite(lat) || !Double.isFinite(lng)) return false;
        if (lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0) return false;
        return !(lat == 0.0 && lng == 0.0);
    }

    /** @return {@code true} if no valid route points are present */
    public boolean isEmpty() {
        return points.isEmpty();
    }

    /** @return {@code true} if exactly one valid route point is present */
    public boolean hasSinglePoint() {
        return points.size() == 1;
    }

    /** @return {@code true} if at least two valid route points form a polyline */
    public boolean hasRoute() {
        return points.size() >= 2;
    }

    /** @return number of valid points retained in this geometry */
    public int getPointCount() {
        return points.size();
    }

    /** @return unmodifiable ordered list of valid {@link GeoPoint} entries */
    public List<GeoPoint> getPoints() {
        return points;
    }

    /** @return first recorded point, or {@code null} if empty */
    public GeoPoint getStartPoint() {
        return points.isEmpty() ? null : points.get(0);
    }

    /** @return last recorded point, or {@code null} if empty */
    public GeoPoint getEndPoint() {
        return points.isEmpty() ? null : points.get(points.size() - 1);
    }

    /** @return minimum latitude across retained points, or {@code 0} when empty */
    public double getMinLat() { return minLat; }
    /** @return maximum latitude across retained points, or {@code 0} when empty */
    public double getMaxLat() { return maxLat; }
    /** @return minimum longitude across retained points, or {@code 0} when empty */
    public double getMinLng() { return minLng; }
    /** @return maximum longitude across retained points, or {@code 0} when empty */
    public double getMaxLng() { return maxLng; }

    /** @return {@code true} if there are at least two points spanning non-zero latitude or longitude */
    public boolean hasDistinctBounds() {
        return points.size() >= 2 && (maxLat > minLat || maxLng > minLng);
    }

    /** Returns ordered `[longitude, latitude]` pairs suitable for GeoJSON LineString. */
    public List<double[]> toLngLatCoordinates() {
        if (points.isEmpty()) return Collections.emptyList();
        List<double[]> coords = new ArrayList<>(points.size());
        for (GeoPoint p : points) {
            coords.add(new double[]{p.longitude, p.latitude});
        }
        return Collections.unmodifiableList(coords);
    }
}
