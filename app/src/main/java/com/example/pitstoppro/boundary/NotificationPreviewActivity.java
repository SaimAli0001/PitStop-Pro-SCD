package com.example.pitstoppro.boundary;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.adapter.NotificationReminderAdapter;
import com.example.pitstoppro.control.MaintenanceController;
import com.example.pitstoppro.entity.Reminder;
import com.example.pitstoppro.utils.UiInsetsHelper;

/** Displays persisted maintenance alert reminders with Snooze and Dismiss actions. */
public class NotificationPreviewActivity extends AppCompatActivity {
    private final MaintenanceController controller = new MaintenanceController();
    private View emptyStateCard;
    private RecyclerView rvReminders;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notification_preview);
        UiInsetsHelper.setupEdgeToEdge(this, findViewById(R.id.notifPreviewRoot));

        emptyStateCard = findViewById(R.id.notifEmptyStateCard);
        rvReminders = findViewById(R.id.rvNotifReminders);
        rvReminders.setLayoutManager(new LinearLayoutManager(this));

        findViewById(R.id.btnBackFromNotifShade).setOnClickListener(v -> finish());
        bindData();
    }

    @Override
    protected void onResume() {
        super.onResume();
        bindData();
    }

    private void bindData() {
        controller.getRemindersAsync(reminders -> {
            if (isFinishing() || rvReminders == null) return;
            if (reminders == null || reminders.isEmpty()) {
                emptyStateCard.setVisibility(View.VISIBLE);
                rvReminders.setVisibility(View.GONE);
                return;
            }
            emptyStateCard.setVisibility(View.GONE);
            rvReminders.setVisibility(View.VISIBLE);
            rvReminders.setAdapter(new NotificationReminderAdapter(reminders, new NotificationReminderAdapter.Listener() {
                @Override
                public void onSnooze(Reminder reminder) {
                    controller.snoozeReminderAsync(reminder.getReminderId(), 3, () -> {
                        Toast.makeText(NotificationPreviewActivity.this, "Reminder snoozed for 3 days", Toast.LENGTH_SHORT).show();
                        bindData();
                    });
                }

                @Override
                public void onDismiss(Reminder reminder) {
                    controller.dismissReminderAsync(reminder.getReminderId(), () -> {
                        Toast.makeText(NotificationPreviewActivity.this, "Reminder dismissed", Toast.LENGTH_SHORT).show();
                        bindData();
                    });
                }
            }));
        });
    }
}
