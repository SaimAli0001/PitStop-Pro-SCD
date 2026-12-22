package com.example.pitstoppro.control;

import com.example.pitstoppro.utils.PitStopLogger;

/**
 * Pure-Java diagnostic timing tracker logging elapsed latencies across automatic
 * driving detection stages under the consistent "PitStopDriveTiming" Logcat tag.
 * Emits stage transitions cleanly without spamming per-sample GPS logs.
 */
public class DriveDetectionTimingTracker {
    public static final String TAG = "PitStopDriveTiming";

    private long cycleAnchorMs = -1L;
    private long activityTransitionMs = -1L;
    private long firstLocationMs = -1L;
    private long firstValidSpeedMs = -1L;
    private long candidateDetectedMs = -1L;
    private long candidatePersistedMs = -1L;
    private long notificationPostedMs = -1L;
    private String lastActivityLabel = "";

    /** Resets all tracked stage timestamps and the last activity label for a new detection cycle. */
    public synchronized void reset() {
        cycleAnchorMs = -1L;
        activityTransitionMs = -1L;
        firstLocationMs = -1L;
        firstValidSpeedMs = -1L;
        candidateDetectedMs = -1L;
        candidatePersistedMs = -1L;
        notificationPostedMs = -1L;
        lastActivityLabel = "";
    }

    /**
     * Records an activity recognition transition timestamp and logs elapsed time since the cycle anchor.
     *
     * @param activityLabel human-readable activity label
     * @param nowMs         transition timestamp in epoch milliseconds
     */
    public synchronized void markActivityTransition(String activityLabel, long nowMs) {
        lastActivityLabel = activityLabel == null ? "" : activityLabel;
        activityTransitionMs = nowMs;
        if (cycleAnchorMs < 0) {
            cycleAnchorMs = nowMs;
        }
        logEvent("activity_transition=" + lastActivityLabel
                + " anchorElapsedMs=" + elapsedSinceAnchor(nowMs));
    }

    /**
     * Records the first GPS location fix observed in the current cycle (ignored if already recorded).
     *
     * @param nowMs fix timestamp in epoch milliseconds
     */
    public synchronized void markFirstLocation(long nowMs) {
        if (firstLocationMs >= 0) {
            return;
        }
        firstLocationMs = nowMs;
        if (cycleAnchorMs < 0) {
            cycleAnchorMs = nowMs;
        }
        logEvent("first_location elapsedSinceAnchorMs=" + elapsedSinceAnchor(nowMs)
                + " sinceActivityMs=" + diff(firstLocationMs, activityTransitionMs));
    }

    /**
     * Records the first valid speed observation in the current cycle (ignored if already recorded).
     *
     * @param speedKmh  measured speed in km/h
     * @param accuracyM horizontal accuracy radius in meters
     * @param nowMs     observation timestamp in epoch milliseconds
     */
    public synchronized void markFirstValidSpeed(double speedKmh, float accuracyM, long nowMs) {
        if (firstValidSpeedMs >= 0) {
            return;
        }
        if (firstLocationMs < 0) {
            firstLocationMs = nowMs;
        }
        firstValidSpeedMs = nowMs;
        if (cycleAnchorMs < 0) {
            cycleAnchorMs = nowMs;
        }
        logEvent("first_valid_speedKmh=" + Math.round(speedKmh)
                + " accM=" + Math.round(accuracyM)
                + " sinceFirstLocMs=" + diff(firstValidSpeedMs, firstLocationMs)
                + " sinceActivityMs=" + diff(firstValidSpeedMs, activityTransitionMs));
    }

    /**
     * Records when a sustained high-speed candidate was detected and logs stage latencies.
     *
     * @param readings    number of consecutive valid speed readings
     * @param sustainedMs sustained streak duration in milliseconds
     * @param nowMs       detection timestamp in epoch milliseconds
     */
    public synchronized void markCandidateDetected(int readings, long sustainedMs, long nowMs) {
        candidateDetectedMs = nowMs;
        if (cycleAnchorMs < 0) {
            cycleAnchorMs = nowMs;
        }
        logEvent("candidate_detected readings=" + readings
                + " sustainedMs=" + sustainedMs
                + " sinceFirstValidSpeedMs=" + diff(candidateDetectedMs, firstValidSpeedMs)
                + " sinceAnchorMs=" + elapsedSinceAnchor(nowMs));
    }

