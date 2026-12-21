package com.example.pitstoppro.control;

import com.example.pitstoppro.utils.PitStopLogger;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Thread-safe diagnostic recorder and Logcat helper for automatic driving detection,
 * Activity Recognition transitions, foreground service starts, and system notifications.
 * Never logs precise latitude/longitude, API keys, or personal information.
 */
public final class AutoDriveDiagnostics {
    public static final String TAG_AUTO_DRIVE = "PitStopAutoDrive";
    public static final String TAG_ACTIVITY = "PitStopActivity";
    public static final String TAG_NOTIFICATION = "PitStopNotification";
    public static final String TAG_STATION = "PitStopStation";
    public static final String TAG_TRACKING = "PitStopTracking";

    private static volatile String activityRegistrationStatus = "Not Requested";
    private static volatile String activityRegistrationError = "";
    private static volatile String lastActivityTransition = "None";
    private static volatile AutoDriveDetector.ActivityState lastActivityState = AutoDriveDetector.ActivityState.UNKNOWN;
    private static volatile long lastActivityTransitionAtMs = 0L;

    private static volatile long lastValidGpsFixAtMs = 0L;
    private static volatile double currentGpsSpeedKmh = 0.0;
    private static volatile float lastHorizontalAccuracyM = 0f;
    private static volatile boolean hasSpeedAccuracy = false;
    private static volatile double lastSpeedAccuracyKmh = 0.0;
    private static volatile long sustainedDurationMs = 0L;
    private static volatile int consecutiveValidReadings = 0;
    private static volatile String detectorPhase = "IDLE";

    private static volatile long lastCandidateTripId = -1L;
    private static volatile String lastCandidateResult = "None";
    private static volatile String lastServiceStartError = "";

    private static volatile boolean notificationPermissionGranted = false;
    private static volatile String notificationChannelId = "pitstop_auto_drive_prompt";
    private static volatile String notificationChannelState = "Unknown";
    private static volatile String lastNotificationResult = "None";

    private static volatile String stationProviderName = "Not Initialized";
    private static volatile String lastStationLookupStatus = "None";
    private static volatile int cachedStationCount = 0;
    private static volatile String lastStationWatchDetail = "IDLE";
    private static volatile String trackingLifecycleState = "DISABLED";

    private AutoDriveDiagnostics() {}

    /** Resets all recorded diagnostic fields to their initial defaults. */
    public static void reset() {
        activityRegistrationStatus = "Not Requested";
        activityRegistrationError = "";
        lastActivityTransition = "None";
        lastActivityState = AutoDriveDetector.ActivityState.UNKNOWN;
        lastActivityTransitionAtMs = 0L;
        lastValidGpsFixAtMs = 0L;
        currentGpsSpeedKmh = 0.0;
        lastHorizontalAccuracyM = 0f;
        hasSpeedAccuracy = false;
        lastSpeedAccuracyKmh = 0.0;
        sustainedDurationMs = 0L;
        consecutiveValidReadings = 0;
        detectorPhase = "IDLE";
        lastCandidateTripId = -1L;
        lastCandidateResult = "None";
        lastServiceStartError = "";
        notificationPermissionGranted = false;
        notificationChannelId = "pitstop_auto_drive_prompt";
        notificationChannelState = "Unknown";
        lastNotificationResult = "None";
        stationProviderName = "Not Initialized";
        lastStationLookupStatus = "None";
        cachedStationCount = 0;
        lastStationWatchDetail = "IDLE";
        trackingLifecycleState = "DISABLED";
    }

    /**
     * Records the outcome of Activity Recognition registration and logs the status.
     *
     * @param status      registration state label
     * @param errorDetail optional error description, or {@code null}/empty on success
     * @param timestampMs event timestamp in epoch milliseconds
     */
    public static void recordActivityRegistration(String status, String errorDetail, long timestampMs) {
        activityRegistrationStatus = status != null ? status : "Unknown";
        activityRegistrationError = errorDetail != null ? errorDetail : "";
        String msg = String.format(Locale.US,
                "ts=%d activityRegStatus=%s err=%s",
                timestampMs, activityRegistrationStatus, activityRegistrationError.isEmpty() ? "none" : activityRegistrationError);
        if (errorDetail != null && !errorDetail.isEmpty()) {
            logW(TAG_ACTIVITY, msg);
        } else {
            logD(TAG_ACTIVITY, msg);
        }
    }

