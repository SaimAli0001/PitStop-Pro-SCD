package com.example.pitstoppro.control;

import android.content.Context;
import android.net.Uri;

import com.example.pitstoppro.data.repository.AppDataRepository;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.ResultCallback;

/**
 * Supporting SCD Controller mediating application preferences, local SAF backup export/import,
 * and full local data clearing strictly through {@link AppDataRepository} and SettingsRepository.
 */
public class SettingsController {

    public static final class BackupExportSummary {
        public final boolean success;
        public final int recordCount;
        public final int mediaCount;
        public final String errorMessage;

        public BackupExportSummary(boolean success, int recordCount, int mediaCount, String errorMessage) {
            this.success = success;
            this.recordCount = recordCount;
            this.mediaCount = mediaCount;
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }
    }

    public static final class StagedBackupPreview {
        private final AppDataRepository.StagedBackupHandle handle;
        public final boolean valid;
        public final String errorMessage;
        public final String exportedAtUtc;
        public final int vehicleCount;
        public final int tripCount;
        public final int fuelRecordCount;
        public final int expenseCount;
        public final int maintenanceItemCount;
        public final int mediaCount;

        private StagedBackupPreview(AppDataRepository.StagedBackupHandle handle) {
            this.handle = handle;
            if (handle == null) {
                this.valid = false;
                this.errorMessage = "Unable to read the selected backup file.";
                this.exportedAtUtc = "";
                this.vehicleCount = 0;
                this.tripCount = 0;
                this.fuelRecordCount = 0;
                this.expenseCount = 0;
                this.maintenanceItemCount = 0;
                this.mediaCount = 0;
            } else {
                this.valid = handle.valid;
                this.errorMessage = handle.errorMessage;
                this.exportedAtUtc = handle.exportedAtUtc;
                this.vehicleCount = handle.vehicleCount;
                this.tripCount = handle.tripCount;
                this.fuelRecordCount = handle.fuelRecordCount;
                this.expenseCount = handle.expenseCount;
                this.maintenanceItemCount = handle.maintenanceItemCount;
                this.mediaCount = handle.mediaCount;
            }
        }
    }

    public static final class BackupRestoreSummary {
        public final boolean success;
        public final int restoredRecordCount;
        public final int restoredMediaCount;
        public final String errorMessage;

        public BackupRestoreSummary(boolean success, int restoredRecordCount, int restoredMediaCount, String errorMessage) {
            this.success = success;
            this.restoredRecordCount = restoredRecordCount;
            this.restoredMediaCount = restoredMediaCount;
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }
    }

    public void ensureInitialized(Context context) {
        if (context != null) {
            RepositoryProvider.init(context.getApplicationContext());
        }
    }

    public boolean isAutoTripTrackingEnabled() {
        return RepositoryProvider.isInitialized()
                && RepositoryProvider.get().getSettings().isAutoTripTracking();
    }

    public void setAutoTripTrackingEnabled(boolean enabled) {
        if (RepositoryProvider.isInitialized()) {
            RepositoryProvider.get().getSettings().setAutoTripTracking(enabled);
        }
    }

    public boolean isPetrolStationPromptsEnabled() {
        return RepositoryProvider.isInitialized()
                && RepositoryProvider.get().getSettings().isPetrolStationPrompts();
    }

    public void setPetrolStationPromptsEnabled(boolean enabled) {
        if (RepositoryProvider.isInitialized()) {
            RepositoryProvider.get().getSettings().setPetrolStationPrompts(enabled);
        }
    }

    public boolean isMaintenanceAlertsEnabled() {
        return RepositoryProvider.isInitialized()
                && RepositoryProvider.get().getSettings().isMaintenanceAlerts();
    }

    public void setMaintenanceAlertsEnabled(boolean enabled) {
        if (RepositoryProvider.isInitialized()) {
            RepositoryProvider.get().getSettings().setMaintenanceAlerts(enabled);
        }
    }

    public boolean isBackupRestoreInProgress() {
        return RepositoryProvider.isInitialized()
                && RepositoryProvider.get().getAppData().isBackupRestoreInProgress();
    }

