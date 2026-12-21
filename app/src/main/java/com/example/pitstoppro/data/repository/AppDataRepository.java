package com.example.pitstoppro.data.repository;

import android.content.Context;
import android.net.Uri;

import com.example.pitstoppro.data.backup.BackupExportManager;
import com.example.pitstoppro.data.backup.BackupImportManager;
import com.example.pitstoppro.data.backup.CsvRecordCodec;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.service.AppLifecycleQuiesceCoordinator;
import com.example.pitstoppro.utils.ImageLoadUtils;
import com.example.pitstoppro.utils.MainThreadHelper;
import com.example.pitstoppro.utils.PitStopLogger;

import java.io.OutputStream;

/**
 * Repository encapsulating full local data clearing, local ZIP backup export/import, and
 * streaming RFC-4180 CSV ledger exports over Room, SettingsRepository, and permanent media storage
 * so Control classes never depend on PitStopDatabase or backup manager implementations directly.
 */
public class AppDataRepository {
    private final Context appContext;
    private final PitStopDatabase database;
    private final SettingsRepository settingsRepository;
    private final VehicleRepository vehicleRepository;
    private final FuelRepository fuelRepository;
    private final ExpenseRepository expenseRepository;

    /**
     * Creates a repository backed by default {@link VehicleRepository}, {@link FuelRepository},
     * and {@link ExpenseRepository} instances constructed from {@code database}.
     *
     * @param context application or activity context; its application context is retained
     * @param database Room database used for data wipes and child repositories
     * @param settingsRepository preferences store cleared during full local data wipes
     */
    public AppDataRepository(Context context,
                             PitStopDatabase database,
                             SettingsRepository settingsRepository) {
        this(context,
                database,
                settingsRepository,
                new VehicleRepository(context, database, settingsRepository),
                new FuelRepository(database),
                new ExpenseRepository(database));
    }

    /**
     * Creates a repository with explicit collaborator repositories for dependency injection or testing.
     *
     * @param context application or activity context; its application context is retained
     * @param database Room database used for full data wipes
     * @param settingsRepository preferences store cleared during full local data wipes
     * @param vehicleRepository repository used to resolve the active vehicle for URI exports
     * @param fuelRepository repository supplying fuel history for CSV exports
     * @param expenseRepository repository supplying expense records for CSV exports
     */
    public AppDataRepository(Context context,
                             PitStopDatabase database,
                             SettingsRepository settingsRepository,
                             VehicleRepository vehicleRepository,
                             FuelRepository fuelRepository,
                             ExpenseRepository expenseRepository) {
        this.appContext = context.getApplicationContext();
        this.database = database;
        this.settingsRepository = settingsRepository;
        this.vehicleRepository = vehicleRepository;
        this.fuelRepository = fuelRepository;
        this.expenseRepository = expenseRepository;
    }

    /** Outcome returned after a full or per-vehicle ZIP backup export attempt. */
    public static final class BackupExportOutcome {
        public final boolean success;
        public final int recordCount;
        public final int mediaCount;
        public final String errorMessage;

        /**
         * Creates an immutable backup export outcome.
         *
         * @param success {@code true} if the backup archive was written successfully
         * @param recordCount number of database records exported
         * @param mediaCount number of media files bundled into the archive
         * @param errorMessage failure reason, or {@code null} (normalized to empty string)
         */
        public BackupExportOutcome(boolean success, int recordCount, int mediaCount, String errorMessage) {
            this.success = success;
            this.recordCount = recordCount;
            this.mediaCount = mediaCount;
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }
    }

    /** Outcome returned after a streaming RFC-4180 CSV fuel or expense export attempt. */
    public static final class CsvExportOutcome {
        public final boolean success;
        public final int rowCount;
        public final boolean emptyDataset;
        public final String errorMessage;

