package com.example.pitstoppro.boundary;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.MainActivity;
import com.example.pitstoppro.R;
import com.example.pitstoppro.adapter.TripHistoryAdapter;
import com.example.pitstoppro.control.TripTrackingController;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.FormatUtils;
import com.example.pitstoppro.utils.UiInsetsHelper;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Screen 06 - Trip History boundary activity with empty state. */
public class TripHistoryActivity extends AppCompatActivity {
    private final TripTrackingController controller = new TripTrackingController();

    private TextView tvVehicleSubtitle;
    private TextView filterToday;
    private TextView filterWeek;
    private TextView filterMonth;
    private TextView filterCustom;
    private TextView tvSummaryLabel;
    private TextView tvTotalDistance;
    private TextView tvTripCount;
    private TextView tvEmpty;
    private RecyclerView rvTripHistory;

    private String currentFilter = "This Week";
    private TripHistoryAdapter currentAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_trip_history);
        View root = findViewById(R.id.tripHistoryRoot);
        UiInsetsHelper.setupEdgeToEdge(this, root);
        BottomNavHelper.setupForDetailActivity(this, root, Constants.TAB_TRIPS);

        tvVehicleSubtitle = findViewById(R.id.tvTripHistoryVehicle);
        filterToday = findViewById(R.id.filterTripToday);
        filterWeek = findViewById(R.id.filterTripWeek);
        filterMonth = findViewById(R.id.filterTripMonth);
        filterCustom = findViewById(R.id.filterTripCustom);
        tvSummaryLabel = findViewById(R.id.tvHistorySummaryLabel);
        tvTotalDistance = findViewById(R.id.tvHistoryTotalDistance);
        tvTripCount = findViewById(R.id.tvHistoryTripCount);
        tvEmpty = findViewById(R.id.tvTripHistoryEmpty);
        rvTripHistory = findViewById(R.id.rvTripHistory);
        rvTripHistory.setLayoutManager(new LinearLayoutManager(this));

        findViewById(R.id.btnBackTripHistory).setOnClickListener(v -> finish());
        findViewById(R.id.btnLiveMapPill).setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            intent.putExtra(Constants.EXTRA_TARGET_TAB, Constants.TAB_TRIPS);
            startActivity(intent);
            finish();
        });

        filterToday.setOnClickListener(v -> { currentFilter = "Today"; bindData(); });
        filterWeek.setOnClickListener(v -> { currentFilter = "This Week"; bindData(); });
        filterMonth.setOnClickListener(v -> { currentFilter = "This Month"; bindData(); });
        filterCustom.setOnClickListener(v -> {
            String[] ranges = {"Last 3 Days", "Last 7 Days", "Last 30 Days", "Last 90 Days", "Choose Start & End Date..."};
            new AlertDialog.Builder(this)
                    .setTitle("Custom Date Range")
                    .setItems(ranges, (d, which) -> {
                        if (which < 4) {
                            currentFilter = ranges[which];
                            bindData();
                        } else {
                            openCustomDateRangePickers();
                        }
                    })
                    .show();
        });

        bindData();
    }

    @Override
    protected void onResume() {
        super.onResume();
        bindData();
    }

    private void bindData() {
        styleTab(filterToday, "Today".equals(currentFilter));
        styleTab(filterWeek, "This Week".equals(currentFilter));
        styleTab(filterMonth, "This Month".equals(currentFilter));
        styleTab(filterCustom, isCustomFilter(currentFilter));

        controller.getTripHistoryBundleAsync(currentFilter, bundle -> {
            if (isFinishing() || bundle == null) return;
            Vehicle v = bundle.activeVehicle;
            if (v == null) {
                tvVehicleSubtitle.setText("No vehicle selected");
            } else {
                String regSuffix = v.getRegistrationNo().isEmpty() ? "" : " • " + v.getRegistrationNo();
                tvVehicleSubtitle.setText(v.getDisplayName() + regSuffix);
            }

            List<Trip> list = bundle.trips;
            double total = controller.computeTotalDistance(list);
            tvSummaryLabel.setText("Total Distance (" + formatSummaryFilterLabel(currentFilter) + ")");
            tvTotalDistance.setText(FormatUtils.formatKmOneDecimal(total));
            tvTripCount.setText(list.size() + (list.size() == 1 ? " Trip" : " Trips"));

            if (list.isEmpty()) {
                tvEmpty.setVisibility(View.VISIBLE);
                rvTripHistory.setVisibility(View.GONE);
            } else {
                tvEmpty.setVisibility(View.GONE);
                rvTripHistory.setVisibility(View.VISIBLE);
                if (currentAdapter != null) {
                    currentAdapter.destroyMapViews();
                }
                currentAdapter = new TripHistoryAdapter(list, bundle.samplesByTripId,
                        new TripHistoryAdapter.OnTripClickListener() {
                            @Override
                            public void onTripClick(Trip trip) {
                                Intent i = new Intent(TripHistoryActivity.this, TripActivity.class);
                                i.putExtra(Constants.EXTRA_TRIP_ID, trip.getTripId());
                                startActivity(i);
                            }

                            @Override
                            public void onDeleteTripClick(Trip trip) {
                                TripDeleteDialogHelper.show(TripHistoryActivity.this, trip, controller,
                                        TripHistoryActivity.this::bindData);
                            }
                        });
                rvTripHistory.setAdapter(currentAdapter);
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (currentAdapter != null) {
            currentAdapter.destroyMapViews();
            currentAdapter = null;
        }
        super.onDestroy();
    }

    private void styleTab(TextView tv, boolean active) {
        if (active) {
            tv.setBackgroundResource(R.drawable.bg_btn_lime);
            tv.setTextColor(ContextCompat.getColor(this, R.color.accent_lime_text_on));
        } else {
            tv.setBackground(null);
            tv.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        }
    }

    private void openCustomDateRangePickers() {
        LocalDate today = LocalDate.now();
        DatePickerDialog startPicker = new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            LocalDate start = LocalDate.of(year, month + 1, dayOfMonth);
            DatePickerDialog endPicker = new DatePickerDialog(this, (v2, ey, em, ed) -> {
                LocalDate end = LocalDate.of(ey, em + 1, ed);
                if (end.isBefore(start)) {
                    Toast.makeText(this, "End date adjusted to match start date range", Toast.LENGTH_SHORT).show();
                }
                currentFilter = String.format(Locale.US, "Custom: %s..%s", start, end);
                bindData();
            }, today.getYear(), today.getMonthValue() - 1, today.getDayOfMonth());
            endPicker.setTitle("Select End Date");
            endPicker.show();
        }, today.getYear(), today.getMonthValue() - 1, today.getDayOfMonth());
        startPicker.setTitle("Select Start Date");
        startPicker.show();
    }

    private static boolean isCustomFilter(String filter) {
        return filter != null
                && !"Today".equals(filter)
                && !"This Week".equals(filter)
                && !"This Month".equals(filter);
    }

    private static String formatSummaryFilterLabel(String filter) {
        if (filter == null) return "All";
        if (filter.startsWith("Custom: ")) {
            return filter.substring("Custom: ".length()).replace("..", " to ");
        }
        return filter;
    }
}
