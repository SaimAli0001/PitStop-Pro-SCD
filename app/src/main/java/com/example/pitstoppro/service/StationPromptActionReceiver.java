package com.example.pitstoppro.service;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.annotation.VisibleForTesting;
import androidx.core.app.NotificationManagerCompat;

import com.example.pitstoppro.boundary.FuelActivity;
import com.example.pitstoppro.control.AutoDriveDiagnostics;
import com.example.pitstoppro.control.StationDwellDetector;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.SettingsRepository;
import com.example.pitstoppro.entity.PendingStationEvent;
import com.example.pitstoppro.utils.Constants;

/**
 * Handles inline notification actions from the Petrol Station Dwell Prompt
 * ("Yes, refuelled", "No, didn't refuel", "Later") cleanly.
 */
public class StationPromptActionReceiver extends BroadcastReceiver {
    public static final String ACTION_YES_REFUELLED = "com.example.pitstoppro.action.STATION_YES";
    public static final String ACTION_NO_DECLINED = "com.example.pitstoppro.action.STATION_NO";
    public static final String ACTION_LATER_SNOOZE = "com.example.pitstoppro.action.STATION_LATER";

    public static final String EXTRA_STATION_PLACE_ID = "extra_station_place_id";
    public static final String EXTRA_STATION_NAME = "extra_station_name";
    public static final String EXTRA_VEHICLE_ID = "extra_station_vehicle_id";
    public static final String EXTRA_STATION_EVENT_ID = Constants.EXTRA_STATION_EVENT_ID;
    public static final String EXTRA_STATION_DB_ID = Constants.EXTRA_STATION_DB_ID;
    public static final String EXTRA_STATION_TRIP_ID = Constants.EXTRA_STATION_TRIP_ID;
    public static final String EXTRA_EVENT_TIMESTAMP = Constants.EXTRA_STATION_EVENT_TS;

    /** Delegate handling user actions dispatched from the petrol station dwell notification. */
    public interface ActionHandler {
        /**
         * Handles confirmation that the user refuelled at the prompted station.
         *
         * @param placeId station place identifier
         * @param stationName station display name
         * @param vehicleId associated vehicle ID, or {@code -1} if unspecified
         */
        void onYesRefuelled(String placeId, String stationName, long vehicleId);

        /**
         * Handles dismissal indicating the user did not refuel.
         *
         * @param placeId station place identifier
         */
        void onNoDeclined(String placeId);

        /**
         * Handles snoozing the station prompt for later.
         *
         * @param placeId station place identifier
         */
        void onLaterSnoozed(String placeId);
    }

    /**
     * Captures the active lifecycle generation and delegates handling to
     * {@link #handleIntentForGeneration(Context, Intent, long)}.
     *
     * @param context broadcast context
     * @param intent broadcast intent carrying the action and station extras
     */
    @Override
    public void onReceive(Context context, Intent intent) {
        final long capturedGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        handleIntentForGeneration(context, intent, capturedGen);
    }

