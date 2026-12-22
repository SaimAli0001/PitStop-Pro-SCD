package com.example.pitstoppro.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.entity.ArchivedVehicleSummary;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.FormatUtils;
import com.example.pitstoppro.utils.ImageLoadUtils;
import com.google.android.material.imageview.ShapeableImageView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** RecyclerView adapter for Archived Vehicles (restore or permanent deletion). */
public class ArchivedVehicleAdapter extends RecyclerView.Adapter<ArchivedVehicleAdapter.ViewHolder> {

    /** Listener invoked when the user chooses to restore or permanently delete an archived vehicle. */
    public interface OnArchivedActionListener {
        /**
         * Called when the user taps Restore on an archived vehicle card.
         *
         * @param vehicle the archived vehicle to restore
         */
        void onRestore(Vehicle vehicle);

        /**
         * Called when the user taps permanent delete on an archived vehicle card.
         *
         * @param vehicle the archived vehicle to delete permanently
         */
        void onDeletePermanently(Vehicle vehicle);
    }

    private final List<ArchivedVehicleSummary> items;
    private final OnArchivedActionListener listener;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US);

    /**
     * Creates an adapter for displaying archived vehicle summaries.
     *
     * @param items    the list of archived vehicle summaries to bind
     * @param listener callback listener for restore and permanent delete actions
     */
    public ArchivedVehicleAdapter(List<ArchivedVehicleSummary> items,
                                  OnArchivedActionListener listener) {
        this.items = items;
        this.listener = listener;
    }

    /**
     * Inflates a new {@link ViewHolder} for an archived vehicle card.
     *
     * @param parent   the parent ViewGroup into which the new view will be added
     * @param viewType the view type of the new view
     * @return a new {@link ViewHolder} holding the inflated item layout
     */
    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_archived_vehicle, parent, false);
        return new ViewHolder(view);
    }

    /**
     * Binds archived vehicle details, preserved record counts, and action buttons to {@code holder}.
     *
     * @param holder   the holder whose views should be updated
     * @param position the position of the item within the adapter data set
     */
    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ArchivedVehicleSummary item = items.get(position);
        Vehicle v = item.vehicle;

        boolean loaded = ImageLoadUtils.loadPhotoIntoImageView(holder.ivPhoto, v.getPhotoPath());
        holder.ivPhoto.setVisibility(loaded ? View.VISIBLE : View.GONE);
        holder.ivPlaceholder.setVisibility(loaded ? View.GONE : View.VISIBLE);

        holder.tvTitle.setText(v.getDisplayNameWithYear());
        String regPart = v.getRegistrationNo().isEmpty() ? "" : v.getRegistrationNo() + " • ";
        holder.tvMeta.setText(regPart + FormatUtils.formatKmInt(v.getCurrentOdometerKm()) + " • " + v.getBodyStyle());

        if (item.archivedAtMillis != null && item.archivedAtMillis > 0) {
            holder.tvDate.setText("Archived " + dateFormat.format(new Date(item.archivedAtMillis)));
        } else {
            holder.tvDate.setText("Archived");
        }

        holder.tvCounts.setText(String.format(
                Locale.US,
                "Preserved: %d trips • %d fuel • %d maintenance • %d expenses",
                item.tripCount,
                item.fuelCount,
                item.maintenanceCount,
                item.expenseCount));

        holder.btnRestore.setOnClickListener(view -> {
            if (listener != null) listener.onRestore(v);
        });
        holder.btnDeletePermanently.setOnClickListener(view -> {
            if (listener != null) listener.onDeletePermanently(v);
        });
    }

    /**
     * Returns the total number of archived vehicle items.
     *
     * @return the size of the backing item list
     */
    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ShapeableImageView ivPhoto;
        final ImageView ivPlaceholder;
        final TextView tvTitle;
        final TextView tvMeta;
        final TextView tvDate;
        final TextView tvCounts;
        final TextView btnRestore;
        final TextView btnDeletePermanently;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            ivPhoto = itemView.findViewById(R.id.ivArchivedVehiclePhoto);
            ivPlaceholder = itemView.findViewById(R.id.ivArchivedPlaceholder);
            tvTitle = itemView.findViewById(R.id.tvArchivedVehicleTitle);
            tvMeta = itemView.findViewById(R.id.tvArchivedVehicleMeta);
            tvDate = itemView.findViewById(R.id.tvArchivedDateLabel);
            tvCounts = itemView.findViewById(R.id.tvArchivedRecordCounts);
            btnRestore = itemView.findViewById(R.id.btnRestoreVehicle);
            btnDeletePermanently = itemView.findViewById(R.id.btnDeletePermanently);
        }
    }
}