        /**
         * Creates an immutable CSV export outcome.
         *
         * @param success {@code true} if the CSV stream was written successfully
         * @param rowCount number of data rows exported
         * @param emptyDataset {@code true} if export succeeded with zero data rows
         * @param errorMessage failure reason, or {@code null} (normalized to empty string)
         */
        public CsvExportOutcome(boolean success, int rowCount, boolean emptyDataset, String errorMessage) {
            this.success = success;
            this.rowCount = rowCount;
            this.emptyDataset = emptyDataset;
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }
    }

    /** Opaque handle wrapping a validated staged backup archive awaiting restore confirmation. */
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

    /** Outcome returned after executing a full backup restore, preserving pre/post-commit failure semantics. */
    public static final class BackupRestoreOutcome {
        public final boolean success;
        public final int restoredRecordCount;
        public final int restoredMediaCount;
        public final String errorMessage;

        /**
         * Creates an immutable backup restore outcome.
         *
         * @param success {@code true} if the restore completed cleanly
         * @param restoredRecordCount number of database records restored
         * @param restoredMediaCount number of media files restored
         * @param errorMessage failure reason, or {@code null} (normalized to empty string)
         */
        public BackupRestoreOutcome(boolean success, int restoredRecordCount, int restoredMediaCount, String errorMessage) {
            this.success = success;
            this.restoredRecordCount = restoredRecordCount;
            this.restoredMediaCount = restoredMediaCount;
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }
    }

    /**
     * Synchronously wipes all Room user data, clears {@link SettingsRepository}, and removes all
     * permanent media files while holding an {@link AppLifecycleQuiesceCoordinator} quiesce token.
     */
    public void clearAllLocalDataSync() {
        PitStopLogger.info("PitStopData", "Clearing all local user data");
        try (AppLifecycleQuiesceCoordinator.QuiesceToken ignored =
                     AppLifecycleQuiesceCoordinator.beginQuiesce(appContext, "clear_all_local_data")) {
            database.wipeAllUserData();
            settingsRepository.clearAll();
            ImageLoadUtils.clearAllPermanentMedia(appContext);
        }
        PitStopLogger.info("PitStopData", "Local user data cleared cleanly");
    }

    /** Exports one vehicle's Room fuel history to RFC-4180 CSV text using the shared repository. */
    public String exportVehicleFuelCsvSync(long vehicleId) {
        return CsvRecordCodec.exportFuelRecordsToCsv(fuelRepository.getFuelHistorySync(vehicleId));
    }

    /** Exports one vehicle's Room expense ledger to RFC-4180 CSV text using the shared repository. */
    public String exportVehicleExpensesCsvSync(long vehicleId) {
        return CsvRecordCodec.exportExpensesToCsv(expenseRepository.searchExpensesSync(vehicleId, "All", ""));
    }

    /** Streams one vehicle's Room fuel history directly to {@code outputStream} as RFC-4180 CSV. */
    public CsvExportOutcome exportVehicleFuelCsvToStreamSync(long vehicleId, OutputStream outputStream) {
        if (vehicleId <= 0 || outputStream == null) {
            return new CsvExportOutcome(false, 0, false, "Invalid vehicle or output destination.");
        }
        try {
            int rows = CsvRecordCodec.writeFuelRecordsCsv(
                    fuelRepository.getFuelHistorySync(vehicleId), outputStream);
            return new CsvExportOutcome(true, rows, rows == 0, "");
        } catch (Exception ex) {
            PitStopLogger.error("PitStopCsv", "Fuel CSV stream export failed for vehicleId=" + vehicleId, ex);
            return new CsvExportOutcome(false, 0, false, safeErrorMessage(ex, "Fuel CSV export failed."));
        }
    }