    /**
     * Records a coarsened Activity Recognition transition event.
     *
     * @param transitionLabel human-readable transition description
     * @param state           resulting activity state (defaults to {@code UNKNOWN} if {@code null})
     * @param timestampMs     event timestamp in epoch milliseconds
     */
    public static void recordActivityTransition(String transitionLabel, AutoDriveDetector.ActivityState state,
                                                long timestampMs) {
        lastActivityTransition = transitionLabel != null ? transitionLabel : "Unknown";
        lastActivityState = state != null ? state : AutoDriveDetector.ActivityState.UNKNOWN;
        lastActivityTransitionAtMs = timestampMs;
        logD(TAG_ACTIVITY, String.format(Locale.US,
                "ts=%d transition=%s lastDetectedActivity=%s",
                timestampMs, lastActivityTransition, lastActivityState.name()));
    }

    /**
     * Records the latest GPS evaluation metrics used by the automatic driving detector.
     *
     * @param timestampMs         fix timestamp in epoch milliseconds
     * @param activityState       activity classification during evaluation
     * @param speedKmh            measured speed in km/h
     * @param horizontalAccuracyM horizontal accuracy radius in meters
     * @param speedAccAvailable   whether speed accuracy was provided by the fix
     * @param speedAccuracyKmh    estimated speed accuracy in km/h
     * @param sustainedMs         elapsed sustained high-speed streak duration in milliseconds
     * @param consecutiveReadings count of consecutive valid high-speed readings
     * @param phase               detector phase label
     * @param candidateTripId     active candidate trip ID, or {@code -1} if none
     * @param validFix            whether the fix passed validity checks
     */
    public static void recordGpsEvaluation(long timestampMs, AutoDriveDetector.ActivityState activityState,
                                           double speedKmh, float horizontalAccuracyM,
                                           boolean speedAccAvailable, double speedAccuracyKmh,
                                           long sustainedMs, int consecutiveReadings,
                                           String phase, long candidateTripId, boolean validFix) {
        if (validFix) {
            lastValidGpsFixAtMs = timestampMs;
        }
        currentGpsSpeedKmh = speedKmh;
        lastHorizontalAccuracyM = horizontalAccuracyM;
        hasSpeedAccuracy = speedAccAvailable;
        lastSpeedAccuracyKmh = speedAccuracyKmh;
        sustainedDurationMs = sustainedMs;
        consecutiveValidReadings = consecutiveReadings;
        detectorPhase = phase != null ? phase : "IDLE";

        logD(TAG_AUTO_DRIVE, String.format(Locale.US,
                "ts=%d phase=%s activity=%s speed=%.1fkm/h acc=%.1fm speedAcc=%s consecutive=%d sustained=%dms candidateId=%d",
                timestampMs,
                detectorPhase,
                activityState != null ? activityState.name() : "UNKNOWN",
                speedKmh,
                horizontalAccuracyM,
                speedAccAvailable ? String.format(Locale.US, "%.1fkm/h", speedAccuracyKmh) : "n/a",
                consecutiveReadings,
                sustainedMs,
                candidateTripId));
    }

    /**
     * Records a candidate trip lifecycle event and optionally updates the detector phase.
     *
     * @param tripId      candidate trip identifier
     * @param result      outcome label for the candidate event
     * @param phase       optional new detector phase label
     * @param timestampMs event timestamp in epoch milliseconds
     */
    public static void recordCandidateEvent(long tripId, String result, String phase, long timestampMs) {
        lastCandidateTripId = tripId;
        lastCandidateResult = result != null ? result : "Unknown";
        if (phase != null) {
            detectorPhase = phase;
        }
        logD(TAG_AUTO_DRIVE, String.format(Locale.US,
                "ts=%d phase=%s candidateTripId=%d candidateResult=%s",
                timestampMs, detectorPhase, tripId, lastCandidateResult));
    }

    /**
     * Records and logs an error encountered while starting the tracking foreground service.
     *
     * @param errorDetail error description
     * @param timestampMs event timestamp in epoch milliseconds
     */
    public static void recordServiceStartError(String errorDetail, long timestampMs) {
        lastServiceStartError = errorDetail != null ? errorDetail : "";
        logE(TAG_AUTO_DRIVE, String.format(Locale.US,
                "ts=%d serviceStartError=%s", timestampMs, lastServiceStartError));
    }

    /**
     * Updates and logs the current automatic driving detector phase.
     *
     * @param phase       phase label (defaults to {@code IDLE} if {@code null})
     * @param timestampMs event timestamp in epoch milliseconds
     */
    public static void recordPhaseChange(String phase, long timestampMs) {
        detectorPhase = phase != null ? phase : "IDLE";
        logD(TAG_AUTO_DRIVE, String.format(Locale.US, "ts=%d phase=%s", timestampMs, detectorPhase));
    }

