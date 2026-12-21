package com.example.pitstoppro.boundary;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.pitstoppro.R;
import com.example.pitstoppro.boundary.view.PitStopRouteMapView;
import com.example.pitstoppro.control.TripTrackingController;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.TripStatus;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.service.TripTrackingService;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.FormatUtils;
import com.example.pitstoppro.utils.TripSourceFormatter;
import com.example.pitstoppro.utils.UiInsetsHelper;

import java.util.Collections;
import java.util.List;

/**
 * SCD Trip Boundary Activity implementing Trip Route Details &amp; Distance Correction
 * when opened with {@link Constants#EXTRA_TRIP_ID} (or as {@link TripDetailsActivity}),
 * and Live Active Trip tracking ({@link TripsFragment}) otherwise, via {@link TripTrackingController}.
 */
public class TripActivity extends AppCompatActivity {
    private static final String TAG_TRIPS_FRAGMENT = "scd_trip_fragment";
    private final TripTrackingController controller = new TripTrackingController();

    private boolean routeDetailMode = false;
    private long tripId = -1L;
    private Trip currentTrip;
    private Vehicle currentTripVehicle;
    private List<Vehicle> otherVehicles = Collections.emptyList();
    private View tvEmpty;
    private View scrollContent;
    private View btnChangeVehicle;
    private TextView tvDate;
    private TextView tvVehicleName;
    private TextView tvSourceBadge;
    private TextView tvStartBadge;
    private TextView tvEndBadge;
    private TextView tvEstDistance;
    private TextView tvDuration;
    private TextView tvStartEndTime;
    private TextView tvAvgSpeed;
    private TextView tvBeforeOdo;
    private TextView tvAfterOdo;
    private PitStopRouteMapView tripPreviewMap;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        controller.ensureInitialized(this);
        tripId = getIntent().getLongExtra(Constants.EXTRA_TRIP_ID, -1L);
        routeDetailMode = tripId > 0 || (this instanceof TripDetailsActivity);

        if (!routeDetailMode) {
            setContentView(R.layout.activity_boundary_host);
            UiInsetsHelper.setupEdgeToEdge(this, findViewById(R.id.boundary_host_root));
            if (getSupportFragmentManager().findFragmentByTag(TAG_TRIPS_FRAGMENT) == null) {
                getSupportFragmentManager()
                        .beginTransaction()
                        .replace(R.id.boundary_fragment_container, new TripsFragment(), TAG_TRIPS_FRAGMENT)
                        .commitNowAllowingStateLoss();
            }
            return;
        }

        setContentView(R.layout.activity_trip_details);
        View root = findViewById(R.id.tripDetailsRoot);
        UiInsetsHelper.setupEdgeToEdge(this, root, findViewById(R.id.bottomNavRoot));
        BottomNavHelper.setupForDetailActivity(this, root, Constants.TAB_TRIPS);

        tvEmpty = findViewById(R.id.tvTripDetailsEmpty);
        scrollContent = findViewById(R.id.scrollTripDetails);
        btnChangeVehicle = findViewById(R.id.btnChangeTripVehicle);
        tvDate = findViewById(R.id.tvTripDetailsDate);
        tvVehicleName = findViewById(R.id.tvTripVehicleName);
        tvSourceBadge = findViewById(R.id.tvTripSourceBadge);
        tvStartBadge = findViewById(R.id.tvTripStartBadge);
        tvEndBadge = findViewById(R.id.tvTripEndBadge);
        tvEstDistance = findViewById(R.id.tvTripEstDistance);
        tvDuration = findViewById(R.id.tvTripJourneyDuration);
        tvStartEndTime = findViewById(R.id.tvTripStartEndTime);
        tvAvgSpeed = findViewById(R.id.tvTripAvgSpeed);
        tvBeforeOdo = findViewById(R.id.tvTripBeforeOdo);
        tvAfterOdo = findViewById(R.id.tvTripAfterOdo);
        tripPreviewMap = findViewById(R.id.tripPreviewMap);
        if (tripPreviewMap != null) {
            tripPreviewMap.onCreate(savedInstanceState);
        }

