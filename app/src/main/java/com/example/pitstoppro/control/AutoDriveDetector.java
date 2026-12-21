package com.example.pitstoppro.control;

/**
 * Pure-Java state machine gating automatic driving detection on sustained GPS speed,
 * horizontal/speed accuracy checks, and Android Activity Recognition classifications.
 * Prevents walking, GPS drift, and isolated speed spikes from starting automatic trips.
 */
public class AutoDriveDetector {
    public static final double AUTO_TRIP_SPEED_THRESHOLD_KMH = 10.0;
    public static final int MIN_CONSECUTIVE_SPEED_READINGS = 3;
    public static final long MIN_SUSTAINED_DURATION_MS = 2_000L;
    public static final int FAST_IN_VEHICLE_MIN_READINGS = 2;
    public static final long FAST_IN_VEHICLE_MIN_DURATION_MS = 1_200L;
    public static final float FAST_IN_VEHICLE_MAX_ACCURACY_M = 20f;
    public static final double FAST_IN_VEHICLE_MAX_SPEED_ACCURACY_KMH = 4.0;
    public static final long STALE_STILL_EXPIRY_MS = 20_000L;
    public static final double STALE_STILL_OVERRIDE_MIN_SPEED_KMH = 15.0;
    public static final float MAX_HORIZONTAL_ACCURACY_M = LocationSampleFilter.MAX_ACCURACY_METERS;
    public static final float UNKNOWN_ACTIVITY_MAX_ACCURACY_M = 25f;
    public static final double MAX_SPEED_ACCURACY_KMH = 8.0;
    public static final long REJECTION_COOLDOWN_MS = 5L * 60_000L;
    public static final double STATIONARY_SPEED_KMH = 2.5;
    public static final long STATIONARY_END_DURATION_MS = 180_000L;
    public static final long NON_VEHICLE_STATIONARY_END_DURATION_MS = 90_000L;

    /** Coarsened Activity Recognition motion state consumed by {@link AutoDriveDetector}. */
    public enum ActivityState {
        IN_VEHICLE,
        ON_BICYCLE,
        ON_FOOT,
        WALKING,
        RUNNING,
        STILL,
        UNKNOWN
    }

    /** Decision outcome indicating whether current motion evidence stays idle, monitors, or promotes driving. */
    public enum DetectionDecision {
        NONE,
        SUPPRESSED_ACTIVITY,
        TRIGGER_CANDIDATE
    }

    /** Timestamped GPS speed and accuracy observation evaluated by the auto-drive state machine. */
    public static final class SpeedObservation {
        public final double speedKmh;
        public final boolean hasSpeed;
        public final float horizontalAccuracyM;
        public final boolean hasSpeedAccuracy;
        public final double speedAccuracyKmh;
        public final long timestampMs;
        public final boolean passedSampleFilter;

        public SpeedObservation(double speedKmh, boolean hasSpeed, float horizontalAccuracyM,
                                boolean hasSpeedAccuracy, double speedAccuracyKmh,
                                long timestampMs, boolean passedSampleFilter) {
            this.speedKmh = speedKmh;
            this.hasSpeed = hasSpeed;
            this.horizontalAccuracyM = horizontalAccuracyM;
            this.hasSpeedAccuracy = hasSpeedAccuracy;
            this.speedAccuracyKmh = speedAccuracyKmh;
            this.timestampMs = timestampMs;
            this.passedSampleFilter = passedSampleFilter;
        }
    }

    private ActivityState currentActivity = ActivityState.UNKNOWN;
    private int consecutiveValidCount = 0;
    private boolean highConfidenceStreak = false;
    private long streakStartedAtMs = -1L;
    private long lastAcceptedSpeedAtMs = -1L;
    private long lastActivityChangedAtMs = -1L;
    private long cooldownUntilMs = 0L;
    private boolean sawStillAfterRejection = false;
    private long stationaryStartedAtMs = -1L;

    public static double mpsToKmh(float speedMetersPerSecond) {
        if (!Float.isFinite(speedMetersPerSecond) || speedMetersPerSecond < 0f) {
            return 0.0;
        }
        return speedMetersPerSecond * 3.6;
    }

    public void resetAll() {
        currentActivity = ActivityState.UNKNOWN;
        consecutiveValidCount = 0;
        highConfidenceStreak = false;
        streakStartedAtMs = -1L;
        lastAcceptedSpeedAtMs = -1L;
        lastActivityChangedAtMs = -1L;
        cooldownUntilMs = 0L;
        sawStillAfterRejection = false;
        stationaryStartedAtMs = -1L;
    }

