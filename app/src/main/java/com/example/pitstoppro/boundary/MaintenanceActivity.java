package com.example.pitstoppro.boundary;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.adapter.ServiceHistoryAdapter;
import com.example.pitstoppro.control.MaintenanceController;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.FormatUtils;
import com.example.pitstoppro.utils.UiInsetsHelper;

/**
 * SCD Maintenance Boundary Activity implementing Maintenance Item inspection, interval editing,
 * and Completed Service submission when opened with {@link Constants#EXTRA_MAINTENANCE_ITEM_ID}
 * (or as {@link MaintenanceDetailActivity}), and maintenance listing ({@link MaintenanceTabFragment})
 * otherwise, via {@link MaintenanceController}.
 */
public class MaintenanceActivity extends AppCompatActivity {
    private static final String TAG_MAINT_FRAGMENT = "scd_maintenance_fragment";
    private final MaintenanceController controller = new MaintenanceController();

    private boolean detailMode = false;
    private long itemId = -1L;
    private MaintenanceItem currentItem;
    private Vehicle currentVehicle;

    private View scrollContent;
    private TextView tvEmptyState;
    private TextView tvTitle;
    private TextView tvSubtitle;
    private LinearLayout cardProgress;
    private TextView tvBadge;
    private TextView tvPercent;
    private ProgressBar progressBar;
    private TextView tvDriven;
    private TextView tvNextDue;
    private TextView tvLastDate;
    private TextView tvLastOdo;
    private TextView tvInterval;
    private TextView tvEarlyAlert;
    private RecyclerView rvServiceHistory;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        itemId = getIntent().getLongExtra(Constants.EXTRA_MAINTENANCE_ITEM_ID, -1L);
        detailMode = itemId > 0 || (this instanceof MaintenanceDetailActivity);

        if (!detailMode) {
            setContentView(R.layout.activity_boundary_host);
            UiInsetsHelper.setupEdgeToEdge(this, findViewById(R.id.boundary_host_root));
            if (getSupportFragmentManager().findFragmentByTag(TAG_MAINT_FRAGMENT) == null) {
                getSupportFragmentManager()
                        .beginTransaction()
                        .replace(R.id.boundary_fragment_container, new MaintenanceTabFragment(), TAG_MAINT_FRAGMENT)
                        .commitNowAllowingStateLoss();
            }
            return;
        }

        setContentView(R.layout.activity_maintenance_detail);
        View root = findViewById(R.id.maintDetailRoot);
        UiInsetsHelper.setupEdgeToEdge(this, root, findViewById(R.id.bottomNavRoot));
        BottomNavHelper.setupForDetailActivity(this, root, Constants.TAB_RECORDS);

        scrollContent = findViewById(R.id.scrollMaintDetail);
        tvEmptyState = findViewById(R.id.tvMaintDetailEmpty);
        tvTitle = findViewById(R.id.tvMaintDetailTitle);
        tvSubtitle = findViewById(R.id.tvMaintDetailSubtitle);
        cardProgress = findViewById(R.id.cardMaintDetailProgress);
        tvBadge = findViewById(R.id.tvMaintDetailBadge);
        tvPercent = findViewById(R.id.tvMaintDetailPercent);
        progressBar = findViewById(R.id.progressMaintDetail);
        tvDriven = findViewById(R.id.tvMaintDetailDriven);
        tvNextDue = findViewById(R.id.tvMaintDetailNextDue);
        tvLastDate = findViewById(R.id.tvMaintLastDate);
        tvLastOdo = findViewById(R.id.tvMaintLastOdo);
        tvInterval = findViewById(R.id.tvMaintInterval);
        tvEarlyAlert = findViewById(R.id.tvMaintEarlyAlert);
        rvServiceHistory = findViewById(R.id.rvServiceHistory);
        rvServiceHistory.setLayoutManager(new LinearLayoutManager(this));

