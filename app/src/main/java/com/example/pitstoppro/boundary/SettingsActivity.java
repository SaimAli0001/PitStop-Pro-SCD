package com.example.pitstoppro.boundary;

import android.Manifest;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.CheckBox;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.pitstoppro.BuildConfig;
import com.example.pitstoppro.MainActivity;
import com.example.pitstoppro.R;
import com.example.pitstoppro.control.AutoDriveDiagnostics;
import com.example.pitstoppro.control.SettingsController;
import com.example.pitstoppro.control.VehicleController;
import com.example.pitstoppro.service.ActivityTransitionManager;
import com.example.pitstoppro.service.NotificationHelper;
import com.example.pitstoppro.service.TripTrackingService;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.PitStopLogger;
import com.example.pitstoppro.utils.UiInsetsHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Screen 15 - Settings &amp; Permissions boundary activity managing Room prefs, runtime permissions &amp; ZIP export. */
public class SettingsActivity extends AppCompatActivity {
    private CheckBox cbAutoTracking;
    private TextView pillLocationPerm;
    private TextView pillActivityPerm;
    private TextView pillNotificationPerm;
    private CheckBox cbStationPrompts;
    private CheckBox cbMaintenanceAlerts;
    private TextView tvSettingsArchivedCount;
    private final SettingsController settingsController = new SettingsController();
    private boolean bindingSwitches = false;
    private boolean importInProgress = false;

