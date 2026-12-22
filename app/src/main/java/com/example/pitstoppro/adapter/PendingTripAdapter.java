package com.example.pitstoppro.adapter;

import android.app.AlertDialog;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.control.VehicleAssociationPolicy;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.TripStatus;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.FormatUtils;
import com.example.pitstoppro.utils.TripSourceFormatter;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * RecyclerView adapter displaying unconfirmed automatic driving candidates across all vehicles
 * with inline vehicle attribution/selection and Confirm/Discard actions.
 */
public class PendingTripAdapter extends RecyclerView.Adapter<PendingTripAdapter.VH> {
    /** Listener invoked for review, confirmation, vehicle attribution, and discard actions. */
    public interface Listener {
        /**
         * Called when the user taps a pending trip card to inspect its details.
         *
         * @param trip the pending trip to review
         */
        void onReviewTrip(Trip trip);

        /**
         * Called when the user confirms a pending trip for a specific vehicle.
         *
         * @param trip              the pending trip to confirm
         * @param selectedVehicleId the ID of the non-archived vehicle selected for the trip
         */
        void onConfirmTrip(Trip trip, long selectedVehicleId);

        /**
         * Called when confirmation requires choosing a vehicle across multiple active vehicles.
         *
         * @param trip the pending trip needing vehicle confirmation
         */
        void onOpenVehicleConfirmation(Trip trip);

        /**
         * Called when the user taps Discard on a pending trip card.
         *
         * @param trip the pending trip to discard
         */
        void onDiscardTrip(Trip trip);
    }

    private final List<Trip> items;
    private final List<Vehicle> nonArchivedVehicles;
    private final Map<Long, Vehicle> allVehiclesById;
    private final Listener listener;
    private final Map<Long, Long> explicitlyChosenByTripId = new HashMap<>();

    /**
     * Creates an adapter for pending automatic trip candidates.
     *
     * @param items               the pending trips to display (null treated as empty)
     * @param nonArchivedVehicles active, non-archived vehicles eligible to receive trips
     * @param allVehiclesById     lookup map of all vehicles including archived ones for attribution labels
     * @param listener            callback listener for card actions
     */
    public PendingTripAdapter(List<Trip> items, List<Vehicle> nonArchivedVehicles,
                              Map<Long, Vehicle> allVehiclesById, Listener listener) {
        this.items = items != null ? items : Collections.emptyList();
        this.nonArchivedVehicles = nonArchivedVehicles != null ? nonArchivedVehicles : Collections.emptyList();
        this.allVehiclesById = allVehiclesById != null ? allVehiclesById : Collections.emptyMap();
        this.listener = listener;
    }

