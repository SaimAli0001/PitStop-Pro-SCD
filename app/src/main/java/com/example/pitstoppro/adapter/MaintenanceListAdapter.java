package com.example.pitstoppro.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.utils.FormatUtils;

import java.util.List;

/** Sectioned RecyclerView adapter for Maintenance Overview (Screen 10). */
public class MaintenanceListAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public static final int VIEW_HEADER = 0;
    public static final int VIEW_ITEM = 1;

    /** Row model representing either a section header or a maintenance component card. */
    public static class Row {
        public final int viewType;
        public final String sectionTitle;
        public final MaintenanceStatus sectionStatus;
        public final MaintenanceItem item;

        /**
         * Creates a section header row.
         *
         * @param title  the header title text
         * @param status the maintenance status used to style the header icon and text color
         * @return a header {@link Row} instance
         */
        public static Row header(String title, MaintenanceStatus status) {
            return new Row(VIEW_HEADER, title, status, null);
        }

        /**
         * Creates a maintenance item card row.
         *
         * @param item the maintenance item to display in the card
         * @return a card {@link Row} instance
         */
        public static Row card(MaintenanceItem item) {
            return new Row(VIEW_ITEM, null, null, item);
        }

        private Row(int viewType, String sectionTitle, MaintenanceStatus sectionStatus, MaintenanceItem item) {
            this.viewType = viewType;
            this.sectionTitle = sectionTitle;
            this.sectionStatus = sectionStatus;
            this.item = item;
        }
    }

    /** Listener invoked when the user clicks a maintenance component card. */
    public interface OnMaintenanceClickListener {
        /**
         * Called when a maintenance item card is tapped.
         *
         * @param item the tapped maintenance item
         */
        void onMaintenanceClick(MaintenanceItem item);
    }

    private final List<Row> rows;
    private final double currentOdometerKm;
    private final OnMaintenanceClickListener listener;

    /**
     * Creates a sectioned adapter for maintenance overview items.
     *
     * @param rows              ordered list of header and card rows
     * @param currentOdometerKm the active vehicle's current odometer reading in kilometres
     * @param listener          callback invoked when a maintenance card is clicked
     */
    public MaintenanceListAdapter(List<Row> rows, double currentOdometerKm, OnMaintenanceClickListener listener) {
        this.rows = rows;
        this.currentOdometerKm = currentOdometerKm;
        this.listener = listener;
    }

    /**
     * Returns whether the row at {@code position} is a section header ({@link #VIEW_HEADER}) or a
     * maintenance card ({@link #VIEW_ITEM}).
     *
     * @param position the index in the row list
     * @return the view type constant for the row
     */
    @Override
    public int getItemViewType(int position) {
        return rows.get(position).viewType;
    }

    /**
     * Inflates a header or card view holder based on {@code viewType}.
     *
     * @param parent   the parent ViewGroup into which the new view will be added
     * @param viewType either {@link #VIEW_HEADER} or {@link #VIEW_ITEM}
     * @return a new {@link RecyclerView.ViewHolder} for the requested row type
     */
    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == VIEW_HEADER) {
            return new HeaderHolder(inflater.inflate(R.layout.item_maintenance_section_header, parent, false));
        }
        return new CardHolder(inflater.inflate(R.layout.item_maintenance_card, parent, false));
    }

    /**
     * Binds either section header styling or maintenance card progress, status badge, and click
     * handling for the row at {@code position}.
     *
     * @param holder   the view holder to populate
     * @param position the index of the row in the backing list
     */
    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Row row = rows.get(position);
        Context ctx = holder.itemView.getContext();
        if (holder instanceof HeaderHolder) {
            HeaderHolder hh = (HeaderHolder) holder;
            hh.tvSectionTitle.setText(row.sectionTitle);
            if (row.sectionStatus == MaintenanceStatus.OVERDUE) {
                hh.ivSectionIcon.setVisibility(View.VISIBLE);
                hh.ivSectionIcon.setImageResource(R.drawable.ic_warning_triangle);
                hh.tvSectionTitle.setTextColor(ContextCompat.getColor(ctx, R.color.accent_red));
            } else if (row.sectionStatus == MaintenanceStatus.DUE_SOON) {
                hh.ivSectionIcon.setVisibility(View.VISIBLE);
                hh.ivSectionIcon.setImageResource(R.drawable.ic_clock_circle);
                hh.tvSectionTitle.setTextColor(ContextCompat.getColor(ctx, R.color.accent_orange));
            } else {
                hh.ivSectionIcon.setVisibility(View.GONE);
                hh.tvSectionTitle.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary));
            }
            return;
        }

        CardHolder ch = (CardHolder) holder;
        MaintenanceItem item = row.item;
        ch.tvComponentName.setText(item.getComponentName());
        ch.tvLastAndInterval.setText("Last: " + FormatUtils.formatKmInt(item.getLastServiceOdometerKm())
                + " • Interval: " + FormatUtils.formatKmInt(item.getIntervalKm()));
        ch.tvDueAtReading.setText("Due at: " + FormatUtils.formatKmInt(item.getDueAtOdometerKm()));

        double rem = item.remainingKm(currentOdometerKm);
        int usedPct = item.getUsedPercent(currentOdometerKm);
        MaintenanceStatus st = item.getStatus();

        if (st == MaintenanceStatus.OVERDUE) {
            ch.cardRoot.setBackgroundResource(R.drawable.bg_card_overdue_red);
            ch.tvStatusBadge.setBackgroundResource(R.drawable.bg_pill_red);
            ch.tvStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.accent_red));
            ch.tvStatusBadge.setText("Overdue " + FormatUtils.formatKmInt(Math.abs(rem)));
            ch.progressBar.setProgressDrawable(ContextCompat.getDrawable(ctx, R.drawable.progress_bar_red));
            ch.progressBar.setProgress(100);
            ch.tvUsedOrAction.setText("Inspect soon");
            ch.tvUsedOrAction.setTextColor(ContextCompat.getColor(ctx, R.color.accent_red));
        } else if (st == MaintenanceStatus.DUE_SOON) {
            ch.cardRoot.setBackgroundResource(R.drawable.bg_card_duesoon_orange);
            ch.tvStatusBadge.setBackgroundResource(R.drawable.bg_pill_orange);
            ch.tvStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.accent_orange));
            ch.tvStatusBadge.setText("Due in " + FormatUtils.formatKmInt(Math.max(0, rem)));
            ch.progressBar.setProgressDrawable(ContextCompat.getDrawable(ctx, R.drawable.progress_bar_orange));
            ch.progressBar.setProgress(usedPct);
            ch.tvUsedOrAction.setText(usedPct + "% used");
            ch.tvUsedOrAction.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary));
        } else {
            ch.cardRoot.setBackgroundResource(R.drawable.bg_card);
            ch.tvStatusBadge.setBackgroundResource(R.drawable.bg_pill_green);
            ch.tvStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.accent_green));
            ch.tvStatusBadge.setText(FormatUtils.formatKmInt(Math.max(0, rem)) + " left");
            ch.progressBar.setProgressDrawable(ContextCompat.getDrawable(ctx, R.drawable.progress_bar_lime));
            ch.progressBar.setProgress(usedPct);
            ch.tvUsedOrAction.setText(usedPct + "% used");
            ch.tvUsedOrAction.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary));
        }

        ch.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onMaintenanceClick(item);
        });
    }

    /**
     * Returns the total number of rows (headers plus cards).
     *
     * @return the size of the rows list
     */
    @Override
    public int getItemCount() {
        return rows.size();
    }

    static class HeaderHolder extends RecyclerView.ViewHolder {
        final ImageView ivSectionIcon;
        final TextView tvSectionTitle;

        HeaderHolder(@NonNull View itemView) {
            super(itemView);
            ivSectionIcon = itemView.findViewById(R.id.ivSectionIcon);
            tvSectionTitle = itemView.findViewById(R.id.tvSectionTitle);
        }
    }

    static class CardHolder extends RecyclerView.ViewHolder {
        final LinearLayout cardRoot;
        final TextView tvComponentName;
        final TextView tvLastAndInterval;
        final TextView tvStatusBadge;
        final ProgressBar progressBar;
        final TextView tvDueAtReading;
        final TextView tvUsedOrAction;

        CardHolder(@NonNull View itemView) {
            super(itemView);
            cardRoot = itemView.findViewById(R.id.cardMaintenance);
            tvComponentName = itemView.findViewById(R.id.tvComponentName);
            tvLastAndInterval = itemView.findViewById(R.id.tvLastAndInterval);
            tvStatusBadge = itemView.findViewById(R.id.tvStatusBadge);
            progressBar = itemView.findViewById(R.id.progressMaintenance);
            tvDueAtReading = itemView.findViewById(R.id.tvDueAtReading);
            tvUsedOrAction = itemView.findViewById(R.id.tvUsedOrAction);
        }
    }
}
