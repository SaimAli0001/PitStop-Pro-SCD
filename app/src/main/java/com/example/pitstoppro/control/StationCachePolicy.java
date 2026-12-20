package com.example.pitstoppro.control;

/**
 * Pure-Java caching, spatial-refresh, and exponential backoff policy for public
 * OpenStreetMap Overpass API queries. Prevents flooding public servers on every GPS fix.
 */
public class StationCachePolicy {
    public static final double DEFAULT_SEARCH_RADIUS_M = 3_000.0;
    public static final double REFRESH_DISTANCE_M = 1_000.0;
    public static final long CACHE_TTL_MS = 6L * 60L * 60_000L;
    public static final long MIN_QUERY_INTERVAL_MS = 2L * 60_000L;
    public static final long MAX_BACKOFF_MS = 30L * 60_000L;

    private boolean hasSucceeded = false;
    private double lastQueryLat = 0.0;
    private double lastQueryLng = 0.0;
    private long lastAttemptAtMs = 0L;
    private long lastSuccessAtMs = 0L;
    private int consecutiveFailures = 0;
    private long backoffUntilMs = 0L;

    public synchronized boolean shouldRefresh(double latitude, double longitude,
                                            long nowMs, boolean hasCachedData) {
        if (!RouteMapGeometry.isValidCoordinate(latitude, longitude)) {
            return false;
        }
        if (consecutiveFailures > 0 && nowMs < backoffUntilMs) {
            return false;
        }
        if (lastAttemptAtMs > 0 && (nowMs - lastAttemptAtMs) < MIN_QUERY_INTERVAL_MS) {
            return false;
        }
        if (!hasSucceeded || !hasCachedData) {
            return true;
        }
        if ((nowMs - lastSuccessAtMs) >= CACHE_TTL_MS) {
            return true;
        }
        double movedMeters = LocationSampleFilter.haversineKm(
                lastQueryLat, lastQueryLng, latitude, longitude) * 1000.0;
        return movedMeters >= REFRESH_DISTANCE_M;
    }

    public synchronized void markAttempt(long nowMs) {
        lastAttemptAtMs = nowMs;
    }

    public synchronized void markSuccess(double latitude, double longitude, long nowMs) {
        hasSucceeded = true;
        lastQueryLat = latitude;
        lastQueryLng = longitude;
        lastAttemptAtMs = nowMs;
        lastSuccessAtMs = nowMs;
        consecutiveFailures = 0;
        backoffUntilMs = 0L;
    }

    public synchronized void markFailure(long nowMs) {
        lastAttemptAtMs = nowMs;
        consecutiveFailures++;
        long shift = Math.min(5, Math.max(0, consecutiveFailures - 1));
        long backoff = Math.min(MAX_BACKOFF_MS, MIN_QUERY_INTERVAL_MS << shift);
        backoffUntilMs = nowMs + backoff;
    }

    /** Backwards-compatible alias for markSuccess. */
    public synchronized void markQueried(double latitude, double longitude, long nowMs) {
        markSuccess(latitude, longitude, nowMs);
    }

    public synchronized void reset() {
        hasSucceeded = false;
        lastQueryLat = 0.0;
        lastQueryLng = 0.0;
        lastAttemptAtMs = 0L;
        lastSuccessAtMs = 0L;
        consecutiveFailures = 0;
        backoffUntilMs = 0L;
    }

    public synchronized long getLastQueryAtMs() {
        return lastSuccessAtMs > 0 ? lastSuccessAtMs : lastAttemptAtMs;
    }

    public synchronized int getConsecutiveFailures() {
        return consecutiveFailures;
    }

    public synchronized long getBackoffUntilMs() {
        return backoffUntilMs;
    }
}