    private final ActivityResultLauncher<String> exportBackupLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/zip"), uri -> {
                if (uri == null) return;
                settingsController.exportAllDataBackupAsync(this, uri, res -> {
                    if (isFinishing() || res == null) return;
                    if (res.success) {
                        Toast.makeText(this,
                                "Backup exported (" + res.recordCount + " records, " + res.mediaCount + " media files)",
                                Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "Export failed: " + res.errorMessage, Toast.LENGTH_LONG).show();
                    }
                });
            });

    private final ActivityResultLauncher<String> exportFuelCsvLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("text/csv"), uri -> {
                if (uri == null) return;
                settingsController.exportActiveVehicleFuelCsvAsync(this, uri, res -> {
                    if (isFinishing() || isDestroyed() || res == null) return;
                    if (res.success) {
                        String msg = res.emptyDataset
                                ? "Fuel CSV exported (0 records; header written)"
                                : "Fuel CSV exported (" + res.rowCount + " records)";
                        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "CSV export failed: " + res.errorMessage, Toast.LENGTH_LONG).show();
                    }
                });
            });

    private final ActivityResultLauncher<String> exportExpensesCsvLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("text/csv"), uri -> {
                if (uri == null) return;
                settingsController.exportActiveVehicleExpensesCsvAsync(this, uri, res -> {
                    if (isFinishing() || isDestroyed() || res == null) return;
                    if (res.success) {
                        String msg = res.emptyDataset
                                ? "Expenses CSV exported (0 records; header written)"
                                : "Expenses CSV exported (" + res.rowCount + " records)";
                        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "CSV export failed: " + res.errorMessage, Toast.LENGTH_LONG).show();
                    }
                });
            });

    private final ActivityResultLauncher<String[]> importBackupLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null) {
                    importInProgress = false;
                    return;
                }
                startBackupValidationAndPrompt(uri);
            });

    private final ActivityResultLauncher<String[]> runtimePermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), grants -> {
                    if (!isFinishing()) {
                        if (settingsController.isAutoTripTrackingEnabled()) {
                            ActivityTransitionManager.registerIfPermitted(this, (ok, detail) ->
                                    runOnUiThread(() -> {
                                        if (!isFinishing()) {
                                            bindState();
                                            if (ok) {
                                                TripTrackingService.startAutoMonitorIfEligible(this);
                                            }
                                        }
                                    }));
                        }
                        bindState();
                    }
                });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        UiInsetsHelper.setupEdgeToEdge(this, findViewById(R.id.settingsRoot));

        settingsController.ensureInitialized(this);

        cbAutoTracking = findViewById(R.id.cbAutoTracking);
        pillLocationPerm = findViewById(R.id.pillLocationPerm);
        pillActivityPerm = findViewById(R.id.pillActivityPerm);
        pillNotificationPerm = findViewById(R.id.pillNotificationPerm);
        cbStationPrompts = findViewById(R.id.cbStationPrompts);
        cbMaintenanceAlerts = findViewById(R.id.cbMaintenanceAlerts);
        tvSettingsArchivedCount = findViewById(R.id.tvSettingsArchivedCount);
        TextView tvSettingsAboutSub = findViewById(R.id.tvSettingsAboutSub);
        tvSettingsAboutSub.setText(formatVersionedLabel(
                getString(R.string.value_about_sub_format),
                getString(R.string.value_about_sub_fallback),
                BuildConfig.VERSION_NAME));

        findViewById(R.id.btnBackSettings).setOnClickListener(v -> finish());

        findViewById(R.id.rowAutoTracking).setOnClickListener(v -> cbAutoTracking.toggle());
        cbAutoTracking.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (bindingSwitches) return;
            settingsController.setAutoTripTrackingEnabled(isChecked);
            if (isChecked) {
                if (hasForegroundLocation()
                        && ActivityTransitionManager.hasActivityRecognitionPermission(this)
                        && NotificationHelper.hasNotificationPermission(this)) {
                    ActivityTransitionManager.registerIfPermitted(this, (ok, detail) ->
                            runOnUiThread(() -> {
                                if (!isFinishing()) {
                                    bindState();
                                    if (!ok) {
                                        Toast.makeText(this,
                                                "Activity transition setup failed: " + detail,
                                                Toast.LENGTH_LONG).show();
                                    }
                                }
                            }));
                    TripTrackingService.startPersistentMonitoring(this);
                } else {
                    promptAutoTrackingPermissions();
                }
            } else {
                ActivityTransitionManager.unregister(this);
                TripTrackingService.stopPersistentMonitoring(this);
            }
            bindState();
        });

        findViewById(R.id.rowLocationPerm).setOnClickListener(v -> handleLocationPermissionClick());
        findViewById(R.id.rowActivityPerm).setOnClickListener(v -> handleActivityPermissionClick());
        findViewById(R.id.rowNotificationPerm).setOnClickListener(v -> handleNotificationPermissionClick());

        findViewById(R.id.rowStationPrompts).setOnClickListener(v -> cbStationPrompts.toggle());
        cbStationPrompts.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!bindingSwitches) settingsController.setPetrolStationPromptsEnabled(isChecked);
        });

        findViewById(R.id.rowMaintenanceAlerts).setOnClickListener(v -> cbMaintenanceAlerts.toggle());
        cbMaintenanceAlerts.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!bindingSwitches) settingsController.setMaintenanceAlertsEnabled(isChecked);
        });

        findViewById(R.id.rowArchivedVehicles).setOnClickListener(v ->
                startActivity(new Intent(this, ArchivedVehiclesActivity.class)));
        findViewById(R.id.rowExportBackup).setOnClickListener(v -> {
            String ts = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
            exportBackupLauncher.launch("pitstop-pro-backup-" + ts + ".zip");
        });
        findViewById(R.id.rowImportBackup).setOnClickListener(v -> {
            if (importInProgress || settingsController.isBackupRestoreInProgress()) {
                Toast.makeText(this, "Backup restore already in progress", Toast.LENGTH_SHORT).show();
                return;
            }
            importInProgress = true;
            importBackupLauncher.launch(new String[]{
                    "application/zip",
                    "application/x-zip-compressed",
                    "application/octet-stream"
            });
        });
        findViewById(R.id.rowExportFuelCsv).setOnClickListener(v -> {
            String ts = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
            exportFuelCsvLauncher.launch("pitstop-pro-fuel-" + ts + ".csv");
        });
        findViewById(R.id.rowExportExpensesCsv).setOnClickListener(v -> {
            String ts = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
            exportExpensesCsvLauncher.launch("pitstop-pro-expenses-" + ts + ".csv");
        });
        findViewById(R.id.cardAboutPitStop).setOnClickListener(v -> showAboutDialog());
        findViewById(R.id.btnClearAppData).setOnClickListener(v -> showClearDataConfirmation());

        bindState();
    }

    private void bindState() {
        bindingSwitches = true;
        cbAutoTracking.setChecked(settingsController.isAutoTripTrackingEnabled());
        cbStationPrompts.setChecked(settingsController.isPetrolStationPromptsEnabled());
        cbMaintenanceAlerts.setChecked(settingsController.isMaintenanceAlertsEnabled());
        bindingSwitches = false;

        boolean hasFgLoc = hasForegroundLocation();
        boolean hasBgLoc = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                == PackageManager.PERMISSION_GRANTED;

        if (hasFgLoc && hasBgLoc) {
            stylePill(pillLocationPerm, "All the Time", R.drawable.bg_pill_green, R.color.accent_green);
        } else if (hasFgLoc) {
            stylePill(pillLocationPerm, "While Using", R.drawable.bg_pill_blue, R.color.accent_blue);
        } else {
            stylePill(pillLocationPerm, "Not Granted", R.drawable.bg_pill_dark, R.color.text_secondary);
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            stylePill(pillActivityPerm, "Granted", R.drawable.bg_pill_green, R.color.accent_green);
        } else if (ActivityTransitionManager.hasActivityRecognitionPermission(this)) {
            stylePill(pillActivityPerm, "Granted", R.drawable.bg_pill_green, R.color.accent_green);
        } else {
            stylePill(pillActivityPerm, "Not Granted", R.drawable.bg_pill_dark, R.color.text_secondary);
        }

        NotificationHelper.ChannelHealth health = NotificationHelper.inspectAutoDriveChannel(this);
        if (health.permissionGranted && health.appNotificationsEnabled
                && health.channelEnabled && health.channelImportance >= NotificationManager.IMPORTANCE_DEFAULT) {
            stylePill(pillNotificationPerm, "Enabled", R.drawable.bg_pill_green, R.color.accent_green);
        } else if (health.permissionGranted && health.appNotificationsEnabled && health.channelEnabled) {
            stylePill(pillNotificationPerm, "Low Priority", R.drawable.bg_pill_dark, R.color.accent_orange);
        } else {
            stylePill(pillNotificationPerm, health.permissionGranted ? "Disabled" : "Not Granted",
                    R.drawable.bg_pill_dark, R.color.accent_red);
        }

        new VehicleController().getGarageVehiclesAsync(bundle -> {
            if (!isFinishing() && bundle != null && tvSettingsArchivedCount != null) {
                tvSettingsArchivedCount.setText(String.valueOf(bundle.archivedCount));
            }
        });
    }

    @SuppressWarnings("deprecation")
    private void startBackupValidationAndPrompt(Uri uri) {
        final ProgressDialog progress = new ProgressDialog(this);
        progress.setMessage("Validating backup archive...");
        progress.setCancelable(false);
        progress.show();

        settingsController.inspectAndStageBackupAsync(this, uri, staged -> {
            if (progress.isShowing()) progress.dismiss();
            if (isFinishing() || isDestroyed()) {
                settingsController.cancelStagedBackup(staged);
                importInProgress = false;
                return;
            }
            if (staged == null || !staged.valid) {
                importInProgress = false;
                String err = staged != null && !staged.errorMessage.isEmpty()
                        ? staged.errorMessage : "Unable to read the selected backup file.";
                new AlertDialog.Builder(this)
                        .setTitle("Cannot Restore Backup")
                        .setMessage(err)
                        .setPositiveButton("OK", null)
                        .show();
                return;
            }
            showRestoreConfirmationDialog(staged);
        });
    }

    @SuppressWarnings("deprecation")
    private void showRestoreConfirmationDialog(SettingsController.StagedBackupPreview staged) {
        String msg = "Restoring this backup will replace all current local application data on this device.\n\n"
                + "Exported: " + staged.exportedAtUtc + "\n"
                + "Vehicles: " + staged.vehicleCount + "\n"
                + "Trips: " + staged.tripCount + "\n"
                + "Fuel records: " + staged.fuelRecordCount + "\n"
                + "Expenses: " + staged.expenseCount + "\n"
                + "Maintenance items: " + staged.maintenanceItemCount + "\n"
                + "Media files: " + staged.mediaCount;

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Restore Local Backup?")
                .setMessage(msg)
                .setNegativeButton("Cancel", (d, w) -> {
                    settingsController.cancelStagedBackup(staged);
                    importInProgress = false;
                })
                .setPositiveButton("Restore & Replace", (d, w) -> {
                    final ProgressDialog restoring = new ProgressDialog(this);
                    restoring.setMessage("Restoring backup data...");
                    restoring.setCancelable(false);
                    restoring.show();

                    settingsController.restoreStagedBackupAsync(this, staged, res -> {
                        if (restoring.isShowing()) restoring.dismiss();
                        importInProgress = false;
                        if (isFinishing() || isDestroyed()) return;
                        if (res != null && res.success) {
                            Toast.makeText(this,
                                    "Backup restored (" + res.restoredRecordCount + " records, "
                                            + res.restoredMediaCount + " media files)",
                                    Toast.LENGTH_LONG).show();
                            Intent intent = new Intent(this, MainActivity.class);
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            intent.putExtra(Constants.EXTRA_TARGET_TAB, Constants.TAB_HOME);
                            startActivity(intent);
                            finish();
                        } else {
                            String err = res != null && !res.errorMessage.isEmpty()
                                    ? res.errorMessage : "Restore failed; existing data was preserved.";
                            new AlertDialog.Builder(this)
                                    .setTitle("Restore Failed")
                                    .setMessage(err)
                                    .setPositiveButton("OK", null)
                                    .show();
                        }
                    });
                })
                .create();
        dialog.setOnCancelListener(d -> {
            settingsController.cancelStagedBackup(staged);
            importInProgress = false;
        });
        dialog.show();
    }

    private void stylePill(TextView tv, String text, int bgRes, int colorRes) {
        tv.setText(text);
        tv.setBackgroundResource(bgRes);
        tv.setTextColor(ContextCompat.getColor(this, colorRes));
    }

    private boolean hasForegroundLocation() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void handleLocationPermissionClick() {
        if (!hasForegroundLocation()) {
            new AlertDialog.Builder(this)
                    .setTitle("Foreground Location Permission")
                    .setMessage("PitStop Pro uses GPS location to measure trip distance and detect nearby petrol station stops locally on your device.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Grant Permission", (d, w) -> runtimePermLauncher.launch(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    }))
                    .show();
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            new AlertDialog.Builder(this)
                    .setTitle("Background Location (Optional)")
                    .setMessage("Android requires choosing 'Allow all the time' in App Settings if you want automatic trip detection while the screen is off.")
                    .setNegativeButton("Keep While Using", null)
                    .setPositiveButton("Open App Settings", (d, w) -> openAppSettings())
                    .show();
            return;
        }
        Toast.makeText(this, "Location permissions are granted", Toast.LENGTH_SHORT).show();
    }

    private void handleActivityPermissionClick() {
        List<String> needed = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && !ActivityTransitionManager.hasActivityRecognitionPermission(this)) {
            needed.add(Manifest.permission.ACTIVITY_RECOGNITION);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (needed.isEmpty()) {
            Toast.makeText(this, "Activity Recognition & Notifications granted", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Activity & Notification Permissions")
                .setMessage("Activity Recognition helps detect when driving starts/ends, and Notifications alert you for due maintenance or station prompts.")
                .setNegativeButton("Cancel", null)
                .setNeutralButton("App Settings", (d, w) -> openAppSettings())
                .setPositiveButton("Grant", (d, w) -> runtimePermLauncher.launch(needed.toArray(new String[0])))
                .show();
    }

    private void promptAutoTrackingPermissions() {
        List<String> perms = new ArrayList<>();
        if (!hasForegroundLocation()) {
            perms.add(Manifest.permission.ACCESS_FINE_LOCATION);
            perms.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && !ActivityTransitionManager.hasActivityRecognitionPermission(this)) {
            perms.add(Manifest.permission.ACTIVITY_RECOGNITION);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!perms.isEmpty()) {
            runtimePermLauncher.launch(perms.toArray(new String[0]));
        }
    }

    private void handleNotificationPermissionClick() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !NotificationHelper.hasNotificationPermission(this)) {
            runtimePermLauncher.launch(new String[]{Manifest.permission.POST_NOTIFICATIONS});
            return;
        }
        NotificationHelper.ChannelHealth health = NotificationHelper.inspectAutoDriveChannel(this);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && (!health.channelEnabled || health.channelImportance < NotificationManager.IMPORTANCE_HIGH)) {
            openNotificationChannelSettings();
            return;
        }
        Toast.makeText(this, "Driving prompt notifications: " + health.statusSummary, Toast.LENGTH_SHORT).show();
    }

    private void openNotificationChannelSettings() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent intent = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
                intent.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                intent.putExtra(Settings.EXTRA_CHANNEL_ID, NotificationHelper.CHANNEL_AUTO_DRIVE_PROMPT);
                startActivity(intent);
                return;
            }
        } catch (Exception ex) {
            PitStopLogger.warn("PitStopSettings", "Channel notification settings unavailable; opening app settings", ex);
        }
        openAppSettings();
    }

    private void openAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.fromParts("package", getPackageName(), null));
        startActivity(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        bindState();
    }

    /**
     * Formats a versioned UI label from the supplied version name and format pattern.
     *
     * @param formatPattern format pattern containing one string placeholder (e.g. {@code "PitStop Pro v%1$s"})
     * @param fallback      label returned when {@code versionName} is null or blank
     * @param versionName   build version name (typically {@link BuildConfig#VERSION_NAME})
     * @return formatted label string containing the trimmed version name, or {@code fallback} when unavailable
     */
    public static String formatVersionedLabel(String formatPattern, String fallback, String versionName) {
        if (versionName == null || versionName.trim().isEmpty()) {
            return fallback;
        }
        return String.format(Locale.US, formatPattern, versionName.trim());
    }

    private void showAboutDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(formatVersionedLabel(
                        getString(R.string.title_about_app_format),
                        getString(R.string.app_name),
                        BuildConfig.VERSION_NAME))
                .setMessage("Your car. Your care. Your control.\n\nLocal-first Room persistence, GPS foreground trip tracking, ML Kit receipt OCR, SAF backup export, and AI Care Assistant.")
                .setPositiveButton("Close", null);
        if (BuildConfig.DEBUG) {
            builder.setNeutralButton("Diagnostics", (d, w) -> new AlertDialog.Builder(this)
                    .setTitle("Auto-Drive Pipeline Diagnostics")
                    .setMessage(AutoDriveDiagnostics.buildDiagnosticSummary())
                    .setPositiveButton("Close", null)
                    .show());
        }
        builder.show();
    }

    private void showClearDataConfirmation() {
        new AlertDialog.Builder(this)
                .setTitle("Clear Application Data?")
                .setMessage("This will permanently delete all local vehicles, trips, fuel logs, maintenance items, expenses, photos, and settings on this device.")
                .setPositiveButton("Clear Data", (d, w) -> settingsController.clearAllLocalDataAsync(this, () -> {
                    Toast.makeText(this, "All local data cleared", Toast.LENGTH_SHORT).show();
                    Intent intent = new Intent(this, MainActivity.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    intent.putExtra(Constants.EXTRA_TARGET_TAB, Constants.TAB_HOME);
                    startActivity(intent);
                    finish();
                }))
                .setNegativeButton("Cancel", null)
                .show();
    }
}
