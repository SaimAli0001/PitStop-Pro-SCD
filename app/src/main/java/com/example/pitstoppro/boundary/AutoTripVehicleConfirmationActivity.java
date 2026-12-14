package com.example.pitstoppro.boundary;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.adapter.VehicleChoiceAdapter;
import com.example.pitstoppro.control.TripTrackingController;
import com.example.pitstoppro.control.VehicleAssociationPolicy;
import com.example.pitstoppro.control.VehicleController;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.TripStatus;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.service.AutoTripPromptReceiver;
import com.example.pitstoppro.service.NotificationHelper;
import com.example.pitstoppro.service.TripTrackingService;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.FormatUtils;
import com.example.pitstoppro.utils.UiInsetsHelper;

import java.util.List;

/**
 * Dedicated multi-vehicle confirmation boundary for automatic driving detection.
 * Requires explicit user vehicle selection (never auto-confirming the suggested vehicle)
 * before promoting a CANDIDATE trip or completing a PENDING_CONFIRMATION trip.
 */
public class AutoTripVehicleConfirmationActivity extends AppCompatActivity {
    private final TripTrackingController tripController = new TripTrackingController();
    private final VehicleController vehicleController = new VehicleController();

    private long tripId = -1L;
    private Trip candidateTrip;
    private Vehicle selectedVehicle;

    private TextView tvContext;
    private TextView tvSuggestedNote;
    private View cardWarning;
    private TextView tvWarning;
    private RecyclerView rvVehicles;
    private TextView btnConfirm;
    private VehicleChoiceAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        tripController.ensureInitialized(this);
        setContentView(R.layout.activity_auto_trip_vehicle_confirmation);
        UiInsetsHelper.setupEdgeToEdge(this, findViewById(R.id.autoConfirmRoot));

        tripId = getIntent().getLongExtra(Constants.EXTRA_TRIP_ID, -1L);
        if (tripId <= 0) {
            tripId = getIntent().getLongExtra(AutoTripPromptReceiver.EXTRA_TRIP_ID, -1L);
        }

        tvContext = findViewById(R.id.tvAutoConfirmContext);
        tvSuggestedNote = findViewById(R.id.tvAutoConfirmSuggestedNote);
        cardWarning = findViewById(R.id.cardAutoConfirmWarning);
        tvWarning = findViewById(R.id.tvAutoConfirmWarning);
        rvVehicles = findViewById(R.id.rvConfirmVehicleChoices);
        btnConfirm = findViewById(R.id.btnConfirmTripWithVehicle);

        rvVehicles.setLayoutManager(new LinearLayoutManager(this));

        findViewById(R.id.btnCloseAutoConfirm).setOnClickListener(v -> handleDefer());
        findViewById(R.id.btnAutoConfirmLater).setOnClickListener(v -> handleDefer());
        findViewById(R.id.btnAutoConfirmDiscard).setOnClickListener(v -> handleDiscard());
        btnConfirm.setOnClickListener(v -> handleConfirm());

