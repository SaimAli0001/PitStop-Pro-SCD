package com.example.pitstoppro.data.repository;

import android.content.Context;
import android.net.Uri;

import com.example.pitstoppro.data.backup.BackupExportManager;
import com.example.pitstoppro.data.backup.BackupImportManager;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.service.AppLifecycleQuiesceCoordinator;
import com.example.pitstoppro.utils.ImageLoadUtils;
import com.example.pitstoppro.utils.MainThreadHelper;

/**
 * Repository encapsulating full local data clearing and local ZIP backup export/import
 * over Room, SettingsRepository, and permanent media storage so Control classes never depend
 * on PitStopDatabase or backup manager implementations directly.
 */
public class AppDataRepository {
    private final Context appContext;
    private final PitStopDatabase database;
    private final SettingsRepository settingsRepository;

    public AppDataRepository(Context context,
                             PitStopDatabase database,
                             SettingsRepository settingsRepository) {
        this.appContext = context.getApplicationContext();
        this.database = database;
        this.settingsRepository = settingsRepository;
    }

    public static final class BackupExportOutcome {
        public final boolean success;
        public final int recordCount;
        public final int mediaCount;
        public final String errorMessage;

        public BackupExportOutcome(boolean success, int recordCount, int mediaCount, String errorMessage) {
            this.success = success;
            this.recordCount = recordCount;
            this.mediaCount = mediaCount;
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }
    }

    public static final class StagedBackupHandle {
        private final BackupImportManager.StagedBackup staged;
        public final boolean valid;
        public final String errorMessage;
        public final String exportedAtUtc;
        public final int vehicleCount;
        public final int tripCount;
        public final int fuelRecordCount;
        public final int expenseCount;
        public final int maintenanceItemCount;
        public final int mediaCount;

        private StagedBackupHandle(BackupImportManager.StagedBackup staged,
                                   boolean valid,
                                   String errorMessage,
                                   String exportedAtUtc,
                                   int vehicleCount,
                                   int tripCount,
                                   int fuelRecordCount,
                                   int expenseCount,
                                   int maintenanceItemCount,
                                   int mediaCount) {
            this.staged = staged;
            this.valid = valid;
            this.errorMessage = errorMessage != null ? errorMessage : "";
            this.exportedAtUtc = exportedAtUtc != null ? exportedAtUtc : "";
            this.vehicleCount = vehicleCount;
            this.tripCount = tripCount;
            this.fuelRecordCount = fuelRecordCount;
            this.expenseCount = expenseCount;
            this.maintenanceItemCount = maintenanceItemCount;
            this.mediaCount = mediaCount;
        }
    }

    public static final class BackupRestoreOutcome {
        public final boolean success;
        public final int restoredRecordCount;
        public final int restoredMediaCount;
        public final String errorMessage;

        public BackupRestoreOutcome(boolean success, int restoredRecordCount, int restoredMediaCount, String errorMessage) {
            this.success = success;
            this.restoredRecordCount = restoredRecordCount;
            this.restoredMediaCount = restoredMediaCount;
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }
    }

    public void clearAllLocalDataSync() {
        try (AppLifecycleQuiesceCoordinator.QuiesceToken ignored =
                     AppLifecycleQuiesceCoordinator.beginQuiesce(appContext, "clear_all_local_data")) {
            database.wipeAllUserData();
            settingsRepository.clearAll();
            ImageLoadUtils.clearAllPermanentMedia(appContext);
        }
    }

    public void clearAllLocalDataAsync(Runnable onDone) {
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            clearAllLocalDataSync();
            if (onDone != null) MainThreadHelper.post(onDone);
        });
    }

    public boolean isBackupRestoreInProgress() {
        return BackupImportManager.isRestoreInProgress();
    }

    public void exportAllDataBackupAsync(Uri destinationUri, ResultCallback<BackupExportOutcome> callback) {
        BackupExportManager.exportAllDataToZip(appContext, destinationUri, res -> {
            if (callback == null) return;
            if (res == null) {
                callback.onResult(new BackupExportOutcome(false, 0, 0, "Export failed"));
                return;
            }
            callback.onResult(new BackupExportOutcome(res.success, res.recordCount, res.mediaCount, res.errorMessage));
        });
    }

    public void exportVehicleBackupAsync(long vehicleId, Uri destinationUri, ResultCallback<BackupExportOutcome> callback) {
        BackupExportManager.exportVehicleToZip(appContext, vehicleId, destinationUri, res -> {
            if (callback == null) return;
            if (res == null) {
                callback.onResult(new BackupExportOutcome(false, 0, 0, "Vehicle export failed"));
                return;
            }
            callback.onResult(new BackupExportOutcome(res.success, res.recordCount, res.mediaCount, res.errorMessage));
        });
    }

    public void inspectAndStageBackupAsync(Uri sourceUri, ResultCallback<StagedBackupHandle> callback) {
        if (sourceUri == null) {
            if (callback != null) {
                callback.onResult(new StagedBackupHandle(null, false, "No backup file selected.", "", 0, 0, 0, 0, 0, 0));
            }
            return;
        }
        BackupImportManager.inspectAndStageZipAsync(appContext, sourceUri, staged -> {
            if (callback == null) return;
            if (staged == null || !staged.valid || staged.payload == null) {
                String err = staged != null ? staged.errorMessage : "Unable to read the selected backup file.";
                callback.onResult(new StagedBackupHandle(staged, false, err, "", 0, 0, 0, 0, 0, 0));
                return;
            }
            BackupExportManager.BackupPayload p = staged.payload;
            callback.onResult(new StagedBackupHandle(
                    staged,
                    true,
                    "",
                    p.exportedAtUtc,
                    p.vehicles.size(),
                    p.trips.size(),
                    p.fuelRecords.size(),
                    p.expenses.size(),
                    p.maintenanceItems.size(),
                    staged.mediaCount));
        });
    }

    public void restoreStagedBackupAsync(StagedBackupHandle handle, ResultCallback<BackupRestoreOutcome> callback) {
        if (handle == null || handle.staged == null) {
            if (callback != null) {
                callback.onResult(new BackupRestoreOutcome(false, 0, 0, "No staged backup available."));
            }
            return;
        }
        BackupImportManager.restoreStagedBackupAsync(appContext, handle.staged, res -> {
            if (callback == null) return;
            if (res == null) {
                callback.onResult(new BackupRestoreOutcome(false, 0, 0, "Restore failed; existing data was preserved."));
                return;
            }
            callback.onResult(new BackupRestoreOutcome(res.success, res.restoredRecordCount, res.restoredMediaCount, res.errorMessage));
        });
    }

    public void cleanupStagedBackup(StagedBackupHandle handle) {
        if (handle != null && handle.staged != null) {
            BackupImportManager.cleanupStagedBackup(handle.staged);
        }
    }
}
