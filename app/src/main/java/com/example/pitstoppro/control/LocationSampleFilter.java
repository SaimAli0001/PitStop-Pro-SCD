package com.example.pitstoppro.control;

import com.example.pitstoppro.utils.GeoUtils;

/**
 * Pure-Java GPS sample filter rejecting low-accuracy points (> 35m), impossible teleportation
 * jumps (> 220 km/h implied), and sub-5m GPS jitter, while computing Haversine distances.
 */
public final class LocationSampleFilter {
    public static final float MAX_ACCURACY_METERS = 35f;
    public static final double MAX_IMPLIED_SPEED_KMH = 220.0;
    public static final double MIN_JITTER_DISTANCE_METERS = 5.0;

    /** Candidate GPS fix evaluated for accuracy, implied speed jumps, and sub-5m jitter. */
    public static final class Sample {
        public final double latitude;
        public final double longitude;
        public final float accuracyMeters;
        public final double speedKmh;
        public final long timestampMs;

        /**
         * Creates a GPS sample for filtering.
         *
         * @param latitude       latitude in decimal degrees
         * @param longitude      longitude in decimal degrees
         * @param accuracyMeters horizontal accuracy radius in meters
         * @param speedKmh       reported speed in km/h
         * @param timestampMs    sample timestamp in epoch milliseconds
         */
        public Sample(double latitude, double longitude, float accuracyMeters,
                      double speedKmh, long timestampMs) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.accuracyMeters = accuracyMeters;
            this.speedKmh = speedKmh;
            this.timestampMs = timestampMs;
        }
    }

    /** Decision returned by {@link LocationSampleFilter} indicating acceptance, delta km, or rejection reason. */
    public static final class FilterResult {
        public final boolean accepted;
        public final double deltaDistanceKm;
        public final String rejectionReason;

        private FilterResult(boolean accepted, double deltaDistanceKm, String rejectionReason) {
            this.accepted = accepted;
            this.deltaDistanceKm = deltaDistanceKm;
            this.rejectionReason = rejectionReason;
        }

        /**
         * Creates an accepted filter result carrying the delta distance from the previous sample.
         *
         * @param deltaKm incremental distance in kilometers
         * @return accepted {@link FilterResult}
         */
        public static FilterResult accept(double deltaKm) {
            return new FilterResult(true, deltaKm, null);
        }

        /**
         * Creates a rejected filter result carrying a machine-readable reason code.
         *
         * @param reason rejection reason code
         * @return rejected {@link FilterResult}
         */
        public static FilterResult reject(String reason) {
            return new FilterResult(false, 0.0, reason);
        }
    }

    private LocationSampleFilter() {}

    /**
     * Evaluates a candidate GPS fix against coordinate validity, horizontal accuracy ({@link #MAX_ACCURACY_METERS}),
     * minimum jitter threshold ({@link #MIN_JITTER_DISTANCE_METERS}), and implied teleportation speed
     * ({@link #MAX_IMPLIED_SPEED_KMH}).
     *
     * @param previousAccepted prior accepted sample, or {@code null} for the first point
     * @param candidate        candidate GPS sample to evaluate
     * @return acceptance result with incremental distance, or rejection reason
     */
    public static FilterResult evaluate(Sample previousAccepted, Sample candidate) {
        if (candidate == null) {
            return FilterResult.reject("null_sample");
        }
        if (!Double.isFinite(candidate.latitude) || !Double.isFinite(candidate.longitude)
                || candidate.latitude < -90.0 || candidate.latitude > 90.0
                || candidate.longitude < -180.0 || candidate.longitude > 180.0) {
            return FilterResult.reject("invalid_coordinates");
        }
        if (candidate.accuracyMeters <= 0f || candidate.accuracyMeters > MAX_ACCURACY_METERS) {
            return FilterResult.reject("accuracy_too_low");
        }
        if (previousAccepted == null) {
            return FilterResult.accept(0.0);
        }

        double deltaKm = haversineKm(
                previousAccepted.latitude, previousAccepted.longitude,
                candidate.latitude, candidate.longitude
        );
        double deltaMeters = deltaKm * 1000.0;
        if (deltaMeters < MIN_JITTER_DISTANCE_METERS) {
            return FilterResult.reject("jitter_below_threshold");
        }

        long dtMs = Math.max(1L, candidate.timestampMs - previousAccepted.timestampMs);
        double dtHours = dtMs / 3_600_000.0;
        double impliedSpeedKmh = deltaKm / dtHours;
        if (impliedSpeedKmh > MAX_IMPLIED_SPEED_KMH) {
            return FilterResult.reject("teleport_jump");
        }

        return FilterResult.accept(deltaKm);
    }

    /**
     * Computes great-circle distance in kilometers between two latitude/longitude points using {@link GeoUtils}.
     *
     * @param lat1 first point latitude in decimal degrees
     * @param lng1 first point longitude in decimal degrees
     * @param lat2 second point latitude in decimal degrees
     * @param lng2 second point longitude in decimal degrees
     * @return distance in kilometers
     */
    public static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        return GeoUtils.haversineKm(lat1, lng1, lat2, lng2);
    }
}
