package com.example.pitstoppro.boundary;

import android.app.AlertDialog;
import android.content.Context;
import android.widget.Toast;

import com.example.pitstoppro.control.TripTrackingController;
import com.example.pitstoppro.entity.Trip;

/** Shared explicit confirmation dialog for deleting a recorded trip safely. */
public final class TripDeleteDialogHelper {
    private TripDeleteDialogHelper() {}

    /**
     * Shows an explicit confirmation dialog before deleting {@code trip} and recalculating the
     * vehicle's odometer.
     *
     * @param context    the hosting context used to display the dialog and toasts
     * @param trip       the trip to delete
     * @param controller the controller used to perform asynchronous deletion
     * @param onDeleted  optional callback invoked if deletion succeeds
     */
    public static void show(Context context, Trip trip, TripTrackingController controller, Runnable onDeleted) {
        if (context == null || trip == null || controller == null) return;
        new AlertDialog.Builder(context)
                .setTitle("Delete this trip?")
                .setMessage("This will remove the recorded trip, its route data and its contribution to the estimated vehicle distance. This action cannot be undone.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete Trip", (d, w) ->
                        controller.deleteTripAsync(trip.getTripId(), deleted -> {
                            if (Boolean.TRUE.equals(deleted)) {
                                Toast.makeText(context, "Trip deleted and odometer recalculated", Toast.LENGTH_SHORT).show();
                                if (onDeleted != null) onDeleted.run();
                            } else {
                                Toast.makeText(context, "Unable to delete trip", Toast.LENGTH_SHORT).show();
                            }
                        }))
                .show();
    }
}
