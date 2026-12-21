package com.example.pitstoppro.service;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import com.example.pitstoppro.boundary.AutoTripVehicleConfirmationActivity;
import com.example.pitstoppro.control.AutoDriveDiagnostics;
import com.example.pitstoppro.control.VehicleAssociationPolicy;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.VehicleRepository;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.MainThreadHelper;

import java.util.List;

/**
 * Handles Android notification actions ("Yes, I'm driving", "No, not driving", "Later")
 * for automatic driving candidate trips cleanly from the expanded system notification shade.
 */
public class AutoTripPromptReceiver extends BroadcastReceiver {
    public static final String ACTION_AUTO_YES = "com.example.pitstoppro.action.AUTO_TRIP_YES";
    public static final String ACTION_AUTO_NO = "com.example.pitstoppro.action.AUTO_TRIP_NO";
    public static final String ACTION_AUTO_LATER = "com.example.pitstoppro.action.AUTO_TRIP_LATER";
    public static final String EXTRA_TRIP_ID = "extra_auto_trip_id";
    public static final String EXTRA_NOTIFICATION_ID = "extra_auto_notif_id";

    /** Delegate handling user actions dispatched from the auto-drive prompt notification. */
    public interface ActionHandler {
        /**
         * Handles user confirmation that they are driving the candidate trip.
         *
         * @param tripId candidate trip ID
         */
        void onConfirm(long tripId);

        /**
         * Handles user rejection of the candidate trip as non-driving.
         *
         * @param tripId candidate trip ID
         */
        void onReject(long tripId);

        /**
         * Handles user deferral of the candidate trip decision for later review.
         *
         * @param tripId candidate trip ID
         */
        void onDefer(long tripId);
    }

    /**
     * Cancels the prompt notification and routes confirm, reject, or defer actions for the
     * candidate trip, resolving vehicle selection requirements asynchronously on confirmation.
     *
     * @param context broadcast context
     * @param intent broadcast intent carrying the action, trip ID, and notification ID extras
     */
    @Override
    public void onReceive(Context context, Intent intent) {
        final long capturedGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        if (context == null || intent == null || intent.getAction() == null) return;
        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
        RepositoryProvider.init(context);

        long tripId = intent.getLongExtra(EXTRA_TRIP_ID, -1L);
        int notifId = intent.getIntExtra(
                EXTRA_NOTIFICATION_ID, NotificationHelper.getAutoDrivePromptNotificationId(tripId));
        String action = intent.getAction();

        NotificationHelper.cancelNotificationById(context, notifId);
        AutoDriveDiagnostics.logD(AutoDriveDiagnostics.TAG_NOTIFICATION,
                "actionReceived=" + action + " candidateTripId=" + tripId + " notifId=" + notifId);

        if (tripId <= 0) return;

        routeAction(action, tripId, new ActionHandler() {
            @Override
            public void onConfirm(long id) {
                final PendingResult asyncResult = goAsync();
                PitStopDatabase.DB_EXECUTOR.execute(() -> {
                    try {
                        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                            return;
                        }
                        VehicleRepository vehRepo = RepositoryProvider.get().getVehicles();
                        List<Vehicle> activeGarage = vehRepo.getGarageVehiclesSync();
                        VehicleAssociationPolicy.VehicleSelectionMode mode =
                                VehicleAssociationPolicy.resolveSelectionMode(activeGarage.size());

                        if (mode == VehicleAssociationPolicy.VehicleSelectionMode.ZERO_VEHICLES) {
                            MainThreadHelper.post(() -> {
                                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                                Toast.makeText(
                                        context.getApplicationContext(),
                                        "Please add a vehicle first before confirming a trip",
                                        Toast.LENGTH_LONG).show();
                            });
                            return;
                        }
                        if (mode == VehicleAssociationPolicy.VehicleSelectionMode.MULTIPLE_VEHICLES) {
                            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                            // Never confirm without explicit vehicle selection when multiple vehicles exist.
                            Intent chooseIntent = new Intent(context, AutoTripVehicleConfirmationActivity.class);
                            chooseIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                            chooseIntent.putExtra(Constants.EXTRA_TRIP_ID, id);
                            chooseIntent.putExtra(EXTRA_NOTIFICATION_ID, notifId);
                            context.startActivity(chooseIntent);
                            return;
                        }

                        // SINGLE_VEHICLE: check whether original trip vehicle was archived before auto-confirming.
                        Trip trip = RepositoryProvider.get().getTrips().getTripByIdSync(id);
                        VehicleAssociationPolicy.VehicleResolutionResult origRes = trip != null
                                ? vehRepo.resolveVehicleExplicitlySync(trip.getVehicleId())
                                : VehicleAssociationPolicy.VehicleResolutionResult.notFound(-1L);
                        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                        if (!VehicleAssociationPolicy.shouldBypassVehicleChooser(activeGarage.size(), origRes.status)) {
                            Intent chooseIntent = new Intent(context, AutoTripVehicleConfirmationActivity.class);
                            chooseIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                            chooseIntent.putExtra(Constants.EXTRA_TRIP_ID, id);
                            chooseIntent.putExtra(EXTRA_NOTIFICATION_ID, notifId);
                            context.startActivity(chooseIntent);
                            return;
                        }

                        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                        long singleVehicleId = activeGarage.get(0).getVehicleId();
                        if (TripTrackingService.isMonitoringOrTracking()) {
                            TripTrackingService.confirmCandidateWithVehicle(context, id, singleVehicleId);
                        } else {
                            RepositoryProvider.get().getTrips()
                                    .confirmPendingTripForVehicleSync(id, singleVehicleId);
                        }
                    } finally {
                        if (asyncResult != null) asyncResult.finish();
                    }
                });
            }

            @Override
            public void onReject(long id) {
                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                if (TripTrackingService.isMonitoringOrTracking()) {
                    TripTrackingService.sendCandidateDecision(
                            context, TripTrackingService.ACTION_REJECT_CANDIDATE, id);
                } else {
                    PitStopDatabase.DB_EXECUTOR.execute(() -> {
                        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                        RepositoryProvider.get().getTrips().discardCandidateTripSync(id);
                    });
                }
            }

            @Override
            public void onDefer(long id) {
                if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) return;
                if (TripTrackingService.isMonitoringOrTracking()) {
                    TripTrackingService.sendCandidateDecision(
                            context, TripTrackingService.ACTION_DEFER_CANDIDATE, id);
                }
            }
        });
    }

    /**
     * Dispatches an auto-drive notification action string to the corresponding {@link ActionHandler} method.
     *
     * @param action intent action string
     * @param tripId candidate trip ID (must be positive)
     * @param handler target callback handler
     * @return {@code true} if the action was recognized and dispatched; {@code false} otherwise
     */
    public static boolean routeAction(String action, long tripId, ActionHandler handler) {
        if (action == null || tripId <= 0 || handler == null) return false;
        if (ACTION_AUTO_YES.equals(action)) {
            handler.onConfirm(tripId);
            return true;
        }
        if (ACTION_AUTO_NO.equals(action)) {
            handler.onReject(tripId);
            return true;
        }
        if (ACTION_AUTO_LATER.equals(action)) {
            handler.onDefer(tripId);
            return true;
        }
        return false;
    }
}