        findViewById(R.id.btnBackMaintDetail).setOnClickListener(v -> finish());
        findViewById(R.id.btnEditInterval).setOnClickListener(v -> showEditIntervalDialog());
        findViewById(R.id.btnLogCompletedService).setOnClickListener(v -> showLogServiceDialog());

        bindData();
    }

    /**
     * Returns the controller handling maintenance schedules, interval updates, and service logging.
     *
     * @return the {@link MaintenanceController} instance
     */
    public MaintenanceController getMaintenanceController() {
        return controller;
    }

    /** Refreshes the detail view when in detail mode, or rebinds the hosted {@link MaintenanceTabFragment}. */
    public void showMaintenanceList() {
        if (isFinishing() || isDestroyed()) return;
        if (detailMode) {
            bindData();
            return;
        }
        Fragment f = getSupportFragmentManager().findFragmentByTag(TAG_MAINT_FRAGMENT);
        if (f instanceof MaintenanceTabFragment && f.isAdded()) {
            ((MaintenanceTabFragment) f).bindData();
        }
    }

    /**
     * Records a completed service for {@code targetItemId}, refreshes the UI, and invokes
     * {@code onDone} upon completion.
     *
     * @param targetItemId ID of the maintenance item being serviced
     * @param odometerKm   odometer reading at service time in kilometres
     * @param workshop     workshop name text
     * @param costPkr      service cost in PKR
     * @param notes        optional service notes
     * @param dateLabel    display date label for the service record
     * @param onDone       optional callback invoked after saving completes
     */
    public void submitService(long targetItemId, double odometerKm, String workshop,
                              double costPkr, String notes, String dateLabel, Runnable onDone) {
        controller.logCompletedServiceAsync(targetItemId, odometerKm, workshop, costPkr, notes, dateLabel, () -> {
            showMaintenanceList();
            if (onDone != null) onDone.run();
        });
    }

    /**
     * Launches {@link MaintenanceActivity} in detail mode for the given maintenance item.
     *
     * @param targetItemId ID of the maintenance item to display
     */
    public void openMaintenanceDetail(long targetItemId) {
        Intent intent = new Intent(this, MaintenanceActivity.class);
        intent.putExtra(Constants.EXTRA_MAINTENANCE_ITEM_ID, targetItemId);
        startActivity(intent);
    }

    private void bindData() {
        if (!detailMode || scrollContent == null) return;
        controller.getItemDetailBundleAsync(itemId, bundle -> {
            if (isFinishing() || bundle == null) return;
            MaintenanceItem item = bundle.item;
            Vehicle v = bundle.vehicle;
            currentItem = item;
            currentVehicle = v;

            if (item == null) {
                scrollContent.setVisibility(View.GONE);
                tvEmptyState.setVisibility(View.VISIBLE);
                tvTitle.setText("Maintenance Item");
                tvSubtitle.setText("Not configured");
                return;
            }
            scrollContent.setVisibility(View.VISIBLE);
            tvEmptyState.setVisibility(View.GONE);

            double currentOdo = v != null ? v.getCurrentOdometerKm() : 0.0;
            item.updateStatus(currentOdo);

            tvTitle.setText(item.getComponentName());
            if (v != null) {
                String regSuffix = v.getRegistrationNo().isEmpty() ? "" : " • " + v.getRegistrationNo();
                tvSubtitle.setText(v.getDisplayName() + regSuffix);
            }

            double rem = item.remainingKm(currentOdo);
            int pct = item.getUsedPercent(currentOdo);
            double driven = item.getDrivenSinceLastService(currentOdo);

            tvDriven.setText(FormatUtils.formatKmInt(driven) + " driven since last service");
            String nextDueText = item.getIntervalKm() > 0
                    ? "Next due: " + FormatUtils.formatKmInt(item.getDueAtOdometerKm())
                    : "Date-scheduled service";
            tvNextDue.setText(nextDueText);
            tvLastDate.setText(item.getLastServiceDateLabel());
            tvLastOdo.setText(FormatUtils.formatKmInt(item.getLastServiceOdometerKm()));
            tvInterval.setText(item.getIntervalKm() > 0
                    ? FormatUtils.formatKmInt(item.getIntervalKm())
                    : (item.getIntervalDays() != null ? item.getIntervalDays() + " days" : "Not set"));
            tvEarlyAlert.setText(item.getIntervalKm() > 0
                    ? FormatUtils.formatKmInt(item.getEarlyAlertKm()) + " before"
                    : (item.getEarlyAlertDays() != null ? item.getEarlyAlertDays() + " days before" : "—"));

            MaintenanceStatus st = item.getStatus();
            if (st == MaintenanceStatus.OVERDUE) {
                cardProgress.setBackgroundResource(R.drawable.bg_card_overdue_red);
                tvBadge.setBackgroundResource(R.drawable.bg_pill_red);
                tvBadge.setTextColor(ContextCompat.getColor(this, R.color.accent_red));
                tvBadge.setText(item.getIntervalKm() > 0
                        ? "Overdue " + FormatUtils.formatKmInt(Math.abs(rem))
                        : "Overdue");
                tvPercent.setTextColor(ContextCompat.getColor(this, R.color.accent_red));
                tvPercent.setText("100%");
                progressBar.setProgressDrawable(ContextCompat.getDrawable(this, R.drawable.progress_bar_red));
                progressBar.setProgress(100);
            } else if (st == MaintenanceStatus.DUE_SOON) {
                cardProgress.setBackgroundResource(R.drawable.bg_card_duesoon_orange);
                tvBadge.setBackgroundResource(R.drawable.bg_pill_orange);
                tvBadge.setTextColor(ContextCompat.getColor(this, R.color.accent_orange));
                tvBadge.setText(item.getIntervalKm() > 0
                        ? "Due in " + FormatUtils.formatKmInt(Math.max(0, rem))
                        : "Due Soon");
                tvPercent.setTextColor(ContextCompat.getColor(this, R.color.accent_orange));
                tvPercent.setText(pct + "%");
                progressBar.setProgressDrawable(ContextCompat.getDrawable(this, R.drawable.progress_bar_orange));
                progressBar.setProgress(pct);
            } else {
                cardProgress.setBackgroundResource(R.drawable.bg_card);
                tvBadge.setBackgroundResource(R.drawable.bg_pill_green);
                tvBadge.setTextColor(ContextCompat.getColor(this, R.color.accent_green));
                tvBadge.setText(item.getIntervalKm() > 0
                        ? FormatUtils.formatKmInt(Math.max(0, rem)) + " left"
                        : "On Track");
                tvPercent.setTextColor(ContextCompat.getColor(this, R.color.accent_lime));
                tvPercent.setText(pct + "%");
                progressBar.setProgressDrawable(ContextCompat.getDrawable(this, R.drawable.progress_bar_lime));
                progressBar.setProgress(pct);
            }

            rvServiceHistory.setAdapter(new ServiceHistoryAdapter(item.getServiceHistory()));
        });
    }

    private void showEditIntervalDialog() {
        MaintenanceItem item = currentItem;
        if (item == null) return;

        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad, pad, pad);

        EditText etInterval = new EditText(this);
        etInterval.setHint("Interval (km, e.g. 5000)");
        etInterval.setInputType(InputType.TYPE_CLASS_NUMBER);
        etInterval.setText(String.valueOf(Math.round(item.getIntervalKm())));
        etInterval.setTextColor(ContextCompat.getColor(this, R.color.text_primary));

        EditText etThreshold = new EditText(this);
        etThreshold.setHint("Early alert threshold (km before)");
        etThreshold.setInputType(InputType.TYPE_CLASS_NUMBER);
        etThreshold.setText(String.valueOf(Math.round(item.getEarlyAlertKm())));
        etThreshold.setTextColor(ContextCompat.getColor(this, R.color.text_primary));

        EditText etDays = new EditText(this);
        etDays.setHint("Optional interval (days, e.g. 180)");
        etDays.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (item.getIntervalDays() != null) {
            etDays.setText(String.valueOf(item.getIntervalDays()));
        }
        etDays.setTextColor(ContextCompat.getColor(this, R.color.text_primary));

        container.addView(etInterval);
        container.addView(etThreshold);
        container.addView(etDays);

        new AlertDialog.Builder(this)
                .setTitle("Edit " + item.getComponentName() + " Interval")
                .setView(container)
                .setPositiveButton("Save", (d, w) -> {
                    try {
                        double interval = Double.parseDouble(etInterval.getText().toString().trim());
                        double threshold = Double.parseDouble(etThreshold.getText().toString().trim());
                        String daysRaw = etDays.getText().toString().trim();
                        Integer days = daysRaw.isEmpty() ? null : Integer.parseInt(daysRaw);
                        if ((interval <= 0 && (days == null || days <= 0)) || threshold < 0) {
                            Toast.makeText(this, "Enter valid positive km or day interval", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        controller.updateIntervalAsync(
                                item.getItemId(), interval, threshold, days, 7, () -> {
                                    Toast.makeText(this, "Interval updated", Toast.LENGTH_SHORT).show();
                                    bindData();
                                });
                    } catch (NumberFormatException ex) {
                        Toast.makeText(this, "Invalid numeric input", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNeutralButton("Delete Item", (d, w) ->
                        controller.deleteItemAsync(item.getItemId(), () -> {
                            Toast.makeText(this, "Maintenance item deleted", Toast.LENGTH_SHORT).show();
                            finish();
                        }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showLogServiceDialog() {
        MaintenanceItem item = currentItem;
        if (item == null) return;
        double currentOdo = currentVehicle != null ? currentVehicle.getCurrentOdometerKm() : 0.0;

        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad, pad, pad);

        EditText etWorkshop = new EditText(this);
        etWorkshop.setHint("Workshop name");
        etWorkshop.setTextColor(ContextCompat.getColor(this, R.color.text_primary));

        EditText etOdo = new EditText(this);
        etOdo.setHint("Service odometer (km)");
        etOdo.setInputType(InputType.TYPE_CLASS_NUMBER);
        etOdo.setText(String.valueOf(Math.round(currentOdo)));
        etOdo.setTextColor(ContextCompat.getColor(this, R.color.text_primary));

        EditText etCost = new EditText(this);
        etCost.setHint("Amount (PKR, optional)");
        etCost.setInputType(InputType.TYPE_CLASS_NUMBER);
        etCost.setTextColor(ContextCompat.getColor(this, R.color.text_primary));

        container.addView(etWorkshop);
        container.addView(etOdo);
        container.addView(etCost);

        new AlertDialog.Builder(this)
                .setTitle("Log Completed Service")
                .setView(container)
                .setPositiveButton("Save Service", (d, w) -> {
                    try {
                        String workshop = etWorkshop.getText().toString().trim();
                        double odo = Double.parseDouble(etOdo.getText().toString().trim());
                        double cost = etCost.getText().toString().trim().isEmpty()
                                ? 0.0 : Double.parseDouble(etCost.getText().toString().trim());
                        if (odo < 0 || cost < 0) {
                            Toast.makeText(this, "Odometer and cost must be non-negative", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        String dateStr = new java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.US)
                                .format(new java.util.Date());
                        controller.logCompletedServiceAsync(
                                item.getItemId(), odo, workshop, cost, "Completed Service", dateStr, () -> {
                                    Toast.makeText(this, "Service logged & due baseline updated", Toast.LENGTH_SHORT).show();
                                    bindData();
                                });
                    } catch (NumberFormatException ex) {
                        Toast.makeText(this, "Enter valid odometer and cost", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
