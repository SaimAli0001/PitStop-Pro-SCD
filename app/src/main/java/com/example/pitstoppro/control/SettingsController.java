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

    /** Outcome summary for a local SAF backup archive export. */
    public static final class BackupExportSummary {
        public final boolean success;
        public final int recordCount;
        public final int mediaCount;
        public final String errorMessage;

        /**
         * Creates a backup export summary.
         *
         * @param success      whether the export succeeded
         * @param recordCount  number of data records exported
         * @param mediaCount   number of attached media files exported
         * @param errorMessage error detail when failed, or empty string
         */
        public BackupExportSummary(boolean success, int recordCount, int mediaCount, String errorMessage) {
            this.success = success;
            this.recordCount = recordCount;
            this.mediaCount = mediaCount;
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }
    }

    /** Preview metadata for a validated, staged backup archive awaiting restore confirmation. */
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

    /** Outcome summary for restoring a staged backup archive into local storage. */
    public static final class BackupRestoreSummary {
        public final boolean success;
        public final int restoredRecordCount;
        public final int restoredMediaCount;
        public final String errorMessage;

        /**
         * Creates a backup restore summary.
         *
         * @param success              whether the restore succeeded
         * @param restoredRecordCount  number of records restored
         * @param restoredMediaCount   number of media files restored
         * @param errorMessage         error detail when failed, or empty string
         */
        public BackupRestoreSummary(boolean success, int restoredRecordCount, int restoredMediaCount, String errorMessage) {
            this.success = success;
            this.restoredRecordCount = restoredRecordCount;
            this.restoredMediaCount = restoredMediaCount;
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }
    }

    /**
     * Ensures {@link RepositoryProvider} is initialized using the application context.
     *
     * @param context Android context, ignored if {@code null}
     */
    public void ensureInitialized(Context context) {
        if (context != null) {
            RepositoryProvider.init(context.getApplicationContext());
        }
    }

    /** @return {@code true} if repositories are initialized and automatic trip tracking is enabled */
    public boolean isAutoTripTrackingEnabled() {
        return RepositoryProvider.isInitialized()
                && RepositoryProvider.get().getSettings().isAutoTripTracking();
    }

    /**
     * Updates the persisted automatic trip tracking preference.
     *
     * @param enabled {@code true} to enable automatic trip tracking
     */
    public void setAutoTripTrackingEnabled(boolean enabled) {
        if (RepositoryProvider.isInitialized()) {
            RepositoryProvider.get().getSettings().setAutoTripTracking(enabled);
        }
    }

    /** @return {@code true} if repositories are initialized and petrol station prompts are enabled */
    public boolean isPetrolStationPromptsEnabled() {
        return RepositoryProvider.isInitialized()
                && RepositoryProvider.get().getSettings().isPetrolStationPrompts();
    }

    /**
     * Updates the persisted petrol station prompt preference.
     *
     * @param enabled {@code true} to enable petrol station dwell prompts
     */
    public void setPetrolStationPromptsEnabled(boolean enabled) {
        if (RepositoryProvider.isInitialized()) {
            RepositoryProvider.get().getSettings().setPetrolStationPrompts(enabled);
        }
    }

    /** @return {@code true} if repositories are initialized and maintenance alerts are enabled */
    public boolean isMaintenanceAlertsEnabled() {
        return RepositoryProvider.isInitialized()
                && RepositoryProvider.get().getSettings().isMaintenanceAlerts();
    }

    /**
     * Updates the persisted maintenance alerts preference.
     *
     * @param enabled {@code true} to enable maintenance due alerts
     */
    public void setMaintenanceAlertsEnabled(boolean enabled) {
        if (RepositoryProvider.isInitialized()) {
            RepositoryProvider.get().getSettings().setMaintenanceAlerts(enabled);
        }
    }

    /** @return {@code true} if a backup restore operation is currently executing */
    public boolean isBackupRestoreInProgress() {
        return RepositoryProvider.isInitialized()
                && RepositoryProvider.get().getAppData().isBackupRestoreInProgress();
    }

    /**
     * Exports all local application data and media to a SAF destination URI asynchronously.
     *
     * @param context        Android context used to initialize repositories
     * @param destinationUri SAF destination document URI
     * @param callback       receives the {@link BackupExportSummary}, or may be {@code null}
     */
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

    /**
     * Exports a single vehicle's data and media to a SAF destination URI asynchronously.
     *
     * @param context        Android context used to initialize repositories
     * @param vehicleId      identifier of the vehicle to export
     * @param destinationUri SAF destination document URI
     * @param callback       receives the {@link BackupExportSummary}, or may be {@code null}
     */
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

    /**
     * Reads, validates, and stages a backup archive from a SAF URI asynchronously for preview before restore.
     *
     * @param context   Android context used to initialize repositories
     * @param sourceUri SAF source document URI
     * @param callback  receives the {@link StagedBackupPreview}, or may be {@code null}
     */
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

    /**
     * Restores a previously staged backup preview into local storage asynchronously.
     *
     * @param context  Android context used to initialize repositories
     * @param preview  staged backup preview returned by {@link #inspectAndStageBackupAsync}
     * @param callback receives the {@link BackupRestoreSummary}, or may be {@code null}
     */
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

    /**
     * Deletes temporary files associated with a staged backup preview if present.
     *
     * @param preview staged backup preview to clean up
     */
    public void cancelStagedBackup(StagedBackupPreview preview) {
        if (RepositoryProvider.isInitialized() && preview != null && preview.handle != null) {
            RepositoryProvider.get().getAppData().cleanupStagedBackup(preview.handle);
        }
    }

    /** Outcome summary for exporting fuel or expense records to CSV via SAF. */
    public static final class CsvExportSummary {
        public final boolean success;
        public final int rowCount;
        public final boolean emptyDataset;
        public final String errorMessage;

        /**
         * Creates a CSV export summary.
         *
         * @param success      whether the export succeeded
         * @param rowCount     number of data rows written
         * @param emptyDataset {@code true} if the source dataset had no rows
         * @param errorMessage error detail when failed, or empty string
         */
        public CsvExportSummary(boolean success, int rowCount, boolean emptyDataset, String errorMessage) {
            this.success = success;
            this.rowCount = rowCount;
            this.emptyDataset = emptyDataset;
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }
    }

    /**
     * Exports the active vehicle's fuel history as CSV to a SAF URI asynchronously.
     *
     * @param context        Android context used to initialize repositories
     * @param destinationUri SAF destination document URI
     * @param callback       receives the {@link CsvExportSummary}, or may be {@code null}
     */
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

    /**
     * Exports the active vehicle's expenses as CSV to a SAF URI asynchronously.
     *
     * @param context        Android context used to initialize repositories
     * @param destinationUri SAF destination document URI
     * @param callback       receives the {@link CsvExportSummary}, or may be {@code null}
     */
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

    /**
     * Generates a CSV string of fuel records for the given vehicle asynchronously.
     *
     * @param context   Android context used to initialize repositories
     * @param vehicleId identifier of the vehicle
     * @param callback  receives the CSV text, or an empty string if uninitialized
     */
    public void exportVehicleFuelCsvAsync(Context context, long vehicleId, ResultCallback<String> callback) {
        ensureInitialized(context);
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult("");
            return;
        }
        RepositoryProvider.get().getAppData().exportVehicleFuelCsvAsync(vehicleId, callback);
    }

    /**
     * Generates a CSV string of expenses for the given vehicle asynchronously.
     *
     * @param context   Android context used to initialize repositories
     * @param vehicleId identifier of the vehicle
     * @param callback  receives the CSV text, or an empty string if uninitialized
     */
    public void exportVehicleExpensesCsvAsync(Context context, long vehicleId, ResultCallback<String> callback) {
        ensureInitialized(context);
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult("");
            return;
        }
        RepositoryProvider.get().getAppData().exportVehicleExpensesCsvAsync(vehicleId, callback);
    }

    /**
     * Clears all locally persisted application data asynchronously.
     *
     * @param context Android context used to initialize repositories
     * @param onDone  optional completion callback
     */
    public void clearAllLocalDataAsync(Context context, Runnable onDone) {
        ensureInitialized(context);
        if (!RepositoryProvider.isInitialized()) {
            if (onDone != null) onDone.run();
            return;
        }
        RepositoryProvider.get().getAppData().clearAllLocalDataAsync(onDone);
    }
}
