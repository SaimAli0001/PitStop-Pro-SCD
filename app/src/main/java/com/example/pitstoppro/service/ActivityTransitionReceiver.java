package com.example.pitstoppro.service;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.example.pitstoppro.control.AutoDriveDetector;
import com.example.pitstoppro.control.AutoDriveDiagnostics;
import com.example.pitstoppro.control.DriveDetectionTimingTracker;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.VehicleRepository;
import com.google.android.gms.location.ActivityTransition;
import com.google.android.gms.location.ActivityTransitionEvent;
import com.google.android.gms.location.ActivityTransitionResult;
import com.google.android.gms.location.DetectedActivity;

/**
 * Receives ActivityTransition events, updates diagnostic state, and routes activity signals
 * into TripTrackingService for speed-verified automatic driving detection.
 */
public class ActivityTransitionReceiver extends BroadcastReceiver {
    private static volatile AutoDriveDetector.ActivityState sLastDetectedActivity =
            AutoDriveDetector.ActivityState.UNKNOWN;
    private static volatile long sLastTransitionAtMs = 0L;

    public static AutoDriveDetector.ActivityState getLastDetectedActivity() {
        return sLastDetectedActivity;
    }

    public static long getLastTransitionAtMs() {
        return sLastTransitionAtMs;
    }

    public static void resetState() {
        sLastDetectedActivity = AutoDriveDetector.ActivityState.UNKNOWN;
        sLastTransitionAtMs = 0L;
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null || !ActivityTransitionResult.hasResult(intent)) {
            return;
        }
        if (!AppLifecycleQuiesceCoordinator.canStartBackgroundWork()) {
            return;
        }
        RepositoryProvider.init(context);
        if (!RepositoryProvider.get().getSettings().isAutoTripTracking()) {
            return;
        }
        final long capturedGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        ActivityTransitionResult result = ActivityTransitionResult.extractResult(intent);
        if (result == null) return;

        long now = System.currentTimeMillis();
        for (ActivityTransitionEvent event : result.getTransitionEvents()) {
            AutoDriveDetector.ActivityState mapped = mapTransition(event);
            String label = formatTransitionLabel(event);
            sLastDetectedActivity = mapped;
            sLastTransitionAtMs = now;
            AutoDriveDiagnostics.recordActivityTransition(label, mapped, now);

            TripTrackingService.sendActivityUpdate(context.getApplicationContext(), mapped);

            boolean isEnter = event.getTransitionType() == ActivityTransition.ACTIVITY_TRANSITION_ENTER;
            if ((mapped == AutoDriveDetector.ActivityState.IN_VEHICLE
                    || mapped == AutoDriveDetector.ActivityState.ON_BICYCLE) && isEnter) {
                DriveDetectionTimingTracker.logStage("receiver_transition=" + label);
                final Context appCtx = context.getApplicationContext();
                PitStopDatabase.DB_EXECUTOR.execute(() -> {
                    if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                        return;
                    }
                    VehicleRepository.LightweightVehicleSummary summary =
                            RepositoryProvider.get().getVehicles().getLightweightActiveVehicleSummarySync();
                    if (summary.activeVehicleId <= 0) {
                        AutoDriveDiagnostics.recordServiceStartError(
                                "Cannot start auto monitor: no active vehicle", System.currentTimeMillis());
                        return;
                    }
                    if (!TripTrackingService.isMonitoringOrTracking()) {
                        TripTrackingService.startAutoMonitor(appCtx, summary.activeVehicleId, mapped);
                    }
                });
            }
        }
    }

    private static String formatTransitionLabel(ActivityTransitionEvent event) {
        String dir = event.getTransitionType() == ActivityTransition.ACTIVITY_TRANSITION_ENTER ? "ENTER" : "EXIT";
        switch (event.getActivityType()) {
            case DetectedActivity.IN_VEHICLE:
                return "IN_VEHICLE " + dir;
            case DetectedActivity.ON_BICYCLE:
                return "ON_BICYCLE " + dir;
            case DetectedActivity.ON_FOOT:
                return "ON_FOOT " + dir;
            case DetectedActivity.WALKING:
                return "WALKING " + dir;
            case DetectedActivity.RUNNING:
                return "RUNNING " + dir;
            case DetectedActivity.STILL:
                return "STILL " + dir;
            default:
                return "ACTIVITY_" + event.getActivityType() + " " + dir;
        }
    }

    private static AutoDriveDetector.ActivityState mapTransition(ActivityTransitionEvent event) {
        int type = event.getActivityType();
        boolean isEnter = event.getTransitionType() == ActivityTransition.ACTIVITY_TRANSITION_ENTER;
        switch (type) {
            case DetectedActivity.IN_VEHICLE:
                return isEnter ? AutoDriveDetector.ActivityState.IN_VEHICLE : AutoDriveDetector.ActivityState.UNKNOWN;
            case DetectedActivity.ON_BICYCLE:
                return isEnter ? AutoDriveDetector.ActivityState.ON_BICYCLE : AutoDriveDetector.ActivityState.UNKNOWN;
            case DetectedActivity.ON_FOOT:
                return isEnter ? AutoDriveDetector.ActivityState.ON_FOOT : AutoDriveDetector.ActivityState.UNKNOWN;
            case DetectedActivity.WALKING:
                return isEnter ? AutoDriveDetector.ActivityState.WALKING : AutoDriveDetector.ActivityState.UNKNOWN;
            case DetectedActivity.RUNNING:
                return isEnter ? AutoDriveDetector.ActivityState.RUNNING : AutoDriveDetector.ActivityState.UNKNOWN;
            case DetectedActivity.STILL:
                return isEnter ? AutoDriveDetector.ActivityState.STILL : AutoDriveDetector.ActivityState.UNKNOWN;
            default:
                return AutoDriveDetector.ActivityState.UNKNOWN;
        }
    }
}
