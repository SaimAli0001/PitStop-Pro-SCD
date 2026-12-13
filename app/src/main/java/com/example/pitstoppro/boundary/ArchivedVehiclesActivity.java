package com.example.pitstoppro.boundary;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.adapter.ArchivedVehicleAdapter;
import com.example.pitstoppro.control.SettingsController;
import com.example.pitstoppro.control.VehicleController;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.UiInsetsHelper;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Archived Vehicles management screen: restore archived vehicles back to My Garage
 * or permanently delete them (cascading Room records + cleaning up local images).
 */
public class ArchivedVehiclesActivity extends AppCompatActivity {
    private final VehicleController controller = new VehicleController();
    private final SettingsController settingsController = new SettingsController();

    private TextView tvCountBadge;
    private View emptyContainer;
    private RecyclerView rvArchived;
    private long pendingExportVehicleId = -1L;

    private final ActivityResultLauncher<String> exportVehicleLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/zip"), uri -> {
                if (uri == null || pendingExportVehicleId <= 0) return;
                long vid = pendingExportVehicleId;
                pendingExportVehicleId = -1L;
                settingsController.exportVehicleBackupAsync(this, vid, uri, res -> {
                    if (isFinishing() || res == null) return;
                    if (res.success) {
                        Toast.makeText(this,
                                "Vehicle history exported (" + res.recordCount + " records, " + res.mediaCount + " media files)",
                                Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "Export failed: " + res.errorMessage, Toast.LENGTH_LONG).show();
                    }
                });
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_archived_vehicles);
        UiInsetsHelper.setupEdgeToEdge(this, findViewById(R.id.archivedRoot));

        tvCountBadge = findViewById(R.id.tvArchivedCountBadge);
        emptyContainer = findViewById(R.id.archivedEmptyContainer);
        rvArchived = findViewById(R.id.rvArchivedVehicles);
        rvArchived.setLayoutManager(new LinearLayoutManager(this));

        findViewById(R.id.btnBackArchived).setOnClickListener(v -> finish());
        bindData();
    }

    @Override
    protected void onResume() {
        super.onResume();
        bindData();
    }

    private void bindData() {
        controller.getArchivedSummariesAsync(list -> {
            if (isFinishing() || list == null) return;
            tvCountBadge.setText(list.size() + " Archived");
            if (list.isEmpty()) {
                emptyContainer.setVisibility(View.VISIBLE);
                rvArchived.setVisibility(View.GONE);
            } else {
                emptyContainer.setVisibility(View.GONE);
                rvArchived.setVisibility(View.VISIBLE);
                rvArchived.setAdapter(new ArchivedVehicleAdapter(list, new ArchivedVehicleAdapter.OnArchivedActionListener() {
                    @Override
                    public void onRestore(Vehicle vehicle) {
                        controller.restoreVehicleAsync(vehicle.getVehicleId(), ok -> {
                            if (Boolean.TRUE.equals(ok)) {
                                Toast.makeText(ArchivedVehiclesActivity.this,
                                        vehicle.getDisplayName() + " restored to My Garage",
                                        Toast.LENGTH_SHORT).show();
                                bindData();
                            }
                        });
                    }

                    @Override
                    public void onDeletePermanently(Vehicle vehicle) {
                        confirmPermanentDeletion(vehicle);
                    }
                }));
            }
        });
    }

    private void confirmPermanentDeletion(Vehicle vehicle) {
        new AlertDialog.Builder(this)
                .setTitle("Delete Permanently?")
                .setMessage("This will permanently delete " + vehicle.getDisplayNameWithYear()
                        + " and irreversibly erase ALL associated trips, GPS samples, fuel logs, maintenance items, service history, expenses, AI sessions, and local photos/receipts from this device.\n\nYou can export this vehicle's full history to a ZIP file before deleting.")
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Export History First", (d, w) -> {
                    pendingExportVehicleId = vehicle.getVehicleId();
                    String ts = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
                    exportVehicleLauncher.launch("pitstop-vehicle-" + vehicle.getVehicleId() + "-" + ts + ".zip");
                })
                .setPositiveButton("Delete Permanently", (d, w) ->
                        controller.permanentlyDeleteArchivedVehicleAsync(vehicle.getVehicleId(), deleted -> {
                            if (Boolean.TRUE.equals(deleted)) {
                                Toast.makeText(ArchivedVehiclesActivity.this,
                                        vehicle.getDisplayName() + " and all records permanently deleted",
                                        Toast.LENGTH_SHORT).show();
                                bindData();
                            }
                        }))
                .show();
    }
}
