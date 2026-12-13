package com.example.pitstoppro.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.FormatUtils;
import com.example.pitstoppro.utils.ImageLoadUtils;
import com.google.android.material.imageview.ShapeableImageView;

import java.util.List;

/** RecyclerView adapter for My Garage vehicle cards (Screen 03). */
public class VehicleGarageAdapter extends RecyclerView.Adapter<VehicleGarageAdapter.ViewHolder> {

    public interface OnVehicleActionListener {
        void onSelectVehicle(Vehicle vehicle);
        void onOpenProfile(Vehicle vehicle);
        void onEditVehicle(Vehicle vehicle);
        void onDeleteVehicle(Vehicle vehicle);
    }

    private final List<Vehicle> vehicles;
    private final OnVehicleActionListener listener;

    public VehicleGarageAdapter(List<Vehicle> vehicles, OnVehicleActionListener listener) {
        this.vehicles = vehicles;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_garage_vehicle, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Vehicle v = vehicles.get(position);
        Context ctx = holder.itemView.getContext();

        boolean loaded = ImageLoadUtils.loadPhotoIntoImageView(holder.ivPhoto, v.getPhotoPath());
        holder.ivPhoto.setVisibility(loaded ? View.VISIBLE : View.GONE);
        holder.layoutPlaceholder.setVisibility(loaded ? View.GONE : View.VISIBLE);
        holder.tvPlaceholderStyle.setText(v.getBodyStyle() + " • No photo uploaded");

        holder.tvTitle.setText(v.getDisplayNameWithYear());
        holder.tvOdo.setText(FormatUtils.formatKmInt(v.getCurrentOdometerKm()));

        StringBuilder meta = new StringBuilder();
        if (!v.getRegistrationNo().isEmpty()) {
            meta.append(v.getRegistrationNo()).append("  •  ");
        }
        meta.append(v.getBodyStyle()).append("  •  ").append(v.getFuelType());
        holder.tvMeta.setText(meta.toString());
        holder.tvStatusSummary.setText(v.getGarageStatusSummary());

        if (v.isActive()) {
            holder.cardRoot.setBackgroundResource(R.drawable.bg_card_active_lime);
            holder.tvActiveBadge.setVisibility(View.VISIBLE);
            holder.tvActionLabel.setText("Open Profile  ›");
            holder.tvActionLabel.setTextColor(ContextCompat.getColor(ctx, R.color.accent_lime));
        } else {
            holder.cardRoot.setBackgroundResource(R.drawable.bg_card);
            holder.tvActiveBadge.setVisibility(View.GONE);
            holder.tvActionLabel.setText("Select  ›");
            holder.tvActionLabel.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary));
        }

        MaintenanceStatus st = v.getGarageStatusType();
        if (st == MaintenanceStatus.OVERDUE) {
            holder.badgeContainer.setBackgroundResource(R.drawable.bg_pill_red);
            holder.ivStatusIcon.setVisibility(View.VISIBLE);
            holder.ivStatusIcon.setImageResource(R.drawable.ic_warning_triangle);
            holder.tvStatusSummary.setTextColor(ContextCompat.getColor(ctx, R.color.accent_red));
        } else if (st == MaintenanceStatus.DUE_SOON) {
            holder.badgeContainer.setBackgroundResource(R.drawable.bg_pill_orange);
            holder.ivStatusIcon.setVisibility(View.VISIBLE);
            holder.ivStatusIcon.setImageResource(R.drawable.ic_clock_circle);
            holder.tvStatusSummary.setTextColor(ContextCompat.getColor(ctx, R.color.accent_orange));
        } else if (st == MaintenanceStatus.ON_TRACK) {
            holder.badgeContainer.setBackgroundResource(R.drawable.bg_pill_green);
            holder.ivStatusIcon.setVisibility(View.VISIBLE);
            holder.ivStatusIcon.setImageResource(R.drawable.ic_check_circle);
            holder.tvStatusSummary.setTextColor(ContextCompat.getColor(ctx, R.color.accent_green));
        } else {
            holder.badgeContainer.setBackgroundResource(R.drawable.bg_pill_dark);
            holder.ivStatusIcon.setVisibility(View.GONE);
            holder.tvStatusSummary.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary));
        }

        holder.cardRoot.setOnClickListener(view -> {
            if (listener == null) return;
            if (v.isActive()) {
                listener.onOpenProfile(v);
            } else {
                listener.onSelectVehicle(v);
            }
        });
        holder.tvActionLabel.setOnClickListener(view -> {
            if (listener == null) return;
            if (v.isActive()) {
                listener.onOpenProfile(v);
            } else {
                listener.onSelectVehicle(v);
            }
        });
        holder.btnMore.setOnClickListener(view -> showOverflowMenu(view, v));
    }

    private void showOverflowMenu(View anchor, Vehicle vehicle) {
        PopupMenu popup = new PopupMenu(anchor.getContext(), anchor);
        popup.getMenu().add(0, 1, 0, "Edit Vehicle");
        popup.getMenu().add(0, 2, 1, "Delete Vehicle");
        popup.setOnMenuItemClickListener(item -> {
            if (listener == null) return false;
            if (item.getItemId() == 1) {
                listener.onEditVehicle(vehicle);
                return true;
            } else if (item.getItemId() == 2) {
                listener.onDeleteVehicle(vehicle);
                return true;
            }
            return false;
        });
        popup.show();
    }

    @Override
    public int getItemCount() {
        return vehicles.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final LinearLayout cardRoot;
        final ShapeableImageView ivPhoto;
        final View layoutPlaceholder;
        final TextView tvPlaceholderStyle;
        final TextView tvActiveBadge;
        final TextView tvTitle;
        final TextView tvOdo;
        final TextView tvMeta;
        final LinearLayout badgeContainer;
        final ImageView ivStatusIcon;
        final TextView tvStatusSummary;
        final TextView tvActionLabel;
        final ImageView btnMore;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            cardRoot = itemView.findViewById(R.id.cardRoot);
            ivPhoto = itemView.findViewById(R.id.ivVehiclePhoto);
            layoutPlaceholder = itemView.findViewById(R.id.layoutItemCarPlaceholder);
            tvPlaceholderStyle = itemView.findViewById(R.id.tvItemPlaceholderStyle);
            tvActiveBadge = itemView.findViewById(R.id.tvActiveBadge);
            tvTitle = itemView.findViewById(R.id.tvVehicleTitle);
            tvOdo = itemView.findViewById(R.id.tvVehicleOdo);
            tvMeta = itemView.findViewById(R.id.tvVehicleMeta);
            badgeContainer = itemView.findViewById(R.id.badgeContainer);
            ivStatusIcon = itemView.findViewById(R.id.ivStatusIcon);
            tvStatusSummary = itemView.findViewById(R.id.tvStatusSummary);
            tvActionLabel = itemView.findViewById(R.id.tvActionLabel);
            btnMore = itemView.findViewById(R.id.btnVehicleMore);
        }
    }
}