        findViewById(R.id.btnBackTripDetails).setOnClickListener(v -> finish());
        findViewById(R.id.btnCorrectTripDistance).setOnClickListener(v -> showCorrectDistanceDialog());
        if (btnChangeVehicle != null) {
            btnChangeVehicle.setOnClickListener(v -> showChangeVehicleDialog());
        }
        findViewById(R.id.btnDeleteTripDetails).setOnClickListener(v -> {
            if (currentTrip != null) {
                TripDeleteDialogHelper.show(this, currentTrip, controller, this::finish);
            }
        });

        bindData();
    }

    /**
     * Returns the controller mediating trip details, distance correction, and reassignment.
     *
     * @return the {@link TripTrackingController} instance
     */
    public TripTrackingController getTripTrackingController() {
        return controller;
    }

    /** Refreshes the trip detail view in detail mode, or rebinds the hosted {@link TripsFragment}. */
    public void showActiveTrip() {
        if (routeDetailMode) {
            bindData();
            return;
        }
        Fragment f = getSupportFragmentManager().findFragmentByTag(TAG_TRIPS_FRAGMENT);
        if (f instanceof TripsFragment && f.isAdded()) {
            ((TripsFragment) f).bindData();
        }
    }

    /**
     * Loads and renders the route details for {@code targetTripId} in-place when in detail mode,
     * or launches a new detail instance of {@link TripActivity} otherwise.
     *
     * @param targetTripId ID of the trip whose route should be displayed
     */
    public void renderRoute(long targetTripId) {
        if (routeDetailMode) {
            this.tripId = targetTripId;
            bindData();
            return;
        }
        Intent intent = new Intent(this, TripActivity.class);
        intent.putExtra(Constants.EXTRA_TRIP_ID, targetTripId);
        startActivity(intent);
    }

    /** Stops active trip tracking via {@link TripTrackingService} and refreshes the active trip UI. */
    public void endTrip() {
        TripTrackingService.stopTrip(this);
        showActiveTrip();
    }

    /** Opens {@link TripHistoryActivity}. */
    public void openTripHistory() {
        startActivity(new Intent(this, TripHistoryActivity.class));
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (tripPreviewMap != null) tripPreviewMap.onStart();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (tripPreviewMap != null) tripPreviewMap.onResume();
    }

    @Override
    protected void onPause() {
        if (tripPreviewMap != null) tripPreviewMap.onPause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (tripPreviewMap != null) tripPreviewMap.onStop();
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (tripPreviewMap != null) tripPreviewMap.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        if (tripPreviewMap != null) {
            tripPreviewMap.onDestroy();
            tripPreviewMap = null;
        }
        super.onDestroy();
    }

    /** Forwards low-memory notifications to the embedded {@link PitStopRouteMapView}. */
    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (tripPreviewMap != null) tripPreviewMap.onLowMemory();
    }

    private void bindData() {
        if (!routeDetailMode || tvEmpty == null) return;
        controller.getTripDetailBundleAsync(tripId, bundle -> {
            if (isFinishing() || bundle == null) return;
            Trip trip = bundle.trip;
            currentTrip = trip;
            currentTripVehicle = bundle.tripVehicle;
            otherVehicles = bundle.otherNonArchivedVehicles != null
                    ? bundle.otherNonArchivedVehicles : Collections.emptyList();
            if (trip == null) {
                tvEmpty.setVisibility(View.VISIBLE);
                scrollContent.setVisibility(View.GONE);
                tvSourceBadge.setVisibility(View.GONE);
                if (tvVehicleName != null) tvVehicleName.setVisibility(View.GONE);
                return;
            }

            tvEmpty.setVisibility(View.GONE);
            scrollContent.setVisibility(View.VISIBLE);
            tvSourceBadge.setVisibility(View.VISIBLE);

            tvDate.setText(trip.getDateLabel());
            if (tvVehicleName != null) {
                if (currentTripVehicle != null) {
                    String suffix = currentTripVehicle.isArchived() ? " (Archived)" : "";
                    tvVehicleName.setVisibility(View.VISIBLE);
                    tvVehicleName.setText("Vehicle: " + currentTripVehicle.getDisplayNameWithYear() + suffix);
                } else {
                    tvVehicleName.setVisibility(View.GONE);
                }
            }
            if (btnChangeVehicle != null) {
                boolean canReassign = trip.getStatus() == TripStatus.COMPLETED && !otherVehicles.isEmpty();
                btnChangeVehicle.setVisibility(canReassign ? View.VISIBLE : View.GONE);
            }
            tvSourceBadge.setText(TripSourceFormatter.format(trip.getSourceLabel()));
            tvStartBadge.setText("Start: " + trip.getStartLocation());
            tvEndBadge.setText("End: " + trip.getEndLocation());
            tvEstDistance.setText(FormatUtils.formatKmOneDecimal(trip.getDistanceKm()));
            tvDuration.setText(trip.getDurationLabel());
            tvStartEndTime.setText(trip.getTimeRangeLabel());
            tvAvgSpeed.setText(FormatUtils.formatDecimal1(trip.getAvgSpeedKmh()) + " km/h");
            tvBeforeOdo.setText(FormatUtils.formatKmInt(trip.getBeforeOdometerKm()));
            tvAfterOdo.setText(FormatUtils.formatKmInt(trip.getAfterOdometerKm()));
            if (tripPreviewMap != null) {
                tripPreviewMap.setRoutePoints(bundle.samples);
            }
        });
    }

    private void showCorrectDistanceDialog() {
        Trip trip = currentTrip;
        if (trip == null) return;
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setText(FormatUtils.formatDecimal1(trip.getDistanceKm()));
        input.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        int pad = Math.round(18 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(this)
                .setTitle("Correct Trip Distance (km)")
                .setMessage("Adjust the estimated distance for this trip. Your active vehicle's estimated odometer updates accordingly.")
                .setView(input)
                .setPositiveButton("Apply", (d, w) -> {
                    try {
                        double newDist = Double.parseDouble(input.getText().toString().trim());
                        if (newDist < 0) {
                            Toast.makeText(this, "Distance cannot be negative", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        controller.correctTripDistanceAsync(trip.getTripId(), newDist, () -> {
                            Toast.makeText(this, "Trip distance corrected", Toast.LENGTH_SHORT).show();
                            bindData();
                        });
                    } catch (NumberFormatException ex) {
                        Toast.makeText(this, "Enter a valid number", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showChangeVehicleDialog() {
        Trip trip = currentTrip;
        if (trip == null || otherVehicles == null || otherVehicles.isEmpty()) return;
        if (trip.getStatus() != TripStatus.COMPLETED) {
            Toast.makeText(this, "Only completed trips can be reassigned", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[otherVehicles.size()];
        for (int i = 0; i < otherVehicles.size(); i++) {
            Vehicle v = otherVehicles.get(i);
            String reg = v.getRegistrationNo().isEmpty() ? "" : " • " + v.getRegistrationNo();
            labels[i] = v.getDisplayNameWithYear() + reg;
        }
        new AlertDialog.Builder(this)
                .setTitle("Reassign Trip to Vehicle")
                .setItems(labels, (d, which) -> confirmReassignment(trip, otherVehicles.get(which)))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmReassignment(Trip trip, Vehicle destination) {
        if (trip == null || destination == null) return;
        String fromLabel = currentTripVehicle != null ? currentTripVehicle.getDisplayName() : "original vehicle";
        new AlertDialog.Builder(this)
                .setTitle("Change Trip Vehicle?")
                .setMessage("Move this " + FormatUtils.formatKmOneDecimal(trip.getDistanceKm())
                        + " trip from " + fromLabel + " to " + destination.getDisplayName()
                        + "? Both vehicles' odometers and maintenance schedules will be recalculated chronologically.")
                .setPositiveButton("Reassign", (d, w) -> controller.reassignTripVehicleAsync(
                        trip.getTripId(), destination.getVehicleId(), res -> {
                            if (isFinishing()) return;
                            if (res != null && res.success) {
                                Toast.makeText(this, "Trip moved to " + destination.getDisplayName(), Toast.LENGTH_SHORT).show();
                                bindData();
                            } else {
                                String err = res != null && !res.errorMessage.isEmpty()
                                        ? res.errorMessage : "Unable to reassign trip";
                                Toast.makeText(this, err, Toast.LENGTH_LONG).show();
                            }
                        }))
                .setNegativeButton("Cancel", null)
                .show();
    }
}