        loadConfirmationState();
    }

    private void loadConfirmationState() {
        if (tripId <= 0) {
            Toast.makeText(this, "Candidate trip not found", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        tripController.getTripConfirmationBundleAsync(tripId, bundle -> {
            if (isFinishing() || bundle == null) return;
            Trip trip = bundle.trip;
            List<Vehicle> nonArchived = bundle.nonArchivedVehicles;
            VehicleAssociationPolicy.VehicleResolutionResult suggestedRes = bundle.suggestedResolution;

            if (trip == null || trip.getStatus() == TripStatus.DISCARDED
                    || trip.getStatus() == TripStatus.CANCELLED) {
                Toast.makeText(this, "This detected movement is no longer available", Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            if (trip.getStatus() == TripStatus.COMPLETED || trip.getStatus() == TripStatus.ACTIVE) {
                Toast.makeText(this, "Trip has already been confirmed", Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            VehicleAssociationPolicy.VehicleSelectionMode mode =
                    VehicleAssociationPolicy.resolveSelectionMode(nonArchived.size());
            if (mode == VehicleAssociationPolicy.VehicleSelectionMode.ZERO_VEHICLES) {
                cardWarning.setVisibility(View.VISIBLE);
                tvWarning.setText("No active vehicles available. Add or restore a vehicle before confirming.");
                btnConfirm.setText("Add Vehicle First");
                updateConfirmButtonState();
                return;
            }

            candidateTrip = trip;
            // Re-evaluated at confirmation time: if sole non-archived vehicle matches validly, confirm directly
            if (VehicleAssociationPolicy.shouldBypassVehicleChooser(nonArchived.size(), suggestedRes.status)) {
                selectedVehicle = nonArchived.get(0);
                confirmForSingleValidVehicle();
                return;
            }
            String statusStr = trip.getStatus() == TripStatus.CANDIDATE
                    ? "Recording live provisionally" : "Pending confirmation";
            tvContext.setText(FormatUtils.formatKmOneDecimal(trip.getDistanceKm())
                    + " • " + trip.getDurationLabel() + " (" + statusStr + ")");

            if (suggestedRes.isValid()) {
                tvSuggestedNote.setText("Suggested (currently selected): "
                        + suggestedRes.vehicle.getDisplayNameWithYear()
                        + ". Tap the vehicle you actually drove.");
                cardWarning.setVisibility(View.GONE);
            } else {
                tvSuggestedNote.setText("Tap the vehicle you drove below to confirm.");
                cardWarning.setVisibility(View.VISIBLE);
                tvWarning.setText(suggestedRes.warningMessage);
            }

            long suggestedId = suggestedRes.isValid() ? suggestedRes.vehicle.getVehicleId() : -1L;
            adapter = new VehicleChoiceAdapter(nonArchived, suggestedId, v -> {
                selectedVehicle = v;
                updateConfirmButtonState();
            });
            rvVehicles.setAdapter(adapter);
            updateConfirmButtonState();
        });
    }

    private void updateConfirmButtonState() {
        if (selectedVehicle == null) {
            btnConfirm.setBackgroundResource(R.drawable.bg_btn_dark);
            btnConfirm.setText("Select a Vehicle Above");
            btnConfirm.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        } else {
            btnConfirm.setBackgroundResource(R.drawable.bg_btn_lime);
            btnConfirm.setText("Confirm Trip for " + selectedVehicle.getDisplayName());
            btnConfirm.setTextColor(ContextCompat.getColor(this, R.color.accent_lime_text_on));
        }
    }

    private void confirmForSingleValidVehicle() {
        if (candidateTrip == null || selectedVehicle == null) return;
        final long soleId = selectedVehicle.getVehicleId();
        final String soleName = selectedVehicle.getDisplayName();
        NotificationHelper.cancelAutoDrivePromptNotification(this, tripId);
        if (TripTrackingService.isLiveCandidateTrip(tripId)) {
            TripTrackingService.confirmCandidateWithVehicle(this, tripId, soleId);
            Toast.makeText(this, "Confirmed trip for " + soleName, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        tripController.confirmPendingTripForVehicleAsync(tripId, soleId, result -> {
            if (isFinishing()) return;
            if (result != null && result.success) {
                Toast.makeText(this, "Trip confirmed for " + soleName, Toast.LENGTH_SHORT).show();
                finish();
            } else {
                String err = result != null && !result.errorMessage.isEmpty()
                        ? result.errorMessage : "Unable to confirm trip";
                Toast.makeText(this, err, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void handleConfirm() {
        if (candidateTrip == null) {
            Toast.makeText(this, "Please add an active vehicle first", Toast.LENGTH_SHORT).show();
            return;
        }
        if (selectedVehicle == null) {
            Toast.makeText(this, "Please select which vehicle you are driving", Toast.LENGTH_SHORT).show();
            return;
        }
        final long chosenId = selectedVehicle.getVehicleId();
        final String chosenName = selectedVehicle.getDisplayName();

        vehicleController.resolveVehicleExplicitlyAsync(chosenId, res -> {
            if (isFinishing()) return;
            if (!res.isValid()) {
                cardWarning.setVisibility(View.VISIBLE);
                tvWarning.setText(res.warningMessage);
                selectedVehicle = null;
                updateConfirmButtonState();
                loadConfirmationState();
                return;
            }
            NotificationHelper.cancelAutoDrivePromptNotification(this, tripId);

            if (TripTrackingService.isLiveCandidateTrip(tripId)) {
                TripTrackingService.confirmCandidateWithVehicle(this, tripId, chosenId);
                Toast.makeText(this, "Confirmed trip for " + chosenName, Toast.LENGTH_SHORT).show();
                finish();
                return;
            }

            tripController.confirmPendingTripForVehicleAsync(tripId, chosenId, result -> {
                if (isFinishing()) return;
                if (result != null && result.success) {
                    Toast.makeText(this, "Trip saved to " + chosenName, Toast.LENGTH_SHORT).show();
                    finish();
                } else {
                    String err = result != null && !result.errorMessage.isEmpty()
                            ? result.errorMessage : "Unable to confirm trip";
                    Toast.makeText(this, err, Toast.LENGTH_LONG).show();
                    loadConfirmationState();
                }
            });
        });
    }

    private void handleDiscard() {
        NotificationHelper.cancelAutoDrivePromptNotification(this, tripId);
        if (TripTrackingService.isLiveCandidateTrip(tripId)) {
            TripTrackingService.sendCandidateDecision(this, TripTrackingService.ACTION_REJECT_CANDIDATE, tripId);
            Toast.makeText(this, "Detected movement discarded", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        tripController.discardPendingTripAsync(tripId, discarded -> {
            if (isFinishing()) return;
            Toast.makeText(this, "Detected movement discarded", Toast.LENGTH_SHORT).show();
            finish();
        });
    }

    private void handleDefer() {
        NotificationHelper.cancelAutoDrivePromptNotification(this, tripId);
        if (TripTrackingService.isLiveCandidateTrip(tripId)) {
            TripTrackingService.sendCandidateDecision(this, TripTrackingService.ACTION_DEFER_CANDIDATE, tripId);
        }
        finish();
    }
}