    /**
     * Records when a detected candidate trip finished persisting to local storage.
     *
     * @param tripId persisted candidate trip identifier
     * @param nowMs  completion timestamp in epoch milliseconds
     */
    public synchronized void markCandidatePersisted(long tripId, long nowMs) {
        candidatePersistedMs = nowMs;
        logEvent("candidate_persisted tripId=" + tripId
                + " sinceCandidateMs=" + diff(candidatePersistedMs, candidateDetectedMs));
    }

    /**
     * Records when the auto-drive confirmation notification attempt completed.
     *
     * @param tripId candidate trip identifier
     * @param posted whether the notification was successfully posted
     * @param nowMs  completion timestamp in epoch milliseconds
     */
    public synchronized void markNotificationPosted(long tripId, boolean posted, long nowMs) {
        notificationPostedMs = nowMs;
        logEvent("notification_posted tripId=" + tripId
                + " posted=" + posted
                + " candidateToPostMs=" + diff(notificationPostedMs, candidateDetectedMs)
                + " totalTriggerToPostMs=" + getElapsedFromTriggerToNotificationMs());
    }

    /**
     * Returns elapsed milliseconds from the first valid speed observation to candidate detection.
     *
     * @return latency in milliseconds, or {@code -1} if unavailable or out of order
     */
    public synchronized long getElapsedFromFirstSpeedToCandidateMs() {
        return diff(candidateDetectedMs, firstValidSpeedMs);
    }

    /**
     * Returns elapsed milliseconds from candidate detection to notification posting.
     *
     * @return latency in milliseconds, or {@code -1} if unavailable or out of order
     */
    public synchronized long getElapsedFromCandidateToNotificationMs() {
        return diff(notificationPostedMs, candidateDetectedMs);
    }

    /**
     * Returns elapsed milliseconds from the trigger point (first valid speed, or cycle anchor) to notification posting.
     *
     * @return latency in milliseconds, or {@code -1} if unavailable or out of order
     */
    public synchronized long getElapsedFromTriggerToNotificationMs() {
        long triggerMs = firstValidSpeedMs >= 0 ? firstValidSpeedMs : cycleAnchorMs;
        return diff(notificationPostedMs, triggerMs);
    }

    /** @return recorded activity transition timestamp in epoch milliseconds, or {@code -1} */
    public synchronized long getActivityTransitionMs() { return activityTransitionMs; }
    /** @return recorded first location timestamp in epoch milliseconds, or {@code -1} */
    public synchronized long getFirstLocationMs() { return firstLocationMs; }
    /** @return recorded first valid speed timestamp in epoch milliseconds, or {@code -1} */
    public synchronized long getFirstValidSpeedMs() { return firstValidSpeedMs; }
    /** @return recorded candidate detection timestamp in epoch milliseconds, or {@code -1} */
    public synchronized long getCandidateDetectedMs() { return candidateDetectedMs; }
    /** @return recorded candidate persistence timestamp in epoch milliseconds, or {@code -1} */
    public synchronized long getCandidatePersistedMs() { return candidatePersistedMs; }
    /** @return recorded notification post timestamp in epoch milliseconds, or {@code -1} */
    public synchronized long getNotificationPostedMs() { return notificationPostedMs; }

    private long elapsedSinceAnchor(long nowMs) {
        return diff(nowMs, cycleAnchorMs);
    }

    private static long diff(long endMs, long startMs) {
        if (endMs < 0 || startMs < 0 || endMs < startMs) return -1L;
        return endMs - startMs;
    }

    /**
     * Logs an arbitrary stage transition message under {@link #TAG}.
     *
     * @param msg stage event description
     */
    public static void logStage(String msg) {
        logEvent(msg);
    }

    private static void logEvent(String msg) {
        PitStopLogger.info(TAG, msg);
    }
}