    public void resetCandidateStreak() {
        consecutiveValidCount = 0;
        highConfidenceStreak = false;
        streakStartedAtMs = -1L;
        lastAcceptedSpeedAtMs = -1L;
    }

    public void resetStationaryTimer() {
        stationaryStartedAtMs = -1L;
    }

    public ActivityState getCurrentActivity() {
        return currentActivity;
    }

    public int getConsecutiveValidCount() {
        return consecutiveValidCount;
    }

    public long getLastActivityChangedAtMs() {
        return lastActivityChangedAtMs;
    }

    public long getCurrentSustainedDurationMs() {
        if (consecutiveValidCount <= 0 || streakStartedAtMs < 0 || lastAcceptedSpeedAtMs < streakStartedAtMs) {
            return 0L;
        }
        return lastAcceptedSpeedAtMs - streakStartedAtMs;
    }

    public static boolean isSuppressedActivity(ActivityState state) {
        return state == ActivityState.ON_FOOT
                || state == ActivityState.WALKING
                || state == ActivityState.RUNNING
                || state == ActivityState.STILL;
    }

    public boolean isInRejectionCooldown(long nowMs) {
        return nowMs < cooldownUntilMs;
    }

    public long getCooldownUntilMs() {
        return cooldownUntilMs;
    }

    public void restoreCooldownUntilMs(long untilMs) {
        if (untilMs > this.cooldownUntilMs) {
            this.cooldownUntilMs = untilMs;
        }
    }

    public void onActivityChanged(ActivityState newState, long nowMs) {
        ActivityState resolved = newState != null ? newState : ActivityState.UNKNOWN;
        this.currentActivity = resolved;
        this.lastActivityChangedAtMs = nowMs;
        if (isSuppressedActivity(resolved)) {
            resetCandidateStreak();
            if (resolved == ActivityState.STILL && isInRejectionCooldown(nowMs)) {
                sawStillAfterRejection = true;
            }
        } else if (resolved == ActivityState.IN_VEHICLE && sawStillAfterRejection) {
            // A genuine stationary gap followed by a fresh IN_VEHICLE transition clears old rejection cooldown.
            cooldownUntilMs = 0L;
            sawStillAfterRejection = false;
        }
    }

    public void onCandidateRejected(long nowMs) {
        cooldownUntilMs = nowMs + REJECTION_COOLDOWN_MS;
        sawStillAfterRejection = false;
        resetCandidateStreak();
        resetStationaryTimer();
    }

    public boolean requiresConfirmationForCurrentActivity() {
        // Every automatic candidate requires explicit user confirmation regardless of vehicle vs bicycle.
        return true;
    }

    /**
     * Expires a stale cached STILL state (older than 20s) when GPS reports genuine vehicle speed (>= 15 km/h)
     * with tight horizontal accuracy, falling back to UNKNOWN without suppressing WALKING, RUNNING, or ON_FOOT.
     */
    public boolean expireStaleStillIfDriving(double speedKmh, boolean hasSpeed, float accuracyM, long nowMs) {
        if (currentActivity != ActivityState.STILL || lastActivityChangedAtMs <= 0) {
            return false;
        }
        if ((nowMs - lastActivityChangedAtMs) < STALE_STILL_EXPIRY_MS) {
            return false;
        }
        if (!hasSpeed || !Double.isFinite(speedKmh) || speedKmh < STALE_STILL_OVERRIDE_MIN_SPEED_KMH
                || speedKmh > LocationSampleFilter.MAX_IMPLIED_SPEED_KMH) {
            return false;
        }
        if (accuracyM <= 0f || accuracyM > UNKNOWN_ACTIVITY_MAX_ACCURACY_M) {
            return false;
        }
        currentActivity = ActivityState.UNKNOWN;
        lastActivityChangedAtMs = nowMs;
        resetCandidateStreak();
        return true;
    }

