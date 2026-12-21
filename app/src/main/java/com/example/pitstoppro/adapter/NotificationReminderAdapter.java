package com.example.pitstoppro.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.entity.Reminder;

import java.util.List;

/** RecyclerView adapter rendering persisted Room maintenance reminders with Snooze and Dismiss actions. */
public class NotificationReminderAdapter extends RecyclerView.Adapter<NotificationReminderAdapter.VH> {
    /** Listener invoked when the user taps Snooze or Dismiss on a reminder card. */
    public interface Listener {
        /**
         * Called when the user chooses to snooze a reminder.
         *
         * @param reminder the reminder to snooze
         */
        void onSnooze(Reminder reminder);

        /**
         * Called when the user chooses to dismiss a reminder.
         *
         * @param reminder the reminder to dismiss
         */
        void onDismiss(Reminder reminder);
    }

    private final List<Reminder> items;
    private final Listener listener;

    /**
     * Creates an adapter for displaying maintenance reminders.
     *
     * @param items    the list of reminders to bind
     * @param listener callback listener for snooze and dismiss actions
     */
    public NotificationReminderAdapter(List<Reminder> items, Listener listener) {
        this.items = items;
        this.listener = listener;
    }

    /**
     * Inflates a new {@link VH} for a reminder item card.
     *
     * @param parent   the parent ViewGroup into which the new view will be added
     * @param viewType the view type of the new view
     * @return a new {@link VH} wrapping the inflated layout
     */
    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_reminder, parent, false);
        return new VH(v);
    }

    /**
     * Binds reminder title, message, status color, and action buttons (hidden when dismissed or
     * resolved).
     *
     * @param h        the view holder to update
     * @param position the index of the reminder in the backing list
     */
    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Reminder r = items.get(position);
        h.tvTitle.setText(r.getTitle());
        h.tvMessage.setText(r.getMessage() == null || r.getMessage().isEmpty()
                ? "Due at " + Math.round(r.getTriggerOdometerKm()) + " km"
                : r.getMessage());

        String status = r.getStatus() == null ? "PENDING" : r.getStatus();
        h.tvStatus.setText(status);
        if ("PENDING".equals(status) || "SENT".equals(status)) {
            h.tvStatus.setTextColor(ContextCompat.getColor(h.itemView.getContext(), R.color.accent_orange));
        } else if ("SNOOZED".equals(status)) {
            h.tvStatus.setTextColor(ContextCompat.getColor(h.itemView.getContext(), R.color.accent_blue));
        } else {
            h.tvStatus.setTextColor(ContextCompat.getColor(h.itemView.getContext(), R.color.text_muted));
        }

        boolean actionable = !"DISMISSED".equals(status) && !"RESOLVED".equals(status);
        h.actionsRow.setVisibility(actionable ? View.VISIBLE : View.GONE);
        h.btnSnooze.setOnClickListener(v -> {
            if (listener != null) listener.onSnooze(r);
        });
        h.btnDismiss.setOnClickListener(v -> {
            if (listener != null) listener.onDismiss(r);
        });
    }

    /**
     * Returns the total number of reminder items.
     *
     * @return the size of the items list
     */
    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView tvTitle;
        final TextView tvMessage;
        final TextView tvStatus;
        final View actionsRow;
        final TextView btnSnooze;
        final TextView btnDismiss;

        VH(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvReminderTitle);
            tvMessage = itemView.findViewById(R.id.tvReminderMessage);
            tvStatus = itemView.findViewById(R.id.tvReminderStatus);
            actionsRow = itemView.findViewById(R.id.layoutReminderActions);
            btnSnooze = itemView.findViewById(R.id.btnReminderSnooze);
            btnDismiss = itemView.findViewById(R.id.btnReminderDismiss);
        }
    }
}