    /**
     * Validates the lifecycle generation, merges missing extras from any persisted
     * {@link PendingStationEvent}, cancels the station prompt notification, and routes the action.
     *
     * @param context Android context
     * @param intent intent containing the station prompt action and extras
     * @param capturedGen lifecycle generation captured on receipt
     * @return {@code true} if the action was recognized and handled; {@code false} otherwise
     */
    @VisibleForTesting
    public static boolean handleIntentForGeneration(Context context, Intent intent, long capturedGen) {
        if (context == null || intent == null || intent.getAction() == null) return false;
        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return false;
        RepositoryProvider.init(context);

        String action = intent.getAction();
        String placeId = intent.getStringExtra(EXTRA_STATION_PLACE_ID);
        String stationName = intent.getStringExtra(EXTRA_STATION_NAME);
        long vehicleId = intent.getLongExtra(EXTRA_VEHICLE_ID, -1L);
        String eventId = intent.getStringExtra(EXTRA_STATION_EVENT_ID);
        long stationDbId = intent.getLongExtra(EXTRA_STATION_DB_ID, -1L);
        long tripId = intent.getLongExtra(EXTRA_STATION_TRIP_ID, -1L);
        long eventTs = intent.getLongExtra(EXTRA_EVENT_TIMESTAMP, -1L);

        SettingsRepository settings = RepositoryProvider.get().getSettings();
        PendingStationEvent persisted = settings.getPendingStationEvent();
        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return false;
        if (persisted != null) {
            if ((placeId == null || placeId.isEmpty()) && !persisted.placeId.isEmpty()) {
                placeId = persisted.placeId;
            }
            if ((stationName == null || stationName.isEmpty()) && !persisted.stationName.isEmpty()) {
                stationName = persisted.stationName;
            }
            if (vehicleId <= 0 && persisted.vehicleId > 0) {
                vehicleId = persisted.vehicleId;
            }
            if ((eventId == null || eventId.isEmpty()) && !persisted.eventId.isEmpty()) {
                eventId = persisted.eventId;
            }
            if (stationDbId <= 0 && persisted.stationId != null && persisted.stationId > 0) {
                stationDbId = persisted.stationId;
            }
            if (tripId <= 0 && persisted.tripId > 0) {
                tripId = persisted.tripId;
            }
            if (eventTs <= 0 && persisted.detectedAtMs > 0) {
                eventTs = persisted.detectedAtMs;
            }
        }

        final String finalEventId = eventId != null ? eventId : "";
        final long finalStationDbId = stationDbId;
        final long finalTripId = tripId;
        final long finalEventTs = eventTs;

        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return false;
        NotificationManagerCompat.from(context).cancel(NotificationHelper.STATION_PROMPT_NOTIFICATION_ID);
        AutoDriveDiagnostics.logD(AutoDriveDiagnostics.TAG_NOTIFICATION,
                "stationAction=" + action + " placeId=" + (placeId != null ? placeId : "none"));

        return routeAction(action, placeId, stationName, vehicleId, new ActionHandler() {
            @Override
            public void onYesRefuelled(String pid, String name, long vehId) {
                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                if (pid != null && !pid.isEmpty()) {
                    settings.snoozeStationPrompt(pid, StationDwellDetector.COOLDOWN_MILLIS);
                }
                Intent fuelIntent = new Intent(context, FuelActivity.class);
                fuelIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                fuelIntent.putExtra(Constants.EXTRA_FROM_STATION_PROMPT, true);
                if (name != null && !name.trim().isEmpty()) {
                    fuelIntent.putExtra(Constants.EXTRA_PREFILL_STATION, name.trim());
                }
                if (pid != null) {
                    fuelIntent.putExtra(EXTRA_STATION_PLACE_ID, pid);
                }
                if (vehId > 0) {
                    fuelIntent.putExtra(EXTRA_VEHICLE_ID, vehId);
                }
                if (!finalEventId.isEmpty()) {
                    fuelIntent.putExtra(EXTRA_STATION_EVENT_ID, finalEventId);
                }
                if (finalStationDbId > 0) {
                    fuelIntent.putExtra(EXTRA_STATION_DB_ID, finalStationDbId);
                }
                if (finalTripId > 0) {
                    fuelIntent.putExtra(EXTRA_STATION_TRIP_ID, finalTripId);
                }
                if (finalEventTs > 0) {
                    fuelIntent.putExtra(EXTRA_EVENT_TIMESTAMP, finalEventTs);
                }
                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                context.startActivity(fuelIntent);
            }

            @Override
            public void onNoDeclined(String pid) {
                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                if (pid != null && !pid.isEmpty()) {
                    settings.snoozeStationPrompt(pid, StationDwellDetector.COOLDOWN_MILLIS);
                }
                settings.clearPendingStationEvent();
            }

            @Override
            public void onLaterSnoozed(String pid) {
                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                if (pid != null && !pid.isEmpty()) {
                    settings.snoozeStationPrompt(pid, StationDwellDetector.SNOOZE_MILLIS);
                }
                settings.markPendingStationSnoozed(pid, true);
            }
        });
    }

    /**
     * Dispatches a station prompt action string to the corresponding {@link ActionHandler} method.
     *
     * @param action intent action string
     * @param placeId station place identifier
     * @param stationName station display name
     * @param vehicleId associated vehicle ID
     * @param handler target callback handler
     * @return {@code true} if the action was recognized and dispatched; {@code false} otherwise
     */
    public static boolean routeAction(String action, String placeId, String stationName,
                                      long vehicleId, ActionHandler handler) {
        if (action == null || handler == null) return false;
        if (ACTION_YES_REFUELLED.equals(action)) {
            handler.onYesRefuelled(placeId, stationName, vehicleId);
            return true;
        }
        if (ACTION_NO_DECLINED.equals(action)) {
            handler.onNoDeclined(placeId);
            return true;
        }
        if (ACTION_LATER_SNOOZE.equals(action)) {
            handler.onLaterSnoozed(placeId);
            return true;
        }
        return false;
    }
}