    public DetectionDecision evaluateCandidate(SpeedObservation obs) {
        if (obs == null) {
            resetCandidateStreak();
            return DetectionDecision.NONE;
        }
        if (isInRejectionCooldown(obs.timestampMs)) {
            resetCandidateStreak();
            return DetectionDecision.NONE;
        }
        if (isSuppressedActivity(currentActivity)) {
            resetCandidateStreak();
            return DetectionDecision.SUPPRESSED_ACTIVITY;
        }
        if (!obs.hasSpeed || !obs.passedSampleFilter) {
            resetCandidateStreak();
            return DetectionDecision.NONE;
        }

        float maxAcc = currentActivity == ActivityState.UNKNOWN
                ? UNKNOWN_ACTIVITY_MAX_ACCURACY_M
                : MAX_HORIZONTAL_ACCURACY_M;
        if (obs.horizontalAccuracyM <= 0f || obs.horizontalAccuracyM > maxAcc) {
            resetCandidateStreak();
            return DetectionDecision.NONE;
        }

        if (!Double.isFinite(obs.speedKmh)
                || obs.speedKmh < AUTO_TRIP_SPEED_THRESHOLD_KMH
                || obs.speedKmh > LocationSampleFilter.MAX_IMPLIED_SPEED_KMH) {
            resetCandidateStreak();
            return DetectionDecision.NONE;
        }

        if (obs.hasSpeedAccuracy) {
            if (!Double.isFinite(obs.speedAccuracyKmh)
                    || obs.speedAccuracyKmh < 0.0
                    || obs.speedAccuracyKmh > MAX_SPEED_ACCURACY_KMH
                    || (obs.speedKmh - obs.speedAccuracyKmh) < 5.0) {
                resetCandidateStreak();
                return DetectionDecision.NONE;
            }
        }

        boolean obsHighConfidence = currentActivity == ActivityState.IN_VEHICLE
                && obs.hasSpeedAccuracy
                && obs.speedAccuracyKmh >= 0.0
                && obs.speedAccuracyKmh <= FAST_IN_VEHICLE_MAX_SPEED_ACCURACY_KMH
                && obs.horizontalAccuracyM <= FAST_IN_VEHICLE_MAX_ACCURACY_M
                && obs.speedKmh >= AUTO_TRIP_SPEED_THRESHOLD_KMH;

        if (consecutiveValidCount == 0 || (lastAcceptedSpeedAtMs > 0 && obs.timestampMs < lastAcceptedSpeedAtMs)) {
            consecutiveValidCount = 1;
            streakStartedAtMs = obs.timestampMs;
            highConfidenceStreak = obsHighConfidence;
        } else {
            consecutiveValidCount++;
            highConfidenceStreak = highConfidenceStreak && obsHighConfidence;
        }
        lastAcceptedSpeedAtMs = obs.timestampMs;

        long spanMs = streakStartedAtMs >= 0 ? (obs.timestampMs - streakStartedAtMs) : 0L;
        if (highConfidenceStreak
                && consecutiveValidCount >= FAST_IN_VEHICLE_MIN_READINGS
                && spanMs >= FAST_IN_VEHICLE_MIN_DURATION_MS) {
            return DetectionDecision.TRIGGER_CANDIDATE;
        }
        if (consecutiveValidCount >= MIN_CONSECUTIVE_SPEED_READINGS && spanMs >= MIN_SUSTAINED_DURATION_MS) {
            return DetectionDecision.TRIGGER_CANDIDATE;
        }
        return DetectionDecision.NONE;
    }

    /**
     * Evaluates whether an ongoing automatic trip has stopped long enough to finalize.
     * Tolerates normal traffic stops and brief low-speed pauses.
     */
    public boolean shouldEndTrip(SpeedObservation obs) {
        if (obs == null) return false;
        if (obs.horizontalAccuracyM <= 0f || obs.horizontalAccuracyM > MAX_HORIZONTAL_ACCURACY_M) {
            return false;
        }
        double effectiveSpeed = obs.hasSpeed ? obs.speedKmh : 0.0;
        if (effectiveSpeed >= STATIONARY_SPEED_KMH && obs.speedKmh >= AUTO_TRIP_SPEED_THRESHOLD_KMH * 0.5) {
            stationaryStartedAtMs = -1L;
            return false;
        }
        boolean nonVehicleNow = currentActivity == ActivityState.STILL
                || currentActivity == ActivityState.ON_FOOT
                || currentActivity == ActivityState.WALKING
                || currentActivity == ActivityState.RUNNING;
        if (effectiveSpeed < STATIONARY_SPEED_KMH) {
            if (stationaryStartedAtMs < 0) {
                stationaryStartedAtMs = obs.timestampMs;
                return false;
            }
            long thresholdMs = nonVehicleNow ? NON_VEHICLE_STATIONARY_END_DURATION_MS : STATIONARY_END_DURATION_MS;
            return (obs.timestampMs - stationaryStartedAtMs) >= thresholdMs;
        }
        return false;
    }
}
