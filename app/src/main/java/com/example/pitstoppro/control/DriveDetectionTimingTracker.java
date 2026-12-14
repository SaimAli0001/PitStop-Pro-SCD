package com.example.pitstoppro.control;

import android.util.Log;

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

    public synchronized void markActivityTransition(String activityLabel, long nowMs) {
        lastActivityLabel = activityLabel == null ? "" : activityLabel;
        activityTransitionMs = nowMs;
        if (cycleAnchorMs < 0) {
            cycleAnchorMs = nowMs;
        }
        logEvent("activity_transition=" + lastActivityLabel
                + " anchorElapsedMs=" + elapsedSinceAnchor(nowMs));
    }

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

    public synchronized void markCandidatePersisted(long tripId, long nowMs) {
        candidatePersistedMs = nowMs;
        logEvent("candidate_persisted tripId=" + tripId
                + " sinceCandidateMs=" + diff(candidatePersistedMs, candidateDetectedMs));
    }

    public synchronized void markNotificationPosted(long tripId, boolean posted, long nowMs) {
        notificationPostedMs = nowMs;
        logEvent("notification_posted tripId=" + tripId
                + " posted=" + posted
                + " candidateToPostMs=" + diff(notificationPostedMs, candidateDetectedMs)
                + " totalTriggerToPostMs=" + getElapsedFromTriggerToNotificationMs());
    }

    public synchronized long getElapsedFromFirstSpeedToCandidateMs() {
        return diff(candidateDetectedMs, firstValidSpeedMs);
    }

    public synchronized long getElapsedFromCandidateToNotificationMs() {
        return diff(notificationPostedMs, candidateDetectedMs);
    }

    public synchronized long getElapsedFromTriggerToNotificationMs() {
        long triggerMs = firstValidSpeedMs >= 0 ? firstValidSpeedMs : cycleAnchorMs;
        return diff(notificationPostedMs, triggerMs);
    }

    public synchronized long getActivityTransitionMs() { return activityTransitionMs; }
    public synchronized long getFirstLocationMs() { return firstLocationMs; }
    public synchronized long getFirstValidSpeedMs() { return firstValidSpeedMs; }
    public synchronized long getCandidateDetectedMs() { return candidateDetectedMs; }
    public synchronized long getCandidatePersistedMs() { return candidatePersistedMs; }
    public synchronized long getNotificationPostedMs() { return notificationPostedMs; }

    private long elapsedSinceAnchor(long nowMs) {
        return diff(nowMs, cycleAnchorMs);
    }

    private static long diff(long endMs, long startMs) {
        if (endMs < 0 || startMs < 0 || endMs < startMs) return -1L;
        return endMs - startMs;
    }

    public static void logStage(String msg) {
        logEvent(msg);
    }

    private static void logEvent(String msg) {
        try {
            Log.i(TAG, msg);
        } catch (Throwable ignored) {
            // Pure-JVM unit tests without Android Log mock fall through silently.
        }
    }
}
