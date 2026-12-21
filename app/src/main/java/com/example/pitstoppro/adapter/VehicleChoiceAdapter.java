package com.example.pitstoppro.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.FormatUtils;
import com.example.pitstoppro.utils.ImageLoadUtils;
import com.google.android.material.imageview.ShapeableImageView;

import java.util.List;

/** Adapter presenting all non-archived vehicles for explicit automatic-trip confirmation. */
public class VehicleChoiceAdapter extends RecyclerView.Adapter<VehicleChoiceAdapter.VH> {
    /** Listener invoked when the user clicks a vehicle choice card. */
    public interface OnSelectListener {
        /**
         * Called after a vehicle card is tapped and marked selected.
         *
         * @param vehicle the selected vehicle
         */
        void onVehicleClicked(Vehicle vehicle);
    }

    private final List<Vehicle> vehicles;
    private final long suggestedVehicleId;
    private final OnSelectListener listener;
    private long selectedVehicleId = -1L;

    /**
     * Creates an adapter presenting candidate vehicles for trip confirmation.
     *
     * @param vehicles           the list of non-archived vehicles to display
     * @param suggestedVehicleId the ID of the suggested vehicle to highlight with a badge
     * @param listener           callback invoked when a vehicle card is selected
     */
    public VehicleChoiceAdapter(List<Vehicle> vehicles, long suggestedVehicleId, OnSelectListener listener) {
        this.vehicles = vehicles;
        this.suggestedVehicleId = suggestedVehicleId;
        this.listener = listener;
    }

    /**
     * Marks the given vehicle ID as selected and refreshes the list.
     *
     * @param vehicleId the ID of the vehicle to highlight as selected
     */
    public void setSelectedVehicleId(long vehicleId) {
        this.selectedVehicleId = vehicleId;
        notifyDataSetChanged();
    }

    /**
     * Returns the currently selected vehicle ID, or {@code -1L} if none is selected.
     *
     * @return the selected vehicle ID
     */
    public long getSelectedVehicleId() {
        return selectedVehicleId;
    }

    /**
     * Inflates a new {@link VH} for a vehicle choice card.
     *
     * @param parent   the parent ViewGroup into which the new view will be added
     * @param viewType the view type of the new view
     * @return a new {@link VH} wrapping the inflated layout
     */
    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_vehicle_choice, parent, false);
        return new VH(v);
    }

    /**
     * Binds vehicle photo, details, odometer reading, suggested badge, selection border/tick, and
     * click listener for the vehicle at {@code position}.
     *
     * @param h        the view holder to populate
     * @param position the index of the vehicle in the backing list
     */
    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Vehicle v = vehicles.get(position);
        Context ctx = h.itemView.getContext();

        boolean loaded = ImageLoadUtils.loadPhotoIntoImageView(h.ivPhoto, v.getPhotoPath());
        h.ivPhoto.setVisibility(loaded ? View.VISIBLE : View.GONE);
        h.ivPlaceholder.setVisibility(loaded ? View.GONE : View.VISIBLE);

        h.tvTitle.setText(v.getDisplayNameWithYear());

        StringBuilder sub = new StringBuilder();
        if (!v.getRegistrationNo().isEmpty()) {
            sub.append(v.getRegistrationNo()).append(" • ");
        }
        if (!v.getEngineCapacity().isEmpty()) {
            sub.append(v.getEngineCapacity()).append(" • ");
        }
        sub.append(v.getBodyStyle()).append(" • ").append(v.getFuelType());
        h.tvSubtitle.setText(sub.toString());
        h.tvOdo.setText("Odometer: " + FormatUtils.formatKmInt(v.getCurrentOdometerKm()));

        boolean isSuggested = v.getVehicleId() == suggestedVehicleId;
        h.tvSuggested.setVisibility(isSuggested ? View.VISIBLE : View.GONE);

        boolean isSelected = v.getVehicleId() == selectedVehicleId;
        h.root.setBackgroundResource(isSelected ? R.drawable.bg_card_active_lime : R.drawable.bg_card);
        h.ivTick.setColorFilter(ContextCompat.getColor(
                ctx, isSelected ? R.color.accent_lime : R.color.border_default));

        h.itemView.setOnClickListener(view -> {
            selectedVehicleId = v.getVehicleId();
            notifyDataSetChanged();
            if (listener != null) {
                listener.onVehicleClicked(v);
            }
        });
    }

    /**
     * Returns the total number of vehicle choices in the adapter.
     *
     * @return the size of the vehicles list
     */
    @Override
    public int getItemCount() {
        return vehicles.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final View root;
        final ShapeableImageView ivPhoto;
        final ImageView ivPlaceholder;
        final TextView tvTitle;
        final TextView tvSuggested;
        final TextView tvSubtitle;
        final TextView tvOdo;
        final ImageView ivTick;

        VH(@NonNull View itemView) {
            super(itemView);
            root = itemView.findViewById(R.id.cardVehicleChoiceRoot);
            ivPhoto = itemView.findViewById(R.id.ivChoiceVehiclePhoto);
            ivPlaceholder = itemView.findViewById(R.id.ivChoiceVehiclePlaceholder);
            tvTitle = itemView.findViewById(R.id.tvChoiceVehicleTitle);
            tvSuggested = itemView.findViewById(R.id.tvChoiceSuggestedBadge);
            tvSubtitle = itemView.findViewById(R.id.tvChoiceVehicleSubtitle);
            tvOdo = itemView.findViewById(R.id.tvChoiceVehicleOdo);
            ivTick = itemView.findViewById(R.id.ivChoiceSelectedTick);
        }
    }
}
