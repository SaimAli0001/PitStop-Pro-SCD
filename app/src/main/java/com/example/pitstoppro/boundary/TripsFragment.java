package com.example.pitstoppro.boundary;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.adapter.PendingTripAdapter;
import com.example.pitstoppro.boundary.view.PitStopRouteMapView;
import com.example.pitstoppro.control.SettingsController;
import com.example.pitstoppro.control.TripTrackingController;
import com.example.pitstoppro.control.VehicleController;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.service.NotificationHelper;
import com.example.pitstoppro.service.TripTrackingService;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.PitStopLogger;
import com.example.pitstoppro.utils.FormatUtils;
import com.example.pitstoppro.utils.TripSourceFormatter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Screen 05 - Trips boundary fragment hosting preserved manual GPS tracking,
 * manual trip fallback, live route preview, and Pending Trips confirmation queue.
 */
public class TripsFragment extends Fragment {
    private final VehicleController vehicleController = new VehicleController();
    private final TripTrackingController tripController = new TripTrackingController();
    private final SettingsController settingsController = new SettingsController();

    private Vehicle activeVehicle;
    private PitStopRouteMapView liveRouteMap;
    private View cardIdleOverlay;
    private View pillForegroundService;
    private TextView tvForegroundService;
    private TextView tvTripsEmptySubtitle;
    private TextView btnStopTrip;
    private TextView tvLiveDistance;
    private TextView tvLiveSessionSub;
    private TextView tvLiveDuration;
    private TextView tvLiveStartedAt;
    private TextView tvLiveSpeed;
    private TextView tvLiveGpsSub;
    private View layoutPendingTripsSection;
    private RecyclerView rvPendingTrips;
    private boolean lastLiveActiveState = false;