    /** Streams one vehicle's Room expense ledger directly to {@code outputStream} as RFC-4180 CSV. */
    public CsvExportOutcome exportVehicleExpensesCsvToStreamSync(long vehicleId, OutputStream outputStream) {
        if (vehicleId <= 0 || outputStream == null) {
            return new CsvExportOutcome(false, 0, false, "Invalid vehicle or output destination.");
        }
        try {
            int rows = CsvRecordCodec.writeExpensesCsv(
                    expenseRepository.searchExpensesSync(vehicleId, "All", ""), outputStream);
            return new CsvExportOutcome(true, rows, rows == 0, "");
        } catch (Exception ex) {
            PitStopLogger.error("PitStopCsv", "Expense CSV stream export failed for vehicleId=" + vehicleId, ex);
            return new CsvExportOutcome(false, 0, false, safeErrorMessage(ex, "Expense CSV export failed."));
        }
    }

    /**
     * Exports one vehicle's fuel history to RFC-4180 CSV text on {@link PitStopDatabase#DB_EXECUTOR},
     * posting the result (or an empty string on error) to {@code callback} on the main thread if
     * the captured lifecycle generation remains active.
     *
     * @param vehicleId target vehicle ID
     * @param callback main-thread callback receiving the CSV text, or {@code null}
     */
    public void exportVehicleFuelCsvAsync(long vehicleId, ResultCallback<String> callback) {
        final long capturedGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                return;
            }
            String result;
            try {
                result = exportVehicleFuelCsvSync(vehicleId);
            } catch (Exception ex) {
                PitStopLogger.error("PitStopCsv", "Async fuel CSV export failed for vehicleId=" + vehicleId, ex);
                result = "";
            }
            postIfGenerationActive(capturedGen, callback, result);
        });
    }

    /**
     * Exports one vehicle's expense ledger to RFC-4180 CSV text on {@link PitStopDatabase#DB_EXECUTOR},
     * posting the result (or an empty string on error) to {@code callback} on the main thread if
     * the captured lifecycle generation remains active.
     *
     * @param vehicleId target vehicle ID
     * @param callback main-thread callback receiving the CSV text, or {@code null}
     */
    public void exportVehicleExpensesCsvAsync(long vehicleId, ResultCallback<String> callback) {
        final long capturedGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                return;
            }
            String result;
            try {
                result = exportVehicleExpensesCsvSync(vehicleId);
            } catch (Exception ex) {
                PitStopLogger.error("PitStopCsv", "Async expense CSV export failed for vehicleId=" + vehicleId, ex);
                result = "";
            }
            postIfGenerationActive(capturedGen, callback, result);
        });
    }

    /**
     * Streams the active vehicle's fuel history as RFC-4180 CSV to {@code destinationUri} on
     * {@link PitStopDatabase#DB_EXECUTOR}, delivering the outcome on the main thread if the
     * captured lifecycle generation remains active.
     *
     * @param destinationUri SAF destination URI opened via {@link android.content.ContentResolver}
     * @param callback main-thread callback receiving the export outcome, or {@code null}
     */
    public void exportActiveVehicleFuelCsvToUriAsync(Uri destinationUri, ResultCallback<CsvExportOutcome> callback) {
        exportActiveVehicleCsvToUriAsync(destinationUri, true, callback);
    }

    /**
     * Streams the active vehicle's expense ledger as RFC-4180 CSV to {@code destinationUri} on
     * {@link PitStopDatabase#DB_EXECUTOR}, delivering the outcome on the main thread if the
     * captured lifecycle generation remains active.
     *
     * @param destinationUri SAF destination URI opened via {@link android.content.ContentResolver}
     * @param callback main-thread callback receiving the export outcome, or {@code null}
     */
    public void exportActiveVehicleExpensesCsvToUriAsync(Uri destinationUri, ResultCallback<CsvExportOutcome> callback) {
        exportActiveVehicleCsvToUriAsync(destinationUri, false, callback);
    }

    private void exportActiveVehicleCsvToUriAsync(Uri destinationUri,
                                                  boolean fuelLedger,
                                                  ResultCallback<CsvExportOutcome> callback) {
        final long capturedGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        if (destinationUri == null) {
            postIfGenerationActive(capturedGen, callback,
                    new CsvExportOutcome(false, 0, false, "No export destination selected."));
            return;
        }
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                return;
            }
            CsvExportOutcome outcome;
            try {
                Vehicle active = vehicleRepository.getActiveVehicleSync();
                if (active == null) {
                    outcome = new CsvExportOutcome(false, 0, false, "No active vehicle selected to export.");
                } else {
                    try (OutputStream out = appContext.getContentResolver().openOutputStream(destinationUri)) {
                        if (out == null) {
                            outcome = new CsvExportOutcome(false, 0, false, "Unable to open destination file.");
                        } else {
                            outcome = fuelLedger
                                    ? exportVehicleFuelCsvToStreamSync(active.getVehicleId(), out)
                                    : exportVehicleExpensesCsvToStreamSync(active.getVehicleId(), out);
                        }
                    }
                }
            } catch (Exception ex) {
                PitStopLogger.error("PitStopCsv",
                        (fuelLedger ? "Fuel" : "Expense") + " SAF CSV export failed", ex);
                outcome = new CsvExportOutcome(false, 0, false,
                        safeErrorMessage(ex, "Unable to write CSV export file."));
            }
            postIfGenerationActive(capturedGen, callback, outcome);
        });
    }

    private static <T> void postIfGenerationActive(long capturedGen, ResultCallback<T> callback, T value) {
        if (callback == null || !AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
            return;
        }
        MainThreadHelper.post(() -> {
            if (AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                callback.onResult(value);
            }
        });
    }

    private static String safeErrorMessage(Exception ex, String fallback) {
        String msg = ex != null ? ex.getMessage() : null;
        return (msg != null && !msg.trim().isEmpty()) ? msg : fallback;
    }

    /**
     * Runs {@link #clearAllLocalDataSync()} on {@link PitStopDatabase#DB_EXECUTOR} and posts
     * {@code onDone} to the main thread upon completion.
     *
     * @param onDone optional main-thread completion callback
     */
    public void clearAllLocalDataAsync(Runnable onDone) {
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            clearAllLocalDataSync();
            if (onDone != null) MainThreadHelper.post(onDone);
        });
    }

    /**
     * Returns whether a backup restore operation is currently in progress.
     *
     * @return {@code true} if {@link BackupImportManager} reports an active restore
     */
    public boolean isBackupRestoreInProgress() {
        return BackupImportManager.isRestoreInProgress();
    }

    /**
     * Exports all local application data and permanent media to a ZIP archive at
     * {@code destinationUri} asynchronously via {@link BackupExportManager}.
     *
     * @param destinationUri target ZIP destination URI
     * @param callback callback receiving the normalized {@link BackupExportOutcome}, or {@code null}
     */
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

    /**
     * Exports a single vehicle's data and associated media to a ZIP archive at
     * {@code destinationUri} asynchronously via {@link BackupExportManager}.
     *
     * @param vehicleId target vehicle ID
     * @param destinationUri target ZIP destination URI
     * @param callback callback receiving the normalized {@link BackupExportOutcome}, or {@code null}
     */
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

    /**
     * Inspects, validates, and stages a backup ZIP archive from {@code sourceUri} asynchronously.
     *
     * @param sourceUri source backup ZIP URI; {@code null} immediately reports an invalid handle
     * @param callback callback receiving the resulting {@link StagedBackupHandle}, or {@code null}
     */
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

    /**
     * Restores local data and media from a previously validated {@link StagedBackupHandle}
     * asynchronously via {@link BackupImportManager}.
     *
     * @param handle staged backup handle returned by {@link #inspectAndStageBackupAsync(Uri, ResultCallback)}
     * @param callback callback receiving the {@link BackupRestoreOutcome}, or {@code null}
     */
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

    /**
     * Deletes temporary staged archive files associated with {@code handle}; no-op if null.
     *
     * @param handle staged backup handle to clean up, or {@code null}
     */
    public void cleanupStagedBackup(StagedBackupHandle handle) {
        if (handle != null && handle.staged != null) {
            BackupImportManager.cleanupStagedBackup(handle.staged);
        }
    }
}