    /**
     * Inflates a new {@link VH} for a pending trip card.
     *
     * @param parent   the parent ViewGroup into which the new view will be added
     * @param viewType the view type of the new view
     * @return a new {@link VH} wrapping the inflated layout
     */
    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_pending_trip, parent, false);
        return new VH(v);
    }

    /**
     * Binds trip summary metadata, vehicle attribution selector state according to
     * {@link VehicleAssociationPolicy.VehicleSelectionMode}, warnings, and confirm/discard handlers.
     *
     * @param h        the view holder to update
     * @param position the index of the pending trip in the backing list
     */
    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Trip t = items.get(position);
        Context ctx = h.itemView.getContext();

        h.tvTitle.setText(FormatUtils.formatKmOneDecimal(t.getDistanceKm()) + " • " + t.getTimeRangeLabel());
        h.tvBadge.setText(t.getStatus() == TripStatus.CANDIDATE ? "Recording Live" : "Pending Confirmation");

        Long chosenId = explicitlyChosenByTripId.get(t.getTripId());
        Vehicle chosenVeh = chosenId != null ? findNonArchivedById(chosenId) : null;
        Vehicle originalVeh = allVehiclesById.get(t.getVehicleId());
        boolean originalValid = originalVeh != null && !originalVeh.isArchived();
        VehicleAssociationPolicy.VehicleSelectionMode mode =
                VehicleAssociationPolicy.resolveSelectionMode(nonArchivedVehicles.size());

        String baseMeta = t.getDateLabel() + " • Duration: " + t.getDurationLabel() + " • "
                + TripSourceFormatter.format(t.getSourceLabel());

        if (mode == VehicleAssociationPolicy.VehicleSelectionMode.ZERO_VEHICLES) {
            h.tvMeta.setText(baseMeta);
            h.layoutVehicleSelector.setVisibility(View.GONE);
            h.tvWarning.setVisibility(View.VISIBLE);
            h.tvWarning.setText("No active vehicles registered. Add a vehicle before confirming.");
            h.btnConfirm.setText("Add Vehicle First");
        } else if (mode == VehicleAssociationPolicy.VehicleSelectionMode.SINGLE_VEHICLE) {
            Vehicle sole = nonArchivedVehicles.get(0);
            h.layoutVehicleSelector.setVisibility(View.GONE);
            h.tvMeta.setText(baseMeta + " • " + sole.getDisplayName());
            if (originalValid) {
                h.tvWarning.setVisibility(View.GONE);
                h.btnConfirm.setText("Confirm Trip");
            } else {
                String missingName = originalVeh != null
                        ? originalVeh.getDisplayName() + " (Archived)" : "Unavailable vehicle";
                h.tvWarning.setVisibility(View.VISIBLE);
                h.tvWarning.setText("Suggested vehicle " + missingName
                        + " cannot receive trips. Confirm to save under " + sole.getDisplayName() + ".");
                h.btnConfirm.setText("Confirm (" + sole.getDisplayName() + ")");
            }
        } else {
            h.tvMeta.setText(baseMeta);
            h.layoutVehicleSelector.setVisibility(View.VISIBLE);
            h.btnConfirm.setText("Confirm Trip");
            if (chosenVeh != null) {
                h.tvVehicleLabel.setText("Vehicle: " + chosenVeh.getDisplayNameWithYear()
                        + (chosenVeh.getRegistrationNo().isEmpty() ? "" : " • " + chosenVeh.getRegistrationNo()));
                h.tvVehicleLabel.setTextColor(ContextCompat.getColor(ctx, R.color.accent_lime));
                h.tvWarning.setVisibility(View.GONE);
                h.ivChevron.setVisibility(View.VISIBLE);
            } else if (!originalValid) {
                String missingName = originalVeh != null
                        ? originalVeh.getDisplayName() + " (Archived)" : "Unavailable vehicle";
                h.tvVehicleLabel.setText("Choose valid vehicle ▼");
                h.tvVehicleLabel.setTextColor(ContextCompat.getColor(ctx, R.color.accent_orange));
                h.tvWarning.setVisibility(View.VISIBLE);
                h.tvWarning.setText("Suggested vehicle " + missingName + " cannot receive trips. Pick an active vehicle.");
                h.ivChevron.setVisibility(View.VISIBLE);
            } else {
                h.tvVehicleLabel.setText("Suggested: " + originalVeh.getDisplayName() + " • Tap to choose ▼");
                h.tvVehicleLabel.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary));
                h.tvWarning.setVisibility(View.GONE);
                h.ivChevron.setVisibility(View.VISIBLE);
            }
        }

        h.layoutVehicleSelector.setOnClickListener(v -> showInlineVehicleChooser(ctx, t, position));

        h.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onReviewTrip(t);
        });

        h.btnConfirm.setOnClickListener(v -> {
            if (listener == null) return;
            if (mode == VehicleAssociationPolicy.VehicleSelectionMode.ZERO_VEHICLES) {
                Toast.makeText(ctx, "Please add a vehicle first", Toast.LENGTH_SHORT).show();
                return;
            }
            if (mode == VehicleAssociationPolicy.VehicleSelectionMode.SINGLE_VEHICLE) {
                listener.onConfirmTrip(t, nonArchivedVehicles.get(0).getVehicleId());
                return;
            }
            Long selectedId = explicitlyChosenByTripId.get(t.getTripId());
            Vehicle explicit = selectedId != null ? findNonArchivedById(selectedId) : null;
            if (explicit != null) {
                listener.onConfirmTrip(t, explicit.getVehicleId());
                return;
            }
            listener.onOpenVehicleConfirmation(t);
        });

        h.btnDiscard.setOnClickListener(v -> {
            if (listener != null) listener.onDiscardTrip(t);
        });
    }

    private void showInlineVehicleChooser(Context ctx, Trip trip, int adapterPos) {
        if (nonArchivedVehicles.isEmpty()) return;
        String[] labels = new String[nonArchivedVehicles.size()];
        for (int i = 0; i < nonArchivedVehicles.size(); i++) {
            Vehicle v = nonArchivedVehicles.get(i);
            String reg = v.getRegistrationNo().isEmpty() ? "" : " • " + v.getRegistrationNo();
            labels[i] = v.getDisplayNameWithYear() + reg;
        }
        new AlertDialog.Builder(ctx)
                .setTitle("Which vehicle took this trip?")
                .setItems(labels, (d, which) -> {
                    Vehicle picked = nonArchivedVehicles.get(which);
                    explicitlyChosenByTripId.put(trip.getTripId(), picked.getVehicleId());
                    notifyItemChanged(adapterPos);
                })
                .show();
    }

    private Vehicle findNonArchivedById(long vehicleId) {
        for (Vehicle v : nonArchivedVehicles) {
            if (v.getVehicleId() == vehicleId) return v;
        }
        return null;
    }

    /**
     * Returns the total number of pending trips in the adapter.
     *
     * @return the size of the items list
     */
    @Override
    public int getItemCount() {
        return items.size();
    }

    /** ViewHolder caching child views for a pending automatic trip card. */
    public static class VH extends RecyclerView.ViewHolder {
        final TextView tvTitle;
        final TextView tvBadge;
        final TextView tvMeta;
        final View layoutVehicleSelector;
        final TextView tvVehicleLabel;
        final ImageView ivChevron;
        final TextView tvWarning;
        final TextView btnConfirm;
        final TextView btnDiscard;

        VH(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvPendingTripTitle);
            tvBadge = itemView.findViewById(R.id.tvPendingTripBadge);
            tvMeta = itemView.findViewById(R.id.tvPendingTripMeta);
            layoutVehicleSelector = itemView.findViewById(R.id.layoutPendingVehicleSelector);
            tvVehicleLabel = itemView.findViewById(R.id.tvPendingVehicleLabel);
            ivChevron = itemView.findViewById(R.id.ivPendingVehicleChevron);
            tvWarning = itemView.findViewById(R.id.tvPendingVehicleWarning);
            btnConfirm = itemView.findViewById(R.id.btnPendingConfirm);
            btnDiscard = itemView.findViewById(R.id.btnPendingDiscard);
        }
    }
}
