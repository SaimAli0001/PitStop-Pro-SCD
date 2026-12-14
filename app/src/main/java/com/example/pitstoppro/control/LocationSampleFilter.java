package com.example.pitstoppro.control;

/**
 * Pure-Java GPS sample filter rejecting low-accuracy points (> 35m), impossible teleportation
 * jumps (> 220 km/h implied), and sub-5m GPS jitter, while computing Haversine distances.
 */
public final class LocationSampleFilter {
    public static final float MAX_ACCURACY_METERS = 35f;
    public static final double MAX_IMPLIED_SPEED_KMH = 220.0;
    public static final double MIN_JITTER_DISTANCE_METERS = 5.0;

    public static final class Sample {
        public final double latitude;
        public final double longitude;
        public final float accuracyMeters;
        public final double speedKmh;
        public final long timestampMs;

        public Sample(double latitude, double longitude, float accuracyMeters,
                      double speedKmh, long timestampMs) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.accuracyMeters = accuracyMeters;
            this.speedKmh = speedKmh;
            this.timestampMs = timestampMs;
        }
    }

    public static final class FilterResult {
        public final boolean accepted;
        public final double deltaDistanceKm;
        public final String rejectionReason;

        private FilterResult(boolean accepted, double deltaDistanceKm, String rejectionReason) {
            this.accepted = accepted;
            this.deltaDistanceKm = deltaDistanceKm;
            this.rejectionReason = rejectionReason;
        }

        public static FilterResult accept(double deltaKm) {
            return new FilterResult(true, deltaKm, null);
        }

        public static FilterResult reject(String reason) {
            return new FilterResult(false, 0.0, reason);
        }
    }

    private LocationSampleFilter() {}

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

    public static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2.0) * Math.sin(dLng / 2.0);
        return 6371.0 * 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
    }
}