    /**
     * Records notification permission, channel state, and posting outcome for an auto-drive prompt.
     *
     * @param tripId       candidate trip ID associated with the notification
     * @param channelId    notification channel identifier, if available
     * @param permGranted  whether runtime notification permission is granted
     * @param channelState channel enablement/importance summary, if available
     * @param postResult   outcome label for posting the notification
     * @param errorDetail  optional failure description
     * @param timestampMs  event timestamp in epoch milliseconds
     */
    public static void recordNotificationResult(long tripId, String channelId, boolean permGranted,
                                                String channelState, String postResult, String errorDetail,
                                                long timestampMs) {
        notificationPermissionGranted = permGranted;
        if (channelId != null) {
            notificationChannelId = channelId;
        }
        if (channelState != null) {
            notificationChannelState = channelState;
        }
        lastNotificationResult = postResult != null ? postResult : "Unknown";

        String msg = String.format(Locale.US,
                "ts=%d candidateTripId=%d channelId=%s permGranted=%b channelState=%s postResult=%s err=%s",
                timestampMs, tripId, notificationChannelId, permGranted, notificationChannelState,
                lastNotificationResult, errorDetail != null && !errorDetail.isEmpty() ? errorDetail : "none");
        if (errorDetail != null && !errorDetail.isEmpty()) {
            logW(TAG_NOTIFICATION, msg);
        } else {
            logD(TAG_NOTIFICATION, msg);
        }
    }

    /**
     * Records the result of a nearby petrol station provider lookup.
     *
     * @param providerName name of the station data provider
     * @param success      whether the lookup succeeded
     * @param stationCount number of stations returned or cached
     * @param errorDetail  optional error description when {@code success} is {@code false}
     * @param timestampMs  event timestamp in epoch milliseconds
     */
    public static void recordStationLookup(String providerName, boolean success, int stationCount,
                                           String errorDetail, long timestampMs) {
        stationProviderName = providerName != null ? providerName : "Unknown";
        cachedStationCount = stationCount;
        lastStationLookupStatus = success
                ? "success(" + stationCount + ")"
                : "failed(" + (errorDetail != null ? errorDetail : "unknown") + ")";
        String msg = String.format(Locale.US,
                "ts=%d provider=%s lookupSuccess=%b stations=%d err=%s",
                timestampMs, stationProviderName, success, stationCount,
                errorDetail != null && !errorDetail.isEmpty() ? errorDetail : "none");
        if (success) {
            logD(TAG_STATION, msg);
        } else {
            logW(TAG_STATION, msg);
        }
    }

    /**
     * Records one petrol-station dwell evaluation snapshot without logging raw coordinates.
     *
     * @param providerName    name of the station data provider
     * @param placeId         provider station identifier, if any
     * @param proximityMeters distance to the nearest station in meters
     * @param accuracyM       GPS horizontal accuracy in meters
     * @param speedKmh        current speed in km/h
     * @param dwellDurationMs accumulated dwell time in milliseconds
     * @param dwellSamples    number of samples in the current dwell streak
     * @param stateLabel      dwell detector state label
     * @param triggered       whether a fuel-stop prompt was triggered
     * @param timestampMs     event timestamp in epoch milliseconds
     */
    public static void recordStationEvaluation(String providerName, String placeId,
                                               double proximityMeters, float accuracyM,
                                               double speedKmh, long dwellDurationMs,
                                               int dwellSamples, String stateLabel,
                                               boolean triggered, long timestampMs) {
        stationProviderName = providerName != null ? providerName : "Unknown";
        lastStationWatchDetail = String.format(Locale.US,
                "state=%s place=%s dist=%.1fm speed=%.1fkm/h acc=%.1fm dwell=%dms samples=%d triggered=%b",
                stateLabel, placeId != null && !placeId.isEmpty() ? placeId : "none",
                proximityMeters, speedKmh, accuracyM, dwellDurationMs, dwellSamples, triggered);
        logD(TAG_STATION, "ts=" + timestampMs + " " + lastStationWatchDetail);
    }

    /**
     * Records a tracking state machine lifecycle transition and its active power profile.
     *
     * @param state        tracking state label
     * @param powerProfile active location power profile label
     * @param note         optional contextual note
     * @param timestampMs  event timestamp in epoch milliseconds
     */
    public static void recordTrackingLifecycle(String state, String powerProfile, String note, long timestampMs) {
        trackingLifecycleState = (state != null ? state : "UNKNOWN")
                + " [" + (powerProfile != null ? powerProfile : "NONE") + "]";
        logD(TAG_TRACKING, String.format(Locale.US,
                "ts=%d trackingState=%s note=%s",
                timestampMs, trackingLifecycleState, note != null ? note : ""));
    }

