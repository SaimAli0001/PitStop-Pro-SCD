package com.example.pitstoppro.adapter;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.entity.ActivityFeedItem;

import java.util.List;

/** RecyclerView adapter for Dashboard Recent Activity and Vehicle Profile Recent Vehicle Logs. */
public class RecentActivityAdapter extends RecyclerView.Adapter<RecentActivityAdapter.ViewHolder> {

    public interface OnActivityClickListener {
        void onActivityClick(ActivityFeedItem item);
    }

    private final List<ActivityFeedItem> items;
    private final boolean compactProfileMode;
    private final OnActivityClickListener listener;

    public RecentActivityAdapter(List<ActivityFeedItem> items,
                                 boolean compactProfileMode,
                                 OnActivityClickListener listener) {
        this.items = items;
        this.compactProfileMode = compactProfileMode;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_recent_activity, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ActivityFeedItem item = items.get(position);
        Context ctx = holder.itemView.getContext();

        holder.tvTitle.setText(item.getTitle());
        holder.tvSubtitle.setText(item.getSubtitle());

        if (compactProfileMode) {
            holder.iconContainer.setVisibility(View.GONE);
            holder.tvAmount.setVisibility(View.GONE);
            holder.ivChevron.setVisibility(View.VISIBLE);
        } else {
            holder.iconContainer.setVisibility(View.VISIBLE);
            if (item.getType() == ActivityFeedItem.Type.TRIP) {
                holder.iconContainer.setBackgroundResource(R.drawable.bg_icon_box_blue);
                holder.ivIcon.setImageResource(R.drawable.ic_nav_garage);
                ImageViewCompat.setImageTintList(holder.ivIcon,
                        ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.accent_blue)));
            } else if (item.getType() == ActivityFeedItem.Type.FUEL) {
                holder.iconContainer.setBackgroundResource(R.drawable.bg_icon_box_lime);
                holder.ivIcon.setImageResource(R.drawable.ic_fuel_pump);
                ImageViewCompat.setImageTintList(holder.ivIcon,
                        ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.accent_lime)));
            } else {
                holder.iconContainer.setBackgroundResource(R.drawable.bg_icon_box_green);
                holder.ivIcon.setImageResource(R.drawable.ic_wrench);
                ImageViewCompat.setImageTintList(holder.ivIcon,
                        ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.accent_green)));
            }

            if (item.getTrailingAmount() != null && !item.getTrailingAmount().isEmpty()) {
                holder.tvAmount.setVisibility(View.VISIBLE);
                holder.tvAmount.setText(item.getTrailingAmount());
                holder.ivChevron.setVisibility(View.GONE);
            } else {
                holder.tvAmount.setVisibility(View.GONE);
                holder.ivChevron.setVisibility(View.VISIBLE);
            }
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onActivityClick(item);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final FrameLayout iconContainer;
        final ImageView ivIcon;
        final TextView tvTitle;
        final TextView tvSubtitle;
        final TextView tvAmount;
        final ImageView ivChevron;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            iconContainer = itemView.findViewById(R.id.iconContainer);
            ivIcon = itemView.findViewById(R.id.ivItemIcon);
            tvTitle = itemView.findViewById(R.id.tvActivityTitle);
            tvSubtitle = itemView.findViewById(R.id.tvActivitySubtitle);
            tvAmount = itemView.findViewById(R.id.tvActivityAmount);
            ivChevron = itemView.findViewById(R.id.ivChevron);
        }
    }
}
