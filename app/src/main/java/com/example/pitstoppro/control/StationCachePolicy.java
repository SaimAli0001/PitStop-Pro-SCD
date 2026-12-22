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

    /**
     * Decides whether nearby station data should be re-queried based on coordinate validity,
     * failure backoff, minimum query interval, cache TTL, and spatial displacement.
     *
     * @param latitude      current latitude in decimal degrees
     * @param longitude     current longitude in decimal degrees
     * @param nowMs         current timestamp in epoch milliseconds
     * @param hasCachedData whether usable cached station records already exist
     * @return {@code true} if a fresh query should be issued
     */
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

    /**
     * Records the timestamp of an outgoing station query attempt.
     *
     * @param nowMs attempt timestamp in epoch milliseconds
     */
    public synchronized void markAttempt(long nowMs) {
        lastAttemptAtMs = nowMs;
    }

    /**
     * Records a successful station query, updating the spatial anchor and resetting failure backoff.
     *
     * @param latitude  queried latitude in decimal degrees
     * @param longitude queried longitude in decimal degrees
     * @param nowMs     completion timestamp in epoch milliseconds
     */
    public synchronized void markSuccess(double latitude, double longitude, long nowMs) {
        hasSucceeded = true;
        lastQueryLat = latitude;
        lastQueryLng = longitude;
        lastAttemptAtMs = nowMs;
        lastSuccessAtMs = nowMs;
        consecutiveFailures = 0;
        backoffUntilMs = 0L;
    }

    /**
     * Records a failed station query and schedules exponential backoff capped at {@link #MAX_BACKOFF_MS}.
     *
     * @param nowMs failure timestamp in epoch milliseconds
     */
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

    /** Resets cached query anchor, timestamps, failure count, and backoff deadline. */
    public synchronized void reset() {
        hasSucceeded = false;
        lastQueryLat = 0.0;
        lastQueryLng = 0.0;
        lastAttemptAtMs = 0L;
        lastSuccessAtMs = 0L;
        consecutiveFailures = 0;
        backoffUntilMs = 0L;
    }

    /** @return epoch millisecond timestamp of the last successful query, or last attempt if none succeeded */
    public synchronized long getLastQueryAtMs() {
        return lastSuccessAtMs > 0 ? lastSuccessAtMs : lastAttemptAtMs;
    }

    /** @return number of consecutive failed station queries since the last success or reset */
    public synchronized int getConsecutiveFailures() {
        return consecutiveFailures;
    }

    /** @return epoch millisecond timestamp until which queries are backed off, or {@code 0} */
    public synchronized long getBackoffUntilMs() {
        return backoffUntilMs;
    }
}
