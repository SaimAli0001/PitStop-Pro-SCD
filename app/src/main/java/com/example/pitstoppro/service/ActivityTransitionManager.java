package com.example.pitstoppro.service;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.core.content.ContextCompat;

import com.example.pitstoppro.control.AutoDriveDiagnostics;
import com.google.android.gms.location.ActivityRecognition;
import com.google.android.gms.location.ActivityTransition;
import com.google.android.gms.location.ActivityTransitionRequest;
import com.google.android.gms.location.DetectedActivity;

import java.util.Arrays;
import java.util.List;

/**
 * Registers/unregisters Google Play Services ActivityTransition updates (ENTER and EXIT)
 * across vehicle, bicycle, walking, running, on-foot, and still states with explicit
 * success/failure callbacks and diagnostic logging.
 */
public final class ActivityTransitionManager {
    private static final int REQUEST_CODE = 6201;
    private static volatile Runnable sUnregisterObserverForTesting;

    /**
     * Installs an optional test observer invoked whenever {@link #unregister(Context)} runs.
     *
     * @param observer callback to run during unregister, or {@code null} to clear
     */
    @VisibleForTesting
    public static void setUnregisterObserverForTesting(@Nullable Runnable observer) {
        sUnregisterObserverForTesting = observer;
    }

    /**
     * Checks whether a previously captured lifecycle generation is still active.
     *
     * @param capturedGen generation token obtained from {@link AppLifecycleQuiesceCoordinator#currentGeneration()}
     * @return {@code true} if no quiesce or epoch advance has invalidated {@code capturedGen}
     */
    @VisibleForTesting
    public static boolean isRegistrationGenerationActive(long capturedGen) {
        return AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen);
    }

    /**
     * Handles a Play Services registration success callback, immediately unregistering if the
     * lifecycle generation was invalidated while the request was in flight.
     *
     * @param context Android context used to unregister stale transitions
     * @param capturedGen lifecycle generation captured before issuing the request
     * @param callback optional listener receiving the final registration outcome
     */
    @VisibleForTesting
    public static void handleRegistrationSuccess(Context context, long capturedGen, RegistrationCallback callback) {
        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
            unregister(context);
            if (callback != null) {
                callback.onRegistrationResult(false, "Cancelled by lifecycle reset or restore");
            }
            return;
        }
        recordRegistrationOutcome(true, true, null);
        if (callback != null) callback.onRegistrationResult(true, "Registration succeeded");
    }

    /** Callback invoked after attempting to register Activity Recognition transitions. */
    public interface RegistrationCallback {
        /**
         * Reports the outcome of an Activity Recognition transition registration attempt.
         *
         * @param success {@code true} if transitions were registered successfully
         * @param statusDetail human-readable status or error message
         */
        void onRegistrationResult(boolean success, String statusDetail);
    }

    private ActivityTransitionManager() {}

    /**
     * Checks whether the app holds {@code ACTIVITY_RECOGNITION} permission (always {@code true}
     * prior to Android 10 / API 29).
     *
     * @param context Android context for permission lookup
     * @return {@code true} if transition updates are permitted; {@code false} if {@code context} is {@code null} or denied
     */
    public static boolean hasActivityRecognitionPermission(Context context) {
        if (context == null) return false;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true;
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Requests Activity Recognition transition updates if permission is granted and no lifecycle
     * quiesce is active, without a caller callback.
     *
     * @param context Android context used to register with Play Services
     */
    public static void registerIfPermitted(Context context) {
        registerIfPermitted(context, null);
    }

    /**
     * Requests ENTER and EXIT Activity Recognition transition updates across supported activity
     * types when permission is granted and the lifecycle generation remains active.
     *
     * @param context Android context used to register with Play Services
     * @param callback optional listener receiving the synchronous rejection or async Play Services result
     */
    public static void registerIfPermitted(Context context, RegistrationCallback callback) {
        final long capturedGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        long now = System.currentTimeMillis();
        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
            String detail = "Lifecycle reset or restore in progress";
            recordRegistrationOutcome(false, false, detail);
            if (callback != null) callback.onRegistrationResult(false, detail);
            return;
        }
        if (context == null) {
            recordRegistrationOutcome(false, false, "Context was null");
            if (callback != null) callback.onRegistrationResult(false, "Context was null");
            return;
        }
        if (!hasActivityRecognitionPermission(context)) {
            String detail = "ACTIVITY_RECOGNITION permission not granted";
            recordRegistrationOutcome(false, false, detail);
            if (callback != null) callback.onRegistrationResult(false, detail);
            return;
        }

        List<ActivityTransition> transitions = Arrays.asList(
                transition(DetectedActivity.IN_VEHICLE, ActivityTransition.ACTIVITY_TRANSITION_ENTER),
                transition(DetectedActivity.IN_VEHICLE, ActivityTransition.ACTIVITY_TRANSITION_EXIT),
                transition(DetectedActivity.ON_BICYCLE, ActivityTransition.ACTIVITY_TRANSITION_ENTER),
                transition(DetectedActivity.ON_BICYCLE, ActivityTransition.ACTIVITY_TRANSITION_EXIT),
                transition(DetectedActivity.ON_FOOT, ActivityTransition.ACTIVITY_TRANSITION_ENTER),
                transition(DetectedActivity.ON_FOOT, ActivityTransition.ACTIVITY_TRANSITION_EXIT),
                transition(DetectedActivity.WALKING, ActivityTransition.ACTIVITY_TRANSITION_ENTER),
                transition(DetectedActivity.WALKING, ActivityTransition.ACTIVITY_TRANSITION_EXIT),
                transition(DetectedActivity.RUNNING, ActivityTransition.ACTIVITY_TRANSITION_ENTER),
                transition(DetectedActivity.RUNNING, ActivityTransition.ACTIVITY_TRANSITION_EXIT),
                transition(DetectedActivity.STILL, ActivityTransition.ACTIVITY_TRANSITION_ENTER),
                transition(DetectedActivity.STILL, ActivityTransition.ACTIVITY_TRANSITION_EXIT)
        );
        ActivityTransitionRequest request = new ActivityTransitionRequest(transitions);
        PendingIntent pi = buildPendingIntent(context);
        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
            if (callback != null) {
                callback.onRegistrationResult(false, "Cancelled by lifecycle reset or restore");
            }
            return;
        }
        AutoDriveDiagnostics.recordActivityRegistration("Transition registration requested", "", now);
        try {
            ActivityRecognition.getClient(context)
                    .requestActivityTransitionUpdates(request, pi)
                    .addOnSuccessListener(unused -> handleRegistrationSuccess(context, capturedGen, callback))
                    .addOnFailureListener(ex -> {
                        String msg = ex != null && ex.getMessage() != null ? ex.getMessage() : "Play Services registration failed";
                        recordRegistrationOutcome(true, false, msg);
                        if (callback != null) callback.onRegistrationResult(false, msg);
                    });
        } catch (SecurityException ex) {
            String msg = ex.getMessage() != null ? ex.getMessage() : "SecurityException requesting activity transitions";
            recordRegistrationOutcome(false, false, msg);
            if (callback != null) callback.onRegistrationResult(false, msg);
        }
    }

    /**
     * Records an Activity Recognition registration outcome in {@link AutoDriveDiagnostics}.
     *
     * @param hasPermission whether {@code ACTIVITY_RECOGNITION} permission was available
     * @param succeeded whether Play Services accepted the registration request
     * @param errorMessage optional error description when registration did not succeed
     * @return {@code true} only when {@code hasPermission} and {@code succeeded} are both {@code true}
     */
    public static boolean recordRegistrationOutcome(boolean hasPermission, boolean succeeded, String errorMessage) {
        long now = System.currentTimeMillis();
        if (!hasPermission) {
            String err = errorMessage != null && !errorMessage.isEmpty()
                    ? errorMessage : "ACTIVITY_RECOGNITION permission missing";
            AutoDriveDiagnostics.recordActivityRegistration("Registration failed", err, now);
            return false;
        }
        if (succeeded) {
            AutoDriveDiagnostics.recordActivityRegistration("Registration succeeded", "", now);
            return true;
        }
        String err = errorMessage != null && !errorMessage.isEmpty()
                ? errorMessage : "Unknown activity registration error";
        AutoDriveDiagnostics.recordActivityRegistration("Registration failed", err, now);
        return false;
    }

    private static ActivityTransition transition(int activityType, int transitionType) {
        return new ActivityTransition.Builder()
                .setActivityType(activityType)
                .setActivityTransition(transitionType)
                .build();
    }

    /**
     * Removes registered Activity Recognition transition updates when permitted, recording the
     * result in {@link AutoDriveDiagnostics} and notifying any test observer first.
     *
     * @param context Android context used to unregister from Play Services
     */
    public static void unregister(Context context) {
        if (context == null) return;
        Runnable observer = sUnregisterObserverForTesting;
        if (observer != null) {
            observer.run();
        }
        if (!hasActivityRecognitionPermission(context)) {
            AutoDriveDiagnostics.recordActivityRegistration(
                    "Unregister skipped", "ACTIVITY_RECOGNITION permission not granted", System.currentTimeMillis());
            return;
        }
        PendingIntent pi = buildPendingIntent(context);
        try {
            ActivityRecognition.getClient(context)
                    .removeActivityTransitionUpdates(pi)
                    .addOnSuccessListener(unused ->
                            AutoDriveDiagnostics.recordActivityRegistration("Unregistered", "", System.currentTimeMillis()))
                    .addOnFailureListener(ex ->
                            AutoDriveDiagnostics.recordActivityRegistration(
                                    "Unregister failed", ex.getMessage(), System.currentTimeMillis()));
        } catch (SecurityException ex) {
            AutoDriveDiagnostics.recordActivityRegistration(
                    "Unregister blocked", ex.getMessage(), System.currentTimeMillis());
        } catch (RuntimeException ex) {
            AutoDriveDiagnostics.recordActivityRegistration(
                    "Unregister blocked", ex.getMessage(), System.currentTimeMillis());
        }
    }

    private static PendingIntent buildPendingIntent(Context context) {
        Intent intent = new Intent(context, ActivityTransitionReceiver.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            flags |= PendingIntent.FLAG_MUTABLE;
        }
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags);
    }
}
