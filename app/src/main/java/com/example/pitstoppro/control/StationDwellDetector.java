package com.example.pitstoppro.control;

import androidx.annotation.Nullable;

import com.example.pitstoppro.service.StationLookupProvider;

import java.util.HashMap;
import java.util.Map;

/**
 * Pure-Java station proximity &amp; 5-second dwell detector.
 * Distinguishes slow station approaches (&lt;= 7 km/h) from genuine stationary refueling stops
 * (&lt;= 2.5 km/h across &gt;= 3 valid GPS samples spanning &gt;= 5s within 75m of a station),
 * preventing pass-by false triggers, GPS jitter/teleports, and duplicate prompts.
 */
public class StationDwellDetector {
    public static final float STATION_SEARCH_RADIUS_M = 500f;
    public static final float STATION_PROXIMITY_RADIUS_M = 75f;
    public static final float STATION_APPROACH_SPEED_MAX_KMH = 7.0f;
    public static final float STATIONARY_SPEED_THRESHOLD_KMH = 2.5f;
    public static final long STATION_DWELL_DURATION_MS = 5_000L;
    public static final int MIN_STATION_DWELL_SAMPLES = 3;
    public static final float MAX_STATION_FIX_ACCURACY_M = 35f;
    public static final double MAX_STATIONARY_DISPLACEMENT_M = 20.0;

    public static final double STATION_RADIUS_METERS = STATION_PROXIMITY_RADIUS_M;
    public static final double MAX_STOPPED_SPEED_KMH = STATIONARY_SPEED_THRESHOLD_KMH;
    public static final long MIN_DWELL_MILLIS = STATION_DWELL_DURATION_MS;
    public static final long COOLDOWN_MILLIS = 30L * 60_000L;
    public static final long SNOOZE_MILLIS = 5L * 60_000L;

    /** Current station proximity and dwell monitoring state. */
    public enum WatchState {
        IDLE,
        APPROACHING,
        DWELLING,
        PROMPTED_COOLDOWN
    }

    /** Outcome of evaluating a single GPS fix against nearby petrol stations. */
    public static final class EvaluationResult {
        public final WatchState state;
        @Nullable public final StationLookupProvider.StationInfo triggeredStation;
        @Nullable public final StationLookupProvider.StationInfo watchedStation;
        public final double proximityMeters;
        public final long dwellDurationMs;
        public final int validDwellSamples;
        public final String rejectionReason;

        /**
         * Creates a station dwell evaluation result.
         *
         * @param state             resulting {@link WatchState}
         * @param triggeredStation  station that met the dwell trigger threshold, or {@code null}
         * @param watchedStation    station currently being tracked or cooled down, or {@code null}
         * @param proximityMeters   distance to the station in meters, or {@code -1.0} if none
         * @param dwellDurationMs   accumulated stationary dwell duration in milliseconds
         * @param validDwellSamples count of stationary samples accumulated at the anchor
         * @param rejectionReason   diagnostic reason when no prompt fired, or empty string
         */
        public EvaluationResult(WatchState state,
                                @Nullable StationLookupProvider.StationInfo triggeredStation,
                                @Nullable StationLookupProvider.StationInfo watchedStation,
                                double proximityMeters,
                                long dwellDurationMs,
                                int validDwellSamples,
                                String rejectionReason) {
            this.state = state;
            this.triggeredStation = triggeredStation;
            this.watchedStation = watchedStation;
            this.proximityMeters = proximityMeters;
            this.dwellDurationMs = dwellDurationMs;
            this.validDwellSamples = validDwellSamples;
            this.rejectionReason = rejectionReason != null ? rejectionReason : "";
        }
    }

    private WatchState watchState = WatchState.IDLE;
    private String currentPlaceId = null;
    private String currentPlaceName = "";
    private long dwellStartedAtMs = -1L;
    private int validDwellSamples = 0;
    private double anchorLat = 0.0;
    private double anchorLng = 0.0;
    private long lastFixTimestampMs = -1L;
    private LocationSampleFilter.Sample lastValidSample = null;
    private final Map<String, Long> suppressedUntilMs = new HashMap<>();