    public void exportAllDataBackupAsync(Context context, Uri destinationUri, ResultCallback<BackupExportSummary> callback) {
        ensureInitialized(context);
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(new BackupExportSummary(false, 0, 0, "Storage not initialized"));
            return;
        }
        RepositoryProvider.get().getAppData().exportAllDataBackupAsync(destinationUri, res -> {
            if (callback == null) return;
            if (res == null) {
                callback.onResult(new BackupExportSummary(false, 0, 0, "Export failed"));
                return;
            }
            callback.onResult(new BackupExportSummary(res.success, res.recordCount, res.mediaCount, res.errorMessage));
        });
    }

    public void exportVehicleBackupAsync(Context context, long vehicleId, Uri destinationUri, ResultCallback<BackupExportSummary> callback) {
        ensureInitialized(context);
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(new BackupExportSummary(false, 0, 0, "Storage not initialized"));
            return;
        }
        RepositoryProvider.get().getAppData().exportVehicleBackupAsync(vehicleId, destinationUri, res -> {
            if (callback == null) return;
            if (res == null) {
                callback.onResult(new BackupExportSummary(false, 0, 0, "Vehicle export failed"));
                return;
            }
            callback.onResult(new BackupExportSummary(res.success, res.recordCount, res.mediaCount, res.errorMessage));
        });
    }

    public void inspectAndStageBackupAsync(Context context, Uri sourceUri, ResultCallback<StagedBackupPreview> callback) {
        ensureInitialized(context);
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(new StagedBackupPreview(null));
            return;
        }
        RepositoryProvider.get().getAppData().inspectAndStageBackupAsync(sourceUri, handle -> {
            if (callback != null) {
                callback.onResult(new StagedBackupPreview(handle));
            }
        });
    }

    public void restoreStagedBackupAsync(Context context, StagedBackupPreview preview, ResultCallback<BackupRestoreSummary> callback) {
        ensureInitialized(context);
        if (!RepositoryProvider.isInitialized() || preview == null || preview.handle == null) {
            if (callback != null) {
                callback.onResult(new BackupRestoreSummary(false, 0, 0, "No staged backup available."));
            }
            return;
        }
        RepositoryProvider.get().getAppData().restoreStagedBackupAsync(preview.handle, res -> {
            if (callback == null) return;
            if (res == null) {
                callback.onResult(new BackupRestoreSummary(false, 0, 0, "Restore failed; existing data was preserved."));
                return;
            }
            callback.onResult(new BackupRestoreSummary(res.success, res.restoredRecordCount, res.restoredMediaCount, res.errorMessage));
        });
    }

    public void cancelStagedBackup(StagedBackupPreview preview) {
        if (RepositoryProvider.isInitialized() && preview != null && preview.handle != null) {
            RepositoryProvider.get().getAppData().cleanupStagedBackup(preview.handle);
        }
    }

    public static final class CsvExportSummary {
        public final boolean success;
        public final int rowCount;
        public final boolean emptyDataset;
        public final String errorMessage;

        public CsvExportSummary(boolean success, int rowCount, boolean emptyDataset, String errorMessage) {
            this.success = success;
            this.rowCount = rowCount;
            this.emptyDataset = emptyDataset;
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }
    }

    public void exportActiveVehicleFuelCsvAsync(Context context, Uri destinationUri, ResultCallback<CsvExportSummary> callback) {
        ensureInitialized(context);
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(new CsvExportSummary(false, 0, false, "Storage not initialized"));
            return;
        }
        RepositoryProvider.get().getAppData().exportActiveVehicleFuelCsvToUriAsync(destinationUri, res -> {
            if (callback == null) return;
            if (res == null) {
                callback.onResult(new CsvExportSummary(false, 0, false, "Fuel CSV export failed"));
                return;
            }
            callback.onResult(new CsvExportSummary(res.success, res.rowCount, res.emptyDataset, res.errorMessage));
        });
    }

    public void exportActiveVehicleExpensesCsvAsync(Context context, Uri destinationUri, ResultCallback<CsvExportSummary> callback) {
        ensureInitialized(context);
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(new CsvExportSummary(false, 0, false, "Storage not initialized"));
            return;
        }
        RepositoryProvider.get().getAppData().exportActiveVehicleExpensesCsvToUriAsync(destinationUri, res -> {
            if (callback == null) return;
            if (res == null) {
                callback.onResult(new CsvExportSummary(false, 0, false, "Expense CSV export failed"));
                return;
            }
            callback.onResult(new CsvExportSummary(res.success, res.rowCount, res.emptyDataset, res.errorMessage));
        });
    }

    public void exportVehicleFuelCsvAsync(Context context, long vehicleId, ResultCallback<String> callback) {
        ensureInitialized(context);
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult("");
            return;
        }
        RepositoryProvider.get().getAppData().exportVehicleFuelCsvAsync(vehicleId, callback);
    }

    public void exportVehicleExpensesCsvAsync(Context context, long vehicleId, ResultCallback<String> callback) {
        ensureInitialized(context);
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult("");
            return;
        }
        RepositoryProvider.get().getAppData().exportVehicleExpensesCsvAsync(vehicleId, callback);
    }

    public void clearAllLocalDataAsync(Context context, Runnable onDone) {
        ensureInitialized(context);
        if (!RepositoryProvider.isInitialized()) {
            if (onDone != null) onDone.run();
            return;
        }
        RepositoryProvider.get().getAppData().clearAllLocalDataAsync(onDone);
    }
}
