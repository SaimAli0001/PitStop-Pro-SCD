package com.example.pitstoppro.boundary;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.MainActivity;
import com.example.pitstoppro.R;
import com.example.pitstoppro.adapter.RecentActivityAdapter;
import com.example.pitstoppro.control.VehicleController;
import com.example.pitstoppro.entity.ActivityFeedItem;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.FormatUtils;
import com.example.pitstoppro.utils.ImageLoadUtils;
import com.example.pitstoppro.utils.UiInsetsHelper;

import java.util.List;

/** Screen 04 - Vehicle Profile boundary activity. */
public class VehicleProfileActivity extends AppCompatActivity {
    private final VehicleController controller = new VehicleController();

    private long vehicleId;
    private View emptyStateContainer;
    private View contentScroll;
    private View btnEditVehicle;
    private ImageView ivCarPhoto;
    private View layoutPlaceholder;
    private TextView tvTitle;
    private TextView tvSelectedBadge;
    private TextView tvSpecs;
    private TextView tvOdometer;
    private TextView tvTotalTracked;
    private TextView tvFuelEconomy;
    private TextView tvNextMaint;
    private TextView tvTotalFuel;
    private TextView tvEmptyLogs;
    private RecyclerView rvLogs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_vehicle_profile);
        View root = findViewById(R.id.profileRoot);
        UiInsetsHelper.setupEdgeToEdge(this, root);
        BottomNavHelper.setupForDetailActivity(this, root, Constants.TAB_GARAGE);

        vehicleId = getIntent().getLongExtra(Constants.EXTRA_VEHICLE_ID, -1L);

        emptyStateContainer = findViewById(R.id.profileEmptyStateContainer);
        contentScroll = findViewById(R.id.profileContentScroll);
        btnEditVehicle = findViewById(R.id.btnEditVehicle);
        ivCarPhoto = findViewById(R.id.ivProfileCarPhoto);
        layoutPlaceholder = findViewById(R.id.layoutProfileCarPlaceholder);
        tvTitle = findViewById(R.id.tvProfileVehicleTitle);
        tvSelectedBadge = findViewById(R.id.tvProfileSelectedBadge);
        tvSpecs = findViewById(R.id.tvProfileSpecs);
        tvOdometer = findViewById(R.id.tvProfileOdometer);
        tvTotalTracked = findViewById(R.id.tvProfileTotalTracked);
        tvFuelEconomy = findViewById(R.id.tvProfileFuelEconomy);
        tvNextMaint = findViewById(R.id.tvProfileNextMaint);
        tvTotalFuel = findViewById(R.id.tvProfileTotalFuel);
        tvEmptyLogs = findViewById(R.id.tvProfileEmptyLogs);
        rvLogs = findViewById(R.id.rvProfileLogs);
        rvLogs.setLayoutManager(new LinearLayoutManager(this));

        findViewById(R.id.btnBackProfile).setOnClickListener(v -> finish());
        findViewById(R.id.btnProfileBackToGarage).setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            intent.putExtra(Constants.EXTRA_TARGET_TAB, Constants.TAB_GARAGE);
            startActivity(intent);
            finish();
        });
        btnEditVehicle.setOnClickListener(v -> {
            Intent i = new Intent(this, VehicleActivity.class);
            i.putExtra(Constants.EXTRA_EDIT_VEHICLE_ID, vehicleId);
            startActivity(i);
        });
        findViewById(R.id.btnCorrectOdometer).setOnClickListener(v -> showCorrectOdometerDialog());
        findViewById(R.id.btnProfileViewMaint).setOnClickListener(v -> openRecordsTab(Constants.RECORDS_SUBTAB_MAINTENANCE));
        findViewById(R.id.btnProfileViewFuel).setOnClickListener(v -> openRecordsTab(Constants.RECORDS_SUBTAB_FUEL));

        bindData();
    }

    @Override
    protected void onResume() {
        super.onResume();
        bindData();
    }

    private Vehicle loadedVehicle;

    private void bindData() {
        controller.getProfileBundleAsync(vehicleId, bundle -> {
            if (isFinishing() || bundle == null) return;
            Vehicle v = bundle.vehicle;
            loadedVehicle = v;
            if (v == null) {
                emptyStateContainer.setVisibility(View.VISIBLE);
                contentScroll.setVisibility(View.GONE);
                btnEditVehicle.setVisibility(View.GONE);
                return;
            }
            vehicleId = v.getVehicleId();

            emptyStateContainer.setVisibility(View.GONE);
            contentScroll.setVisibility(View.VISIBLE);
            btnEditVehicle.setVisibility(View.VISIBLE);

            boolean loaded = ImageLoadUtils.loadPhotoIntoImageView(ivCarPhoto, v.getPhotoPath());
            ivCarPhoto.setVisibility(loaded ? View.VISIBLE : View.GONE);
            layoutPlaceholder.setVisibility(loaded ? View.GONE : View.VISIBLE);

            tvTitle.setText(v.getDisplayName());
            tvSelectedBadge.setText(v.isActive() ? R.string.badge_selected : R.string.action_select);
            tvSelectedBadge.setOnClickListener(view ->
                    controller.selectActiveVehicleAsync(v.getVehicleId(), this::bindData));

            StringBuilder specs = new StringBuilder();
            specs.append(v.getModelYear()).append(" • ").append(v.getBodyStyle());
            if (!v.getEngineCapacity().isEmpty()) {
                specs.append(" • ").append(v.getEngineCapacity());
            }
            specs.append(" • ").append(v.getFuelType());
            if (!v.getRegistrationNo().isEmpty()) {
                specs.append(" • ").append(v.getRegistrationNo());
            }
            tvSpecs.setText(specs.toString());

            tvOdometer.setText(FormatUtils.formatKmInt(v.getCurrentOdometerKm()));
            tvTotalTracked.setText(FormatUtils.formatKmInt(v.getTrackedDistanceKm()));
            tvFuelEconomy.setText(v.getFuelCyclesCount() > 0 && v.getFuelEconomyKmL() > 0
                    ? FormatUtils.formatDecimal2(v.getFuelEconomyKmL()) + " km/L"
                    : "Pending");

            if (v.getGarageStatusType() == MaintenanceStatus.NOT_CONFIGURED) {
                tvNextMaint.setText("Not set");
                tvNextMaint.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            } else {
                tvNextMaint.setText(v.getGarageStatusSummary());
                tvNextMaint.setTextColor(ContextCompat.getColor(this,
                        v.getGarageStatusType() == MaintenanceStatus.OVERDUE
                                ? R.color.accent_red : R.color.accent_orange));
            }
            tvTotalFuel.setText(FormatUtils.formatDecimal1(v.getTotalFuelLitres()) + " L");

            List<ActivityFeedItem> logs = bundle.logs;
            if (logs.isEmpty()) {
                tvEmptyLogs.setVisibility(View.VISIBLE);
                rvLogs.setVisibility(View.GONE);
            } else {
                tvEmptyLogs.setVisibility(View.GONE);
                rvLogs.setVisibility(View.VISIBLE);
                rvLogs.setAdapter(new RecentActivityAdapter(logs, true, item -> {
                    if (item.getType() == ActivityFeedItem.Type.TRIP) {
                        Intent i = new Intent(this, TripActivity.class);
                        i.putExtra(Constants.EXTRA_TRIP_ID, item.getTargetId());
                        startActivity(i);
                    } else if (item.getType() == ActivityFeedItem.Type.FUEL) {
                        openRecordsTab(Constants.RECORDS_SUBTAB_FUEL);
                    } else {
                        Intent i = new Intent(this, MaintenanceActivity.class);
                        i.putExtra(Constants.EXTRA_MAINTENANCE_ITEM_ID, item.getTargetId());
                        startActivity(i);
                    }
                }));
            }
        });
    }

    private void showCorrectOdometerDialog() {
        Vehicle v = loadedVehicle;
        if (v == null) return;
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(Math.round(v.getCurrentOdometerKm())));
        input.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        int pad = Math.round(18 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(this)
                .setTitle("Correct Odometer Reading")
                .setMessage("Enter the reading shown on your vehicle's instrument cluster (km):")
                .setView(input)
                .setPositiveButton("Update Baseline", (d, w) -> {
                    try {
                        double newOdo = Double.parseDouble(input.getText().toString().trim());
                        if (newOdo < 0) {
                            Toast.makeText(this, "Enter a non-negative reading", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        controller.correctOdometerAsync(v.getVehicleId(), newOdo, ok -> {
                            if (Boolean.TRUE.equals(ok)) {
                                Toast.makeText(this, "Odometer baseline updated", Toast.LENGTH_SHORT).show();
                                bindData();
                            } else {
                                Toast.makeText(this, "Enter a non-negative reading", Toast.LENGTH_SHORT).show();
                            }
                        });
                    } catch (NumberFormatException ex) {
                        Toast.makeText(this, "Invalid odometer reading", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openRecordsTab(int subTab) {
        controller.selectActiveVehicleAsync(vehicleId, () -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            intent.putExtra(Constants.EXTRA_TARGET_TAB, Constants.TAB_RECORDS);
            intent.putExtra(Constants.EXTRA_RECORDS_SUBTAB, subTab);
            startActivity(intent);
            finish();
        });
    }
}