    /**
     * Evaluates a timestamped GPS fix for station approach and stationary refueling dwell.
     * Triggers a prompt once at least {@link #MIN_STATION_DWELL_SAMPLES} samples span
     * {@link #STATION_DWELL_DURATION_MS} within {@link #STATION_PROXIMITY_RADIUS_M} at
     * {@link #STATIONARY_SPEED_THRESHOLD_KMH} or slower, then applies {@link #COOLDOWN_MILLIS}.
     *
     * @param latitude       latitude in decimal degrees
     * @param longitude      longitude in decimal degrees
     * @param speedKmh       measured speed in km/h
     * @param accuracyMeters horizontal accuracy radius in meters
     * @param fixTimestampMs fix timestamp in epoch milliseconds
     * @param provider       station lookup provider, or {@code null}
     * @return {@link EvaluationResult} describing updated state and any triggered station
     */
    public EvaluationResult evaluateFix(double latitude,
                                        double longitude,
                                        double speedKmh,
                                        float accuracyMeters,
                                        long fixTimestampMs,
                                        @Nullable StationLookupProvider provider) {
        if (provider == null) {
            resetCurrentDwell();
            return new EvaluationResult(WatchState.IDLE, null, null, -1.0, 0L, 0, "no_provider");
        }
        if (lastFixTimestampMs > 0 && fixTimestampMs < lastFixTimestampMs) {
            return new EvaluationResult(watchState, null, null, -1.0,
                    getCurrentDwellDurationMs(lastFixTimestampMs), validDwellSamples, "out_of_order_fix");
        }
        if (accuracyMeters <= 0f || accuracyMeters > MAX_STATION_FIX_ACCURACY_M) {
            return new EvaluationResult(watchState, null, null, -1.0,
                    dwellStartedAtMs >= 0 ? Math.max(0L, fixTimestampMs - dwellStartedAtMs) : 0L,
                    validDwellSamples, "poor_accuracy");
        }
        if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                || !Double.isFinite(speedKmh) || speedKmh < 0.0) {
            return new EvaluationResult(watchState, null, null, -1.0, 0L, validDwellSamples, "invalid_fix");
        }

        LocationSampleFilter.Sample sample = new LocationSampleFilter.Sample(
                latitude, longitude, accuracyMeters, speedKmh, fixTimestampMs);
        if (lastValidSample != null && fixTimestampMs > lastValidSample.timestampMs) {
            double stepKm = LocationSampleFilter.haversineKm(
                    lastValidSample.latitude, lastValidSample.longitude, latitude, longitude);
            double dtHours = Math.max(1L, fixTimestampMs - lastValidSample.timestampMs) / 3_600_000.0;
            if ((stepKm / dtHours) > LocationSampleFilter.MAX_IMPLIED_SPEED_KMH) {
                return new EvaluationResult(watchState, null, null, -1.0,
                        getCurrentDwellDurationMs(fixTimestampMs), validDwellSamples, "teleport_jump");
            }
        }
        lastFixTimestampMs = fixTimestampMs;
        lastValidSample = sample;

        if (speedKmh > STATION_APPROACH_SPEED_MAX_KMH) {
            resetCurrentDwell();
            return new EvaluationResult(WatchState.IDLE, null, null, -1.0, 0L, 0, "passing_speed");
        }

        StationLookupProvider.StationInfo station =
                provider.findNearestStation(latitude, longitude, STATION_PROXIMITY_RADIUS_M);
        if (station == null) {
            resetCurrentDwell();
            return new EvaluationResult(WatchState.IDLE, null, null, -1.0, 0L, 0, "outside_proximity");
        }

        Long until = suppressedUntilMs.get(station.placeId);
        if (until != null && fixTimestampMs < until) {
            resetCurrentDwell();
            return new EvaluationResult(WatchState.PROMPTED_COOLDOWN, null, station,
                    station.distanceMeters, 0L, 0, "station_cooldown_active");
        }

        // Approaching at 2.5 - 7.0 km/h: enter station watch without starting stationary timer yet.
        if (speedKmh > STATIONARY_SPEED_THRESHOLD_KMH) {
            if (!station.placeId.equals(currentPlaceId)) {
                currentPlaceId = station.placeId;
                currentPlaceName = station.name;
            }
            dwellStartedAtMs = -1L;
            validDwellSamples = 0;
            watchState = WatchState.APPROACHING;
            return new EvaluationResult(WatchState.APPROACHING, null, station,
                    station.distanceMeters, 0L, 0, "approaching_not_stationary");
        }

        // Stationary (<= 2.5 km/h) inside station proximity
        if (!station.placeId.equals(currentPlaceId) || dwellStartedAtMs < 0) {
            currentPlaceId = station.placeId;
            currentPlaceName = station.name;
            dwellStartedAtMs = fixTimestampMs;
            validDwellSamples = 1;
            anchorLat = latitude;
            anchorLng = longitude;
            watchState = WatchState.DWELLING;
            return new EvaluationResult(WatchState.DWELLING, null, station,
                    station.distanceMeters, 0L, validDwellSamples, "dwell_started");
        }