    private final ActivityResultLauncher<String[]> locationPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), grants -> {
                if (!isAdded()) return;
                boolean fine = Boolean.TRUE.equals(grants.get(Manifest.permission.ACCESS_FINE_LOCATION));
                boolean coarse = Boolean.TRUE.equals(grants.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                if (fine || coarse) {
                    launchForegroundTracking();
                } else {
                    Toast.makeText(requireContext(),
                            "Location permission denied. You can log a manual trip anytime.",
                            Toast.LENGTH_LONG).show();
                }
            });

    /**
     * Inflates the Trips fragment layout.
     *
     * @param inflater           the inflater used to inflate views in the fragment
     * @param container          the optional parent view that the fragment UI will attach to
     * @param savedInstanceState previously saved state, if any
     * @return the inflated root view
     */
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_trips, container, false);
    }

    /**
     * Initializes the live route map, pending trips queue, tracking controls, and observes
     * {@link TripTrackingService#getLiveState()}.
     *
     * @param view               the root view returned by {@link #onCreateView}
     * @param savedInstanceState previously saved state, if any
     */
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        liveRouteMap = view.findViewById(R.id.liveRouteMap);
        liveRouteMap.onCreate(savedInstanceState);
        cardIdleOverlay = view.findViewById(R.id.cardTripsIdleOverlay);
        pillForegroundService = view.findViewById(R.id.pillForegroundService);
        tvForegroundService = view.findViewById(R.id.tvForegroundService);
        tvTripsEmptySubtitle = view.findViewById(R.id.tvTripsEmptySubtitle);
        btnStopTrip = view.findViewById(R.id.btnStopTrip);
        tvLiveDistance = view.findViewById(R.id.tvLiveDistance);
        tvLiveSessionSub = view.findViewById(R.id.tvLiveSessionSub);
        tvLiveDuration = view.findViewById(R.id.tvLiveDuration);
        tvLiveStartedAt = view.findViewById(R.id.tvLiveStartedAt);
        tvLiveSpeed = view.findViewById(R.id.tvLiveSpeed);
        tvLiveGpsSub = view.findViewById(R.id.tvLiveGpsSub);
        layoutPendingTripsSection = view.findViewById(R.id.layoutPendingTripsSection);
        rvPendingTrips = view.findViewById(R.id.rvPendingTrips);
        rvPendingTrips.setLayoutManager(new LinearLayoutManager(requireContext()));

        view.findViewById(R.id.btnTripHistory).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), TripHistoryActivity.class)));
        view.findViewById(R.id.btnTripsOpenHistory).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), TripHistoryActivity.class)));
        view.findViewById(R.id.btnTripsSettings).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SettingsActivity.class)));
        view.findViewById(R.id.btnStartTrip).setOnClickListener(v -> handleStartTripClick());
        view.findViewById(R.id.btnManualTrip).setOnClickListener(v -> showManualTripDialog());
        btnStopTrip.setOnClickListener(v -> {
            TripTrackingService.LiveTrackingState cur = TripTrackingService.getLiveState().getValue();
            boolean wasProvisional = cur != null && cur.provisional;
            TripTrackingService.stopTrip(requireContext());
            Toast.makeText(requireContext(),
                    wasProvisional ? "Provisional movement saved to Pending Trips" : "Trip saved to history",
                    Toast.LENGTH_SHORT).show();
        });

        TripTrackingService.getLiveState().observe(getViewLifecycleOwner(), this::renderLiveState);
        bindData();
    }

    /** Forwards start lifecycle event to the embedded live route map view. */
    @Override
    public void onStart() {
        super.onStart();
        if (liveRouteMap != null) liveRouteMap.onStart();
    }

    /** Resumes the live route map, ensures auto-tracking monitor eligibility, and refreshes trip data. */
    @Override
    public void onResume() {
        super.onResume();
        if (liveRouteMap != null) liveRouteMap.onResume();
        if (isAdded() && settingsController.isAutoTripTrackingEnabled()) {
            TripTrackingService.startAutoMonitorIfEligible(requireContext());
        }
        bindData();
    }

    /** Pauses the embedded live route map view. */
    @Override
    public void onPause() {
        if (liveRouteMap != null) liveRouteMap.onPause();
        super.onPause();
    }

    /** Stops the embedded live route map view. */
    @Override
    public void onStop() {
        if (liveRouteMap != null) liveRouteMap.onStop();
        super.onStop();
    }

    /**
     * Saves the state of the embedded live route map view.
     *
     * @param outState bundle into which saved state should be written
     */
    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (liveRouteMap != null) liveRouteMap.onSaveInstanceState(outState);
    }

    /** Destroys and clears the embedded live route map view when the fragment view is torn down. */
    @Override
    public void onDestroyView() {
        if (liveRouteMap != null) {
            liveRouteMap.onDestroy();
            liveRouteMap = null;
        }
        super.onDestroyView();
    }

    /** Forwards low-memory notifications to the embedded live route map view. */
    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (liveRouteMap != null) liveRouteMap.onLowMemory();
    }

    /** Loads the active vehicle status text and refreshes the pending automatic trips queue. */
    public void bindData() {
        if (!isAdded() || tvTripsEmptySubtitle == null) return;
        vehicleController.getActiveVehicleAsync(v -> {
            if (!isAdded() || tvTripsEmptySubtitle == null) return;
            activeVehicle = v;
            if (v == null) {
                tvTripsEmptySubtitle.setText("Add a vehicle first to start GPS trip tracking or log a trip manually.");
            } else {
                tvTripsEmptySubtitle.setText("Ready to track trips for " + v.getDisplayName()
                        + ". Start live GPS tracking or record a manual trip below.");
            }
            refreshPendingTrips();
        });
    }

    private void refreshPendingTrips() {
        if (!isAdded() || layoutPendingTripsSection == null) return;
        tripController.getPendingTripsBundleAsync(bundle -> {
            if (!isAdded() || layoutPendingTripsSection == null || bundle == null) return;
            if (bundle.pendingTrips.isEmpty()) {
                layoutPendingTripsSection.setVisibility(View.GONE);
                return;
            }
            layoutPendingTripsSection.setVisibility(View.VISIBLE);
            rvPendingTrips.setAdapter(new PendingTripAdapter(
                    bundle.pendingTrips,
                    bundle.nonArchivedVehicles,
                    bundle.allVehiclesById,
                    new PendingTripAdapter.Listener() {
                        @Override
                        public void onReviewTrip(Trip trip) {
                            Intent i = new Intent(requireContext(), TripActivity.class);
                            i.putExtra(Constants.EXTRA_TRIP_ID, trip.getTripId());
                            startActivity(i);
                        }

                        @Override
                        public void onConfirmTrip(Trip trip, long selectedVehicleId) {
                            NotificationHelper.cancelAutoDrivePromptNotification(requireContext(), trip.getTripId());
                            if (TripTrackingService.isLiveCandidateTrip(trip.getTripId())) {
                                TripTrackingService.confirmCandidateWithVehicle(
                                        requireContext(), trip.getTripId(), selectedVehicleId);
                                Toast.makeText(requireContext(), "Trip confirmed", Toast.LENGTH_SHORT).show();
                                bindData();
                                return;
                            }
                            tripController.confirmPendingTripForVehicleAsync(
                                    trip.getTripId(), selectedVehicleId, res -> {
                                        if (!isAdded()) return;
                                        if (res != null && res.success) {
                                            Toast.makeText(requireContext(),
                                                    "Trip confirmed & saved to history", Toast.LENGTH_SHORT).show();
                                        } else {
                                            String err = res != null && !res.errorMessage.isEmpty()
                                                    ? res.errorMessage : "Unable to confirm trip";
                                            Toast.makeText(requireContext(), err, Toast.LENGTH_LONG).show();
                                        }
                                        bindData();
                                        if (getActivity() instanceof DashboardActivity) {
                                            ((DashboardActivity) getActivity()).notifyVehicleListChanged();
                                        }
                                    });
                        }

                        @Override
                        public void onOpenVehicleConfirmation(Trip trip) {
                            Intent i = new Intent(requireContext(), AutoTripVehicleConfirmationActivity.class);
                            i.putExtra(Constants.EXTRA_TRIP_ID, trip.getTripId());
                            startActivity(i);
                        }

                        @Override
                        public void onDiscardTrip(Trip trip) {
                            NotificationHelper.cancelAutoDrivePromptNotification(requireContext(), trip.getTripId());
                            if (TripTrackingService.isLiveCandidateTrip(trip.getTripId())) {
                                TripTrackingService.sendCandidateDecision(
                                        requireContext(), TripTrackingService.ACTION_REJECT_CANDIDATE, trip.getTripId());
                                Toast.makeText(requireContext(), "Pending movement discarded", Toast.LENGTH_SHORT).show();
                                bindData();
                                return;
                            }
                            tripController.discardPendingTripAsync(trip.getTripId(), discarded -> {
                                if (!isAdded()) return;
                                Toast.makeText(requireContext(), "Pending movement discarded", Toast.LENGTH_SHORT).show();
                                bindData();
                            });
                        }
                    }));
        });
    }

    private void handleStartTripClick() {
        if (activeVehicle == null) {
            Toast.makeText(requireContext(), "Please add a vehicle first", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(requireContext(), VehicleActivity.class));
            return;
        }
        boolean hasFine = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean hasCoarse = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        if (hasFine || hasCoarse) {
            launchForegroundTracking();
            return;
        }
        List<String> reqs = new ArrayList<>();
        reqs.add(Manifest.permission.ACCESS_FINE_LOCATION);
        reqs.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            reqs.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        new AlertDialog.Builder(requireContext())
                .setTitle("Location Permission Needed")
                .setMessage("PitStop Pro uses GPS location while tracking a trip to measure distance and plot your route locally. Manual trip entry remains available if you prefer not to grant location.")
                .setPositiveButton("Allow Location", (d, w) -> locationPermLauncher.launch(reqs.toArray(new String[0])))
                .setNegativeButton("Use Manual Trip", (d, w) -> showManualTripDialog())
                .show();
    }

    private void launchForegroundTracking() {
        if (activeVehicle == null) return;
        TripTrackingService.startTrip(
                requireContext(),
                activeVehicle.getVehicleId(),
                TripTrackingController.SOURCE_MANUAL_GPS
        );
    }

    private void renderLiveState(TripTrackingService.LiveTrackingState st) {
        if (!isAdded() || st == null) return;
        boolean wasActive = lastLiveActiveState;
        lastLiveActiveState = st.active;

        if (!st.active) {
            cardIdleOverlay.setVisibility(View.VISIBLE);
            btnStopTrip.setVisibility(View.GONE);
            pillForegroundService.setBackgroundResource(R.drawable.bg_pill_dark);
            tvForegroundService.setText("Tracking Inactive");
            tvForegroundService.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            tvLiveDistance.setText("0.0 km");
            tvLiveDistance.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            tvLiveSessionSub.setText("No active session");
            tvLiveDuration.setText("0 min");
            tvLiveDuration.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            tvLiveStartedAt.setText("Not started");
            tvLiveSpeed.setText("— km/h");
            tvLiveSpeed.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            tvLiveGpsSub.setText("Awaiting GPS");
            liveRouteMap.setRoutePoints(null);
            liveRouteMap.setGpsLossMode(false);
            if (wasActive) {
                refreshPendingTrips();
            }
            return;
        }

        cardIdleOverlay.setVisibility(View.GONE);
        btnStopTrip.setVisibility(View.VISIBLE);
        if (st.provisional) {
            pillForegroundService.setBackgroundResource(R.drawable.bg_pill_dark);
            tvForegroundService.setText("Provisional Recording");
            tvForegroundService.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_orange));
            btnStopTrip.setText("Stop Provisional");
        } else {
            pillForegroundService.setBackgroundResource(R.drawable.bg_pill_green);
            tvForegroundService.setText("Tracking Active");
            tvForegroundService.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_green));
            btnStopTrip.setText("Stop & Save Trip");
        }

        tvLiveDistance.setText(FormatUtils.formatKmOneDecimal(st.distanceKm));
        tvLiveDistance.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_lime));
        String formattedSource = TripSourceFormatter.format(st.trackingSource);
        tvLiveSessionSub.setText(st.vehicleName.isEmpty() ? formattedSource : st.vehicleName);

        long mins = Math.max(0L, st.durationSeconds / 60L);
        long secs = Math.max(0L, st.durationSeconds % 60L);
        tvLiveDuration.setText(mins > 0 ? mins + " min" : secs + " s");
        tvLiveDuration.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
        tvLiveStartedAt.setText(st.provisional ? "Awaiting confirmation" : formattedSource);

        tvLiveSpeed.setText(String.format(Locale.US, "%.0f km/h", st.currentSpeedKmh));
        tvLiveSpeed.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_blue));
        tvLiveGpsSub.setText(st.gpsLossMode ? "Weak GPS signal" : st.routePoints.size() + " GPS points");

        liveRouteMap.setGpsLossMode(st.gpsLossMode);
        liveRouteMap.setRoutePoints(st.routePoints);
    }

    private void showManualTripDialog() {
        if (activeVehicle == null) {
            Toast.makeText(requireContext(), "Please add a vehicle first", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(requireContext(), VehicleActivity.class));
            return;
        }
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, 0);

        EditText etDistance = new EditText(requireContext());
        etDistance.setHint("Distance (km) *");
        etDistance.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(etDistance);

        EditText etDuration = new EditText(requireContext());
        etDuration.setHint("Duration (minutes)");
        etDuration.setText("20");
        etDuration.setInputType(InputType.TYPE_CLASS_NUMBER);
        box.addView(etDuration);

        EditText etStart = new EditText(requireContext());
        etStart.setHint("Start location (optional)");
        box.addView(etStart);

        EditText etEnd = new EditText(requireContext());
        etEnd.setHint("Destination (optional)");
        box.addView(etEnd);

        new AlertDialog.Builder(requireContext())
                .setTitle("Log Manual Trip")
                .setMessage("Record distance for " + activeVehicle.getDisplayName() + ". Odometer updates automatically.")
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save Trip", (d, w) -> {
                    String distStr = etDistance.getText().toString().trim();
                    double dist;
                    try {
                        dist = Double.parseDouble(distStr);
                    } catch (NumberFormatException ex) {
                        Toast.makeText(requireContext(), "Enter a valid trip distance", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (dist <= 0) {
                        Toast.makeText(requireContext(), "Distance must be greater than zero", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    long mins = 15L;
                    try {
                        String mStr = etDuration.getText().toString().trim();
                        if (!mStr.isEmpty()) mins = Math.max(1L, Long.parseLong(mStr));
                    } catch (NumberFormatException ex) {
                        PitStopLogger.warn("PitStopTrips", "Invalid manual trip duration input; defaulting to 15 minutes", ex);
                    }

                    tripController.addManualTripAsync(
                            activeVehicle.getVehicleId(),
                            dist,
                            etStart.getText().toString(),
                            etEnd.getText().toString(),
                            mins,
                            saved -> {
                                if (!isAdded()) return;
                                if (saved != null) {
                                    Toast.makeText(requireContext(), "Manual trip logged", Toast.LENGTH_SHORT).show();
                                    bindData();
                                }
                            }
                    );
                })
                .show();
    }
}