    /** @return latest Activity Recognition registration status label */
    public static String getActivityRegistrationStatus() { return activityRegistrationStatus; }
    /** @return latest Activity Recognition registration error detail, or empty string */
    public static String getActivityRegistrationError() { return activityRegistrationError; }
    /** @return label of the most recent activity transition */
    public static String getLastActivityTransition() { return lastActivityTransition; }
    /** @return most recent coarsened {@link AutoDriveDetector.ActivityState} */
    public static AutoDriveDetector.ActivityState getLastActivityState() { return lastActivityState; }
    /** @return timestamp in epoch milliseconds of the last activity transition */
    public static long getLastActivityTransitionAtMs() { return lastActivityTransitionAtMs; }
    /** @return timestamp in epoch milliseconds of the last valid GPS fix */
    public static long getLastValidGpsFixAtMs() { return lastValidGpsFixAtMs; }
    /** @return most recently recorded GPS speed in km/h */
    public static double getCurrentGpsSpeedKmh() { return currentGpsSpeedKmh; }
    /** @return current detector phase label */
    public static String getDetectorPhase() { return detectorPhase; }
    /** @return trip ID of the most recent candidate event, or {@code -1} */
    public static long getLastCandidateTripId() { return lastCandidateTripId; }
    /** @return outcome label of the most recent candidate event */
    public static String getLastCandidateResult() { return lastCandidateResult; }
    /** @return most recent foreground service start error detail, or empty string */
    public static String getLastServiceStartError() { return lastServiceStartError; }
    /** @return {@code true} if notification permission was granted in the last check */
    public static boolean isNotificationPermissionGranted() { return notificationPermissionGranted; }
    /** @return active auto-drive notification channel ID */
    public static String getNotificationChannelId() { return notificationChannelId; }
    /** @return recorded state of the auto-drive notification channel */
    public static String getNotificationChannelState() { return notificationChannelState; }
    /** @return outcome label of the last notification post attempt */
    public static String getLastNotificationResult() { return lastNotificationResult; }

    /**
     * Builds a multi-line human-readable summary of all recorded auto-drive diagnostics.
     *
     * @return formatted diagnostic report without sensitive coordinates or secrets
     */
    public static String buildDiagnosticSummary() {
        return "Activity Registration: " + activityRegistrationStatus
                + (activityRegistrationError.isEmpty() ? "" : " (" + activityRegistrationError + ")")
                + "\nLast Activity Transition: " + lastActivityTransition
                + " [" + lastActivityState.name() + "] @ " + formatTime(lastActivityTransitionAtMs)
                + "\nLast Valid GPS Fix: " + formatTime(lastValidGpsFixAtMs)
                + String.format(Locale.US, "\nCurrent GPS Speed: %.1f km/h (acc %.1f m, speedAcc %s)",
                        currentGpsSpeedKmh, lastHorizontalAccuracyM,
                        hasSpeedAccuracy ? String.format(Locale.US, "%.1f km/h", lastSpeedAccuracyKmh) : "n/a")
                + "\nSustained Streak: " + consecutiveValidReadings + " readings / " + sustainedDurationMs + " ms"
                + "\nDetector Phase: " + detectorPhase
                + "\nTracking Machine: " + trackingLifecycleState
                + "\nStation Provider: " + stationProviderName + " (" + lastStationLookupStatus + ", cached=" + cachedStationCount + ")"
                + "\nStation Dwell: " + lastStationWatchDetail
                + "\nCandidate Result: #" + lastCandidateTripId + " (" + lastCandidateResult + ")"
                + (lastServiceStartError.isEmpty() ? "" : "\nService Start Error: " + lastServiceStartError)
                + "\nNotification Permission: " + (notificationPermissionGranted ? "Granted" : "Denied")
                + "\nNotification Channel (" + notificationChannelId + "): " + notificationChannelState
                + "\nLast Notification Result: " + lastNotificationResult;
    }

    private static String formatTime(long ms) {
        if (ms <= 0L) return "never";
        return new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(ms));
    }

    /**
     * Emits a debug log message via {@link PitStopLogger}.
     *
     * @param tag log tag
     * @param msg message text
     */
    public static void logD(String tag, String msg) {
        PitStopLogger.debug(tag, msg);
    }

    /**
     * Emits a warning log message via {@link PitStopLogger}.
     *
     * @param tag log tag
     * @param msg message text
     */
    public static void logW(String tag, String msg) {
        PitStopLogger.warn(tag, msg);
    }

    /**
     * Emits an error log message via {@link PitStopLogger}.
     *
     * @param tag log tag
     * @param msg message text
     */
    public static void logE(String tag, String msg) {
        PitStopLogger.error(tag, msg);
    }
}