        double driftMeters = LocationSampleFilter.haversineKm(
                anchorLat, anchorLng, latitude, longitude) * 1000.0;
        if (driftMeters > MAX_STATIONARY_DISPLACEMENT_M) {
            dwellStartedAtMs = fixTimestampMs;
            validDwellSamples = 1;
            anchorLat = latitude;
            anchorLng = longitude;
            watchState = WatchState.DWELLING;
            return new EvaluationResult(WatchState.DWELLING, null, station,
                    station.distanceMeters, 0L, validDwellSamples, "reanchored_movement");
        }

        validDwellSamples++;
        long dwellMs = Math.max(0L, fixTimestampMs - dwellStartedAtMs);
        watchState = WatchState.DWELLING;
        if (validDwellSamples >= MIN_STATION_DWELL_SAMPLES && dwellMs >= STATION_DWELL_DURATION_MS) {
            suppressedUntilMs.put(station.placeId, fixTimestampMs + COOLDOWN_MILLIS);
            resetCurrentDwell();
            watchState = WatchState.PROMPTED_COOLDOWN;
            return new EvaluationResult(WatchState.PROMPTED_COOLDOWN, station, station,
                    station.distanceMeters, dwellMs, MIN_STATION_DWELL_SAMPLES, "");
        }
        return new EvaluationResult(WatchState.DWELLING, null, station,
                station.distanceMeters, dwellMs, validDwellSamples, "awaiting_dwell_threshold");
    }

    /**
     * Convenience wrapper over {@link #evaluateFix(double, double, double, float, long, StationLookupProvider)}
     * assuming 10 m horizontal accuracy.
     *
     * @param latitude  latitude in decimal degrees
     * @param longitude longitude in decimal degrees
     * @param speedKmh  measured speed in km/h
     * @param nowMillis fix timestamp in epoch milliseconds
     * @param provider  station lookup provider
     * @return triggered {@link StationLookupProvider.StationInfo}, or {@code null} if not triggered
     */
    @Nullable
    public StationLookupProvider.StationInfo evaluate(double latitude,
                                                      double longitude,
                                                      double speedKmh,
                                                      long nowMillis,
                                                      StationLookupProvider provider) {
        EvaluationResult res = evaluateFix(latitude, longitude, speedKmh, 10f, nowMillis, provider);
        return res.triggeredStation;
    }

    /**
     * Suppresses prompts for the given station for {@link #SNOOZE_MILLIS} and clears any active dwell for it.
     *
     * @param placeId   provider place identifier
     * @param nowMillis current timestamp in epoch milliseconds
     */
    public void snoozeStation(String placeId, long nowMillis) {
        if (placeId != null) {
            suppressedUntilMs.put(placeId, nowMillis + SNOOZE_MILLIS);
        }
        if (placeId != null && placeId.equals(currentPlaceId)) {
            resetCurrentDwell();
        }
    }

    /**
     * Suppresses prompts for the given station for {@link #COOLDOWN_MILLIS} after dismissal and clears active dwell for it.
     *
     * @param placeId   provider place identifier
     * @param nowMillis current timestamp in epoch milliseconds
     */
    public void markDeclined(String placeId, long nowMillis) {
        if (placeId != null) {
            suppressedUntilMs.put(placeId, nowMillis + COOLDOWN_MILLIS);
        }
        if (placeId != null && placeId.equals(currentPlaceId)) {
            resetCurrentDwell();
        }
    }

    /** Resets the current station watch state, anchor coordinates, and dwell sample counters. */
    public void resetCurrentDwell() {
        watchState = WatchState.IDLE;
        currentPlaceId = null;
        currentPlaceName = "";
        dwellStartedAtMs = -1L;
        validDwellSamples = 0;
        anchorLat = 0.0;
        anchorLng = 0.0;
    }

    /** @return current {@link WatchState} */
    public WatchState getWatchState() {
        return watchState;
    }

    /** @return {@code true} when state is {@link WatchState#APPROACHING} or {@link WatchState#DWELLING} */
    public boolean isStationWatchActive() {
        return watchState == WatchState.APPROACHING || watchState == WatchState.DWELLING;
    }

    /** @return place ID of the station currently being watched, or empty string */
    public String getCurrentPlaceId() {
        return currentPlaceId != null ? currentPlaceId : "";
    }

    /** @return display name of the station currently being watched, or empty string */
    public String getCurrentPlaceName() {
        return currentPlaceName != null ? currentPlaceName : "";
    }

    /** @return epoch millisecond timestamp when stationary dwell started, or {@code -1} */
    public long getDwellStartedAtMs() {
        return dwellStartedAtMs;
    }

    private long getCurrentDwellDurationMs(long nowMs) {
        return dwellStartedAtMs >= 0 ? Math.max(0L, nowMs - dwellStartedAtMs) : 0L;
    }
}
