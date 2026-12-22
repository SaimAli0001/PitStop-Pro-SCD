package com.example.pitstoppro.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.utils.FormatUtils;

import java.util.List;

/** RecyclerView adapter for Refuelling History cards (Screen 08). */
public class FuelRecordAdapter extends RecyclerView.Adapter<FuelRecordAdapter.ViewHolder> {

    /** Listener invoked for overflow menu actions on a fuel record card. */
    public interface OnFuelRecordActionListener {
        /**
         * Called when the user selects Delete from a fuel record card's overflow menu.
         *
         * @param record the fuel record to delete
         */
        void onDeleteFuelRecordClick(FuelRecord record);
    }

    private final List<FuelRecord> records;
    private final OnFuelRecordActionListener actionListener;

    /**
     * Creates an adapter for displaying fuel records without an action listener.
     *
     * @param records the list of fuel records to bind
     */
    public FuelRecordAdapter(List<FuelRecord> records) {
        this(records, null);
    }

    /**
     * Creates an adapter for displaying fuel records with an optional overflow action listener.
     *
     * @param records        the list of fuel records to bind
     * @param actionListener optional callback for deleting a fuel record
     */
    public FuelRecordAdapter(List<FuelRecord> records, OnFuelRecordActionListener actionListener) {
        this.records = records;
        this.actionListener = actionListener;
    }

    /**
     * Inflates a new {@link ViewHolder} for a fuel record card.
     *
     * @param parent   the parent ViewGroup into which the new view will be added
     * @param viewType the view type of the new view
     * @return a new {@link ViewHolder} holding the inflated layout
     */
    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_fuel_record, parent, false);
        return new ViewHolder(view);
    }

    /**
     * Binds station, cost, date/odometer, litre rate, full-tank/partial-fill economy badge, cycle
     * note, and overflow delete menu for the fuel record at {@code position}.
     *
     * @param holder   the view holder to update
     * @param position the index of the fuel record in the backing list
     */
    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        FuelRecord f = records.get(position);
        Context ctx = holder.itemView.getContext();

        holder.tvStation.setText(f.getStationName());
        holder.tvAmount.setText(FormatUtils.formatPkr(f.getAmountPKR()));
        holder.tvDateOdo.setText(f.getDateLabel() + " • " + FormatUtils.formatKmInt(f.getOdometerKm()));
        holder.tvLitresRate.setText(FormatUtils.formatDecimal2(f.getLitres()) + " L @ PKR "
                + FormatUtils.formatDecimal2(f.getPricePerLitre().doubleValue()) + "/L");

        if (f.isFullTank()) {
            holder.tvTankBadge.setBackgroundResource(R.drawable.bg_pill_green);
            holder.tvTankBadge.setTextColor(ContextCompat.getColor(ctx, R.color.accent_green));
            if (f.getCycleEconomyKmL() > 0) {
                holder.tvTankBadge.setText("Full Tank • " + FormatUtils.formatDecimal2(f.getCycleEconomyKmL()) + " km/L");
                holder.tvCycleNote.setVisibility(View.VISIBLE);
                holder.tvCycleNote.setText("Cycle: " + FormatUtils.formatKmInt(f.getCycleDistanceKm())
                        + " / " + FormatUtils.formatDecimal2(f.getCycleTotalLitres())
                        + " L = " + FormatUtils.formatDecimal2(f.getCycleEconomyKmL()) + " km/L");
                holder.tvCycleNote.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary));
            } else if (f.isBaselineFullTank()) {
                holder.tvTankBadge.setText("Full Tank • Baseline");
                holder.tvCycleNote.setVisibility(View.VISIBLE);
                holder.tvCycleNote.setText("Baseline set. Economy calculates on next full tank.");
                holder.tvCycleNote.setTextColor(ContextCompat.getColor(ctx, R.color.text_muted));
            } else {
                holder.tvTankBadge.setText("Full Tank • Pending");
                holder.tvCycleNote.setVisibility(View.VISIBLE);
                holder.tvCycleNote.setText("Needs higher odometer than previous full tank.");
                holder.tvCycleNote.setTextColor(ContextCompat.getColor(ctx, R.color.accent_orange));
            }
        } else {
            holder.tvTankBadge.setBackgroundResource(R.drawable.bg_pill_orange);
            holder.tvTankBadge.setTextColor(ContextCompat.getColor(ctx, R.color.accent_orange));
            holder.tvTankBadge.setText("Partial Fill");
            holder.tvCycleNote.setVisibility(View.VISIBLE);
            holder.tvCycleNote.setText("Economy pending until next full tank.");
            holder.tvCycleNote.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary));
        }

        if (holder.btnMenu != null) {
            holder.btnMenu.setOnClickListener(v -> {
                PopupMenu popup = new PopupMenu(ctx, holder.btnMenu);
                popup.getMenu().add(0, 1, 0, "Delete");
                popup.setOnMenuItemClickListener(item -> {
                    if (item.getItemId() == 1 && actionListener != null) {
                        actionListener.onDeleteFuelRecordClick(f);
                        return true;
                    }
                    return false;
                });
                popup.show();
            });
        }
    }

    /**
     * Returns the total number of fuel records in the adapter.
     *
     * @return the size of the records list
     */
    @Override
    public int getItemCount() {
        return records.size();
    }

    /** ViewHolder caching child views for a refuelling history card. */
    public static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvStation;
        final TextView tvAmount;
        final TextView tvDateOdo;
        final TextView tvLitresRate;
        final TextView tvTankBadge;
        final TextView tvCycleNote;
        public final ImageView btnMenu;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvStation = itemView.findViewById(R.id.tvStationName);
            tvAmount = itemView.findViewById(R.id.tvFuelAmount);
            tvDateOdo = itemView.findViewById(R.id.tvDateAndOdometer);
            tvLitresRate = itemView.findViewById(R.id.tvLitresAndRate);
            tvTankBadge = itemView.findViewById(R.id.tvTankBadge);
            tvCycleNote = itemView.findViewById(R.id.tvFuelCycleNote);
            btnMenu = itemView.findViewById(R.id.btnFuelCardMenu);
        }
    }
}
