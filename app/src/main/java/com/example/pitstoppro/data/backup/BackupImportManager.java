package com.example.pitstoppro.data.backup;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import com.example.pitstoppro.data.dao.DiagnosticSessionDao;
import com.example.pitstoppro.data.dao.ExpenseDao;
import com.example.pitstoppro.data.dao.FuelDao;
import com.example.pitstoppro.data.dao.MaintenanceDao;
import com.example.pitstoppro.data.dao.PetrolStationDao;
import com.example.pitstoppro.data.dao.ReceiptDao;
import com.example.pitstoppro.data.dao.TripDao;
import com.example.pitstoppro.data.dao.VehicleDao;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.local.entity.DiagnosticSessionEntity;
import com.example.pitstoppro.data.local.entity.ExpenseEntity;
import com.example.pitstoppro.data.local.entity.FuelRecordEntity;
import com.example.pitstoppro.data.local.entity.LocationSampleEntity;
import com.example.pitstoppro.data.local.entity.MaintenanceItemEntity;
import com.example.pitstoppro.data.local.entity.OdometerAdjustmentEntity;
import com.example.pitstoppro.data.local.entity.PetrolStationEntity;
import com.example.pitstoppro.data.local.entity.ReceiptDataEntity;
import com.example.pitstoppro.data.local.entity.ReminderEntity;
import com.example.pitstoppro.data.local.entity.ServiceRecordEntity;
import com.example.pitstoppro.data.local.entity.TripEntity;
import com.example.pitstoppro.data.local.entity.VehicleEntity;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.ResultCallback;
import com.example.pitstoppro.data.repository.SettingsRepository;
import com.example.pitstoppro.utils.ImageLoadUtils;
import com.example.pitstoppro.utils.MainThreadHelper;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;

/**
 * Defensive Storage Access Framework (SAF) local ZIP backup importer & full-restore coordinator.
 * Validates archive integrity, schema version, path safety, foreign-key relationships, and
 * media references before replacing the Room database atomically inside a single transaction.
 */
public final class BackupImportManager {
    private static final String STAGING_ROOT_DIR = "backup_import_staging";
    private static final int MAX_ZIP_ENTRIES = 5_000;
    private static final long MAX_JSON_BYTES = 25L * 1024L * 1024L;
    private static final long MAX_TOTAL_UNCOMPRESSED_BYTES = 200L * 1024L * 1024L;

    private static final AtomicBoolean RESTORE_IN_PROGRESS = new AtomicBoolean(false);

    private BackupImportManager() {}

    public static final class StagedBackup {
        public final boolean valid;
        public final String errorMessage;
        @Nullable public final File stagingDir;
        @Nullable public final BackupExportManager.BackupPayload payload;
        public final Map<String, File> stagedVehiclePhotos;
        public final Map<String, File> stagedReceipts;
        public final int mediaCount;

        private StagedBackup(boolean valid,
                             String errorMessage,
                             @Nullable File stagingDir,
                             @Nullable BackupExportManager.BackupPayload payload,
                             Map<String, File> stagedVehiclePhotos,
                             Map<String, File> stagedReceipts) {
            this.valid = valid;
            this.errorMessage = errorMessage == null ? "" : errorMessage;
            this.stagingDir = stagingDir;
            this.payload = payload;
            this.stagedVehiclePhotos = stagedVehiclePhotos != null
                    ? Collections.unmodifiableMap(stagedVehiclePhotos)
                    : Collections.emptyMap();
            this.stagedReceipts = stagedReceipts != null
                    ? Collections.unmodifiableMap(stagedReceipts)
                    : Collections.emptyMap();
            this.mediaCount = this.stagedVehiclePhotos.size() + this.stagedReceipts.size();
        }

        public static StagedBackup invalid(String errorMessage) {
            return new StagedBackup(false, errorMessage, null, null, null, null);
        }

        public static StagedBackup valid(File stagingDir,
                                         BackupExportManager.BackupPayload payload,
                                         Map<String, File> photos,
                                         Map<String, File> receipts) {
            return new StagedBackup(true, "", stagingDir, payload, photos, receipts);
        }
    }

    public static final class RestoreResult {
        public final boolean success;
        public final int restoredRecordCount;
        public final int restoredMediaCount;
        public final String errorMessage;

        public RestoreResult(boolean success, int restoredRecordCount, int restoredMediaCount, String errorMessage) {
            this.success = success;
            this.restoredRecordCount = restoredRecordCount;
            this.restoredMediaCount = restoredMediaCount;
            this.errorMessage = errorMessage == null ? "" : errorMessage;
        }
    }

    public static boolean isRestoreInProgress() {
        return RESTORE_IN_PROGRESS.get();
    }

    public static void cleanupStagedBackup(@Nullable StagedBackup staged) {
        if (staged != null && staged.stagingDir != null) {
            deleteRecursively(staged.stagingDir);
        }
    }

    public static void inspectAndStageZipAsync(@NonNull Context context,
                                               @NonNull Uri sourceUri,
                                               @Nullable ResultCallback<StagedBackup> callback) {
        Context appCtx = context.getApplicationContext();
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            StagedBackup result = inspectAndStageZipSync(appCtx, sourceUri);
            if (callback != null) {
                MainThreadHelper.post(() -> callback.onResult(result));
            }
        });
    }

    public static StagedBackup inspectAndStageZipSync(@NonNull Context context, @NonNull Uri sourceUri) {
        Context appCtx = context.getApplicationContext();
        try (InputStream in = appCtx.getContentResolver().openInputStream(sourceUri)) {
            if (in == null) {
                return StagedBackup.invalid("Unable to read the selected backup file.");
            }
            return inspectAndStageZipFromStreamSync(appCtx, in);
        } catch (Exception ex) {
            return StagedBackup.invalid("Unable to open selected backup: "
                    + (ex.getMessage() != null ? ex.getMessage() : "I/O error"));
        }
    }

    @VisibleForTesting
    public static StagedBackup inspectAndStageZipFromStreamSync(@NonNull Context context,
                                                                @NonNull InputStream zipInputStream) {
        Context appCtx = context.getApplicationContext();
        File stagingRoot = new File(appCtx.getCacheDir(), STAGING_ROOT_DIR);
        File stagingDir = new File(stagingRoot, "stage_" + UUID.randomUUID().toString().replace("-", ""));
        if (!stagingDir.exists() && !stagingDir.mkdirs()) {
            return StagedBackup.invalid("Unable to create temporary staging directory.");
        }

        try {
            String backupJson = null;
            Map<String, File> stagedPhotos = new LinkedHashMap<>();
            Map<String, File> stagedReceipts = new LinkedHashMap<>();

            int entryCount = 0;
            long totalBytes = 0L;
            String canonicalRoot = stagingDir.getCanonicalPath() + File.separator;

            try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(zipInputStream))) {
                ZipEntry entry;
                byte[] buffer = new byte[8192];
                while ((entry = zis.getNextEntry()) != null) {
                    entryCount++;
                    if (entryCount > MAX_ZIP_ENTRIES) {
                        return failStaging(stagingDir, "Backup archive contains too many entries.");
                    }

                    String rawName = entry.getName();
                    if (rawName == null || rawName.indexOf('\0') >= 0) {
                        return failStaging(stagingDir, "Unsafe archive entry detected.");
                    }
                    String normalized = rawName.replace('\\', '/');
                    if (normalized.startsWith("/") || normalized.contains(":") || containsDotDotSegment(normalized)) {
                        return failStaging(stagingDir, "Unsafe archive path traversal detected: " + rawName);
                    }

                    if (entry.isDirectory()) {
                        zis.closeEntry();
                        continue;
                    }

                    File outFile = new File(stagingDir, normalized);
                    if (!outFile.getCanonicalPath().startsWith(canonicalRoot)) {
                        return failStaging(stagingDir, "Unsafe archive entry resolved outside staging directory.");
                    }

                    if ("backup.json".equals(normalized)) {
                        ByteArrayOutputStream jsonOut = new ByteArrayOutputStream();
                        long jsonBytes = 0L;
                        int read;
                        while ((read = zis.read(buffer)) != -1) {
                            jsonBytes += read;
                            totalBytes += read;
                            if (jsonBytes > MAX_JSON_BYTES || totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                                return failStaging(stagingDir, "Backup metadata exceeds maximum safe size.");
                            }
                            jsonOut.write(buffer, 0, read);
                        }
                        backupJson = jsonOut.toString(StandardCharsets.UTF_8.name());
                    } else if (normalized.startsWith("vehicle_photos/") || normalized.startsWith("receipts/")) {
                        boolean isPhoto = normalized.startsWith("vehicle_photos/");
                        String rel = normalized.substring(isPhoto ? "vehicle_photos/".length() : "receipts/".length());
                        if (rel.isEmpty() || rel.contains("/")) {
                            return failStaging(stagingDir, "Unexpected nested media path in backup archive: " + normalized);
                        }
                        File parent = outFile.getParentFile();
                        if (parent != null && !parent.exists() && !parent.mkdirs()) {
                            return failStaging(stagingDir, "Unable to prepare media staging folder.");
                        }
                        try (FileOutputStream fos = new FileOutputStream(outFile)) {
                            int read;
                            while ((read = zis.read(buffer)) != -1) {
                                totalBytes += read;
                                if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                                    return failStaging(stagingDir, "Backup archive exceeds maximum safe uncompressed size.");
                                }
                                fos.write(buffer, 0, read);
                            }
                            fos.flush();
                        }
                        if (isPhoto) {
                            stagedPhotos.put(rel, outFile);
                        } else {
                            stagedReceipts.put(rel, outFile);
                        }
                    } else {
                        return failStaging(stagingDir, "Unsupported entry inside backup archive: " + normalized);
                    }
                    zis.closeEntry();
                }
            } catch (ZipException | IllegalArgumentException ex) {
                return failStaging(stagingDir, "Corrupted or invalid ZIP backup archive.");
            }

            if (entryCount == 0) {
                return failStaging(stagingDir, "Selected file is corrupted or not a valid ZIP backup archive.");
            }
            if (backupJson == null || backupJson.trim().isEmpty()) {
                return failStaging(stagingDir, "Invalid backup archive: missing backup.json.");
            }

            BackupExportManager.BackupPayload payload;
            try {
                payload = BackupExportManager.parseBackupJson(backupJson);
            } catch (Exception ex) {
                return failStaging(stagingDir, "Corrupted backup metadata: backup.json cannot be parsed.");
            }
            if (payload == null) {
                return failStaging(stagingDir, "Corrupted backup metadata: backup.json is empty.");
            }
            if (payload.schemaVersion < 1 || payload.schemaVersion > BackupExportManager.BACKUP_SCHEMA_VERSION) {
                return failStaging(stagingDir,
                        "Unsupported backup version (v" + payload.schemaVersion + "). Supported version: v"
                                + BackupExportManager.BACKUP_SCHEMA_VERSION + ".");
            }
            if (payload.exportedAtUtc == null || payload.exportedAtUtc.trim().isEmpty()) {
                return failStaging(stagingDir, "Invalid backup: missing export timestamp.");
            }
            if (payload.vehicles == null || payload.trips == null || payload.expenses == null) {
                return failStaging(stagingDir, "Invalid backup: required core tables are missing.");
            }
            normalizeOptionalLists(payload);

            String integrityError = validatePayloadIntegrityAndMedia(payload, stagedPhotos, stagedReceipts);
            if (integrityError != null) {
                return failStaging(stagingDir, integrityError);
            }

            return StagedBackup.valid(stagingDir, payload, stagedPhotos, stagedReceipts);
        } catch (IOException ex) {
            return failStaging(stagingDir, "Corrupted or unreadable ZIP backup archive.");
        } catch (Exception ex) {
            return failStaging(stagingDir, "Failed to validate backup: "
                    + (ex.getMessage() != null ? ex.getMessage() : "unexpected error"));
        }
    }

    public static void restoreStagedBackupAsync(@NonNull Context context,
                                                @NonNull StagedBackup staged,
                                                @Nullable ResultCallback<RestoreResult> callback) {
        Context appCtx = context.getApplicationContext();
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            RestoreResult res = restoreStagedBackupSync(appCtx, staged);
            if (callback != null) {
                MainThreadHelper.post(() -> callback.onResult(res));
            }
        });
    }

    public static RestoreResult restoreStagedBackupSync(@NonNull Context context, @NonNull StagedBackup staged) {
        return restoreStagedBackupInternal(context, staged, null);
    }

    @VisibleForTesting
    public static RestoreResult restoreStagedBackupInternal(@NonNull Context context,
                                                            @NonNull StagedBackup staged,
                                                            @Nullable Runnable postInsertHookInTransaction) {
        if (!staged.valid || staged.payload == null) {
            cleanupStagedBackup(staged);
            return new RestoreResult(false, 0, 0,
                    staged.errorMessage.isEmpty() ? "Backup failed validation." : staged.errorMessage);
        }
        if (!RESTORE_IN_PROGRESS.compareAndSet(false, true)) {
            return new RestoreResult(false, 0, 0, "A backup restore is already in progress.");
        }

        Context appCtx = context.getApplicationContext();
        File rollbackSnapshotFile = null;
        List<File> newlyCreatedMediaFiles = new ArrayList<>();
        try {
            RepositoryProvider.init(appCtx);
            RepositoryProvider rp = RepositoryProvider.get();
            PitStopDatabase db = rp.getDatabase();

            // 1. Snapshot current local data before touching the database.
            File stagingRoot = new File(appCtx.getCacheDir(), STAGING_ROOT_DIR);
            if (!stagingRoot.exists()) {
                //noinspection ResultOfMethodCallIgnored
                stagingRoot.mkdirs();
            }
            rollbackSnapshotFile = new File(stagingRoot,
                    "rollback_" + UUID.randomUUID().toString().replace("-", "") + ".zip");
            BackupExportManager.BackupPayload preRestoreSnapshot = BackupExportManager.buildFullBackupPayloadSync(appCtx);
            try (FileOutputStream fos = new FileOutputStream(rollbackSnapshotFile)) {
                BackupExportManager.ExportResult snapRes =
                        BackupExportManager.writePayloadToZipStream(preRestoreSnapshot, fos);
                if (!snapRes.success) {
                    return new RestoreResult(false, 0, 0,
                            "Unable to create pre-restore safety snapshot: " + snapRes.errorMessage);
                }
            }

            // 2. Capture list of existing permanent media files (only replaced after DB transaction commits).
            File vehiclePhotosDir = ImageLoadUtils.getVehiclePhotosDir(appCtx);
            File receiptsDir = ImageLoadUtils.getReceiptsDir(appCtx);
            List<File> previousPermanentMedia = new ArrayList<>();
            collectFiles(vehiclePhotosDir, previousPermanentMedia);
            collectFiles(receiptsDir, previousPermanentMedia);

            // 3. Stage restored media files into permanent app-private dirs BEFORE DB transaction.
            String runTag = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
            Map<String, String> restoredPhotoPaths = stageMediaIntoPermanentDir(
                    staged.stagedVehiclePhotos, vehiclePhotosDir, runTag, newlyCreatedMediaFiles);
            Map<String, String> restoredReceiptPaths = stageMediaIntoPermanentDir(
                    staged.stagedReceipts, receiptsDir, runTag, newlyCreatedMediaFiles);

            // Deep-copy payload entities via JSON round-trip so callers/staged copies stay immutable and paths are updated cleanly.
            BackupExportManager.BackupPayload restorePayload =
                    BackupExportManager.parseBackupJson(BackupExportManager.serializePayload(staged.payload));
            normalizeOptionalLists(restorePayload);

            rewriteMediaReferences(restorePayload, restoredPhotoPaths, restoredReceiptPaths);
            sanitizeVehicleOnlyStationReferencesIfNeeded(restorePayload);

            // 4. Atomic Room database replacement.
            db.runInTransaction(() -> {
                clearAllTablesInTransaction(db);
                insertAllTablesInTransaction(db, restorePayload);
                if (postInsertHookInTransaction != null) {
                    postInsertHookInTransaction.run();
                }
            });

            // 5. Commit succeeded: apply restored user preferences & clean up old obsolete media/temp files.
            applyRestoredSettings(rp.getSettings(), restorePayload);

            Set<String> newPathsSet = new HashSet<>();
            for (File f : newlyCreatedMediaFiles) {
                newPathsSet.add(f.getAbsolutePath());
            }
            for (File oldFile : previousPermanentMedia) {
                if (!newPathsSet.contains(oldFile.getAbsolutePath())) {
                    ImageLoadUtils.deleteFileByPath(oldFile.getAbsolutePath());
                }
            }

            int restoredMedia = restoredPhotoPaths.size() + restoredReceiptPaths.size();
            return new RestoreResult(true, restorePayload.totalRecordCount(), restoredMedia, "");
        } catch (Exception ex) {
            for (File created : newlyCreatedMediaFiles) {
                ImageLoadUtils.deleteFileByPath(created.getAbsolutePath());
            }
            String reason = ex.getMessage() != null && !ex.getMessage().trim().isEmpty()
                    ? ex.getMessage() : "Database restoration failed.";
            return new RestoreResult(false, 0, 0, "Backup restore failed; previous data kept intact. (" + reason + ")");
        } finally {
            cleanupStagedBackup(staged);
            if (rollbackSnapshotFile != null) {
                ImageLoadUtils.deleteFileByPath(rollbackSnapshotFile.getAbsolutePath());
            }
            RESTORE_IN_PROGRESS.set(false);
        }
    }

    private static void clearAllTablesInTransaction(PitStopDatabase db) {
        FuelDao fuelDao = db.fuelDao();
        ExpenseDao expenseDao = db.expenseDao();
        TripDao tripDao = db.tripDao();
        MaintenanceDao maintDao = db.maintenanceDao();
        ReceiptDao receiptDao = db.receiptDao();
        DiagnosticSessionDao diagDao = db.diagnosticSessionDao();
        PetrolStationDao stationDao = db.petrolStationDao();
        VehicleDao vehicleDao = db.vehicleDao();

        // Delete child tables before parent tables respecting foreign keys.
        fuelDao.deleteAllFuelRecords();
        maintDao.deleteAllServiceRecords();
        maintDao.deleteAllReminders();
        tripDao.deleteAllSamples();
        diagDao.deleteAllSessions();
        vehicleDao.deleteAllOdometerAdjustments();
        expenseDao.deleteAllExpenses();
        receiptDao.deleteAllReceipts();
        maintDao.deleteAllItems();
        tripDao.deleteAllTrips();
        stationDao.deleteAllStations();
        vehicleDao.deleteAllVehicles();
    }

    private static void insertAllTablesInTransaction(PitStopDatabase db, BackupExportManager.BackupPayload p) {
        VehicleDao vehicleDao = db.vehicleDao();
        PetrolStationDao stationDao = db.petrolStationDao();
        TripDao tripDao = db.tripDao();
        ReceiptDao receiptDao = db.receiptDao();
        ExpenseDao expenseDao = db.expenseDao();
        FuelDao fuelDao = db.fuelDao();
        MaintenanceDao maintDao = db.maintenanceDao();
        DiagnosticSessionDao diagDao = db.diagnosticSessionDao();

        for (VehicleEntity v : p.vehicles) {
            vehicleDao.insertVehicle(v);
        }
        for (PetrolStationEntity st : p.petrolStations) {
            stationDao.upsertStation(st);
        }
        for (OdometerAdjustmentEntity adj : p.odometerAdjustments) {
            vehicleDao.insertOdometerAdjustment(adj);
        }
        for (TripEntity t : p.trips) {
            tripDao.insertTrip(t);
        }
        for (LocationSampleEntity s : p.locationSamples) {
            tripDao.insertSample(s);
        }
        for (ReceiptDataEntity r : p.receiptData) {
            receiptDao.insertReceipt(r);
        }
        for (ExpenseEntity e : p.expenses) {
            expenseDao.insertExpense(e);
        }
        for (FuelRecordEntity f : p.fuelRecords) {
            fuelDao.insertFuel(f);
        }
        for (MaintenanceItemEntity m : p.maintenanceItems) {
            maintDao.insertItem(m);
        }
        for (ServiceRecordEntity sr : p.serviceRecords) {
            maintDao.insertServiceRecord(sr);
        }
        for (ReminderEntity rem : p.reminders) {
            maintDao.insertReminder(rem);
        }
        for (DiagnosticSessionEntity ds : p.diagnosticSessions) {
            diagDao.insertSession(ds);
        }
    }

    private static Map<String, String> stageMediaIntoPermanentDir(
            Map<String, File> stagedFiles,
            File targetDir,
            String runTag,
            List<File> createdTracker) throws IOException {
        Map<String, String> mapped = new LinkedHashMap<>();
        if (stagedFiles == null || stagedFiles.isEmpty()) {
            return mapped;
        }
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            throw new IOException("Unable to create permanent media folder: " + targetDir.getName());
        }
        String canonicalTarget = targetDir.getCanonicalPath() + File.separator;
        for (Map.Entry<String, File> entry : stagedFiles.entrySet()) {
            String rawBase = entry.getKey();
            File src = entry.getValue();
            if (src == null || !src.exists() || !src.isFile()) {
                throw new IOException("Staged media file missing: " + rawBase);
            }
            String cleanBase = stripPreviousRestorePrefix(rawBase);
            File dest = new File(targetDir, "restored_" + runTag + "_" + cleanBase);
            if (!dest.getCanonicalPath().startsWith(canonicalTarget)) {
                throw new IOException("Unsafe target media path: " + rawBase);
            }
            copyFile(src, dest);
            createdTracker.add(dest);
            mapped.put(rawBase, dest.getAbsolutePath());
        }
        return mapped;
    }

    private static void rewriteMediaReferences(BackupExportManager.BackupPayload payload,
                                               Map<String, String> photoMap,
                                               Map<String, String> receiptMap) {
        for (VehicleEntity v : payload.vehicles) {
            if (v.photoPath != null && !v.photoPath.trim().isEmpty()) {
                String base = extractSafeMediaBasename(v.photoPath);
                if (base != null && photoMap.containsKey(base)) {
                    v.photoPath = photoMap.get(base);
                }
            }
        }
        for (ReceiptDataEntity r : payload.receiptData) {
            if (r.imagePath != null && !r.imagePath.trim().isEmpty()) {
                String base = extractSafeMediaBasename(r.imagePath);
                if (base != null && receiptMap.containsKey(base)) {
                    r.imagePath = receiptMap.get(base);
                }
            }
        }
        for (ExpenseEntity e : payload.expenses) {
            if (e.receiptUri != null && !e.receiptUri.trim().isEmpty()) {
                String base = extractSafeMediaBasename(e.receiptUri);
                if (base != null && receiptMap.containsKey(base)) {
                    e.receiptUri = receiptMap.get(base);
                }
            }
        }
    }

    private static void sanitizeVehicleOnlyStationReferencesIfNeeded(BackupExportManager.BackupPayload payload) {
        if (payload.exportScope != null
                && payload.exportScope.startsWith("VEHICLE:")
                && payload.petrolStations.isEmpty()) {
            for (FuelRecordEntity fr : payload.fuelRecords) {
                fr.stationId = null;
            }
        }
    }

    private static void applyRestoredSettings(SettingsRepository settings, BackupExportManager.BackupPayload payload) {
        settings.clearAll();
        Map<String, Object> restored = payload.settings;
        if (restored != null) {
            Object currency = restored.get("currencyUnit");
            if (currency instanceof String) settings.setCurrencyUnit((String) currency);
            Object distance = restored.get("distanceUnit");
            if (distance instanceof String) settings.setDistanceUnit((String) distance);
            Object autoTrack = restored.get("autoTripTracking");
            if (autoTrack instanceof Boolean) settings.setAutoTripTracking((Boolean) autoTrack);
            Object maintAlerts = restored.get("maintenanceAlerts");
            if (maintAlerts instanceof Boolean) settings.setMaintenanceAlerts((Boolean) maintAlerts);
            Object stationPrompts = restored.get("petrolStationPrompts");
            if (stationPrompts instanceof Boolean) settings.setPetrolStationPrompts((Boolean) stationPrompts);
        }

        // Resolve valid active non-archived selectedVehicleId
        long desiredId = -1L;
        if (restored != null && restored.get("selectedVehicleId") instanceof Number) {
            desiredId = ((Number) restored.get("selectedVehicleId")).longValue();
        }
        long resolvedSelectedId = -1L;
        for (VehicleEntity v : payload.vehicles) {
            if (!v.archived && v.vehicleId == desiredId) {
                resolvedSelectedId = v.vehicleId;
                break;
            }
        }
        if (resolvedSelectedId <= 0) {
            for (VehicleEntity v : payload.vehicles) {
                if (!v.archived && v.active) {
                    resolvedSelectedId = v.vehicleId;
                    break;
                }
            }
        }
        if (resolvedSelectedId <= 0) {
            for (VehicleEntity v : payload.vehicles) {
                if (!v.archived) {
                    resolvedSelectedId = v.vehicleId;
                    break;
                }
            }
        }
        if (resolvedSelectedId > 0) {
            settings.setSelectedVehicleId(resolvedSelectedId);
            settings.setMonitoringVehicleId(resolvedSelectedId);
        }
    }

    @Nullable
    private static String validatePayloadIntegrityAndMedia(BackupExportManager.BackupPayload p,
                                                           Map<String, File> stagedPhotos,
                                                           Map<String, File> stagedReceipts) {
        Set<Long> vehicleIds = new HashSet<>();
        for (VehicleEntity v : p.vehicles) {
            if (v == null || v.vehicleId <= 0 || !vehicleIds.add(v.vehicleId)) {
                return "Invalid backup: duplicate or invalid vehicle ID.";
            }
            if (v.make == null || v.make.trim().isEmpty() || v.model == null || v.model.trim().isEmpty()) {
                return "Invalid backup: vehicle record missing make or model.";
            }
            if (v.photoPath != null && !v.photoPath.trim().isEmpty()) {
                String base = extractSafeMediaBasename(v.photoPath);
                if (base == null || !stagedPhotos.containsKey(base)) {
                    return "Incomplete backup: missing vehicle photo (" + (base != null ? base : v.photoPath) + ").";
                }
            }
        }

        Set<Long> stationIds = new HashSet<>();
        for (PetrolStationEntity s : p.petrolStations) {
            if (s == null || s.stationId <= 0 || !stationIds.add(s.stationId)) {
                return "Invalid backup: duplicate or invalid petrol station ID.";
            }
        }

        Set<Long> adjIds = new HashSet<>();
        for (OdometerAdjustmentEntity adj : p.odometerAdjustments) {
            if (adj == null || adj.adjustmentId <= 0 || !adjIds.add(adj.adjustmentId)) {
                return "Invalid backup: duplicate or invalid odometer adjustment ID.";
            }
            if (!vehicleIds.contains(adj.vehicleId)) {
                return "Invalid backup: odometer adjustment references missing vehicle #" + adj.vehicleId + ".";
            }
        }

        Set<Long> tripIds = new HashSet<>();
        for (TripEntity t : p.trips) {
            if (t == null || t.tripId <= 0 || !tripIds.add(t.tripId)) {
                return "Invalid backup: duplicate or invalid trip ID.";
            }
            if (!vehicleIds.contains(t.vehicleId)) {
                return "Invalid backup: trip #" + t.tripId + " references missing vehicle #" + t.vehicleId + ".";
            }
        }

        Set<Long> sampleIds = new HashSet<>();
        for (LocationSampleEntity s : p.locationSamples) {
            if (s == null || s.sampleId <= 0 || !sampleIds.add(s.sampleId)) {
                return "Invalid backup: duplicate or invalid location sample ID.";
            }
            if (!tripIds.contains(s.tripId)) {
                return "Invalid backup: location sample references missing trip #" + s.tripId + ".";
            }
        }

        Set<Long> receiptIds = new HashSet<>();
        for (ReceiptDataEntity r : p.receiptData) {
            if (r == null || r.receiptId <= 0 || !receiptIds.add(r.receiptId)) {
                return "Invalid backup: duplicate or invalid receipt ID.";
            }
            if (!vehicleIds.contains(r.vehicleId)) {
                return "Invalid backup: receipt #" + r.receiptId + " references missing vehicle #" + r.vehicleId + ".";
            }
            if (r.imagePath != null && !r.imagePath.trim().isEmpty()) {
                String base = extractSafeMediaBasename(r.imagePath);
                if (base == null || !stagedReceipts.containsKey(base)) {
                    return "Incomplete backup: missing receipt image (" + (base != null ? base : r.imagePath) + ").";
                }
            }
        }

        Set<Long> expenseIds = new HashSet<>();
        for (ExpenseEntity e : p.expenses) {
            if (e == null || e.expenseId <= 0 || !expenseIds.add(e.expenseId)) {
                return "Invalid backup: duplicate or invalid expense ID.";
            }
            if (!vehicleIds.contains(e.vehicleId)) {
                return "Invalid backup: expense #" + e.expenseId + " references missing vehicle #" + e.vehicleId + ".";
            }
            if (e.receiptId != null && !receiptIds.contains(e.receiptId)) {
                return "Invalid backup: expense #" + e.expenseId + " references missing receipt #" + e.receiptId + ".";
            }
            if (e.receiptUri != null && !e.receiptUri.trim().isEmpty()) {
                String base = extractSafeMediaBasename(e.receiptUri);
                if (base == null || !stagedReceipts.containsKey(base)) {
                    return "Incomplete backup: missing expense receipt file (" + (base != null ? base : e.receiptUri) + ").";
                }
            }
        }

        boolean vehicleScopedWithoutStations = p.exportScope != null
                && p.exportScope.startsWith("VEHICLE:")
                && p.petrolStations.isEmpty();
        Set<Long> fuelIds = new HashSet<>();
        for (FuelRecordEntity f : p.fuelRecords) {
            if (f == null || f.expenseId <= 0 || !fuelIds.add(f.expenseId)) {
                return "Invalid backup: duplicate or invalid fuel record ID.";
            }
            if (!expenseIds.contains(f.expenseId)) {
                return "Invalid backup: fuel record #" + f.expenseId + " has no matching expense record.";
            }
            if (!vehicleIds.contains(f.vehicleId)) {
                return "Invalid backup: fuel record #" + f.expenseId + " references missing vehicle #" + f.vehicleId + ".";
            }
            if (f.stationId != null && !vehicleScopedWithoutStations && !stationIds.contains(f.stationId)) {
                return "Invalid backup: fuel record #" + f.expenseId + " references missing station #" + f.stationId + ".";
            }
        }

        Set<Long> maintIds = new HashSet<>();
        for (MaintenanceItemEntity m : p.maintenanceItems) {
            if (m == null || m.itemId <= 0 || !maintIds.add(m.itemId)) {
                return "Invalid backup: duplicate or invalid maintenance item ID.";
            }
            if (!vehicleIds.contains(m.vehicleId)) {
                return "Invalid backup: maintenance item #" + m.itemId + " references missing vehicle #" + m.vehicleId + ".";
            }
        }

        Set<Long> serviceIds = new HashSet<>();
        for (ServiceRecordEntity sr : p.serviceRecords) {
            if (sr == null || sr.serviceId <= 0 || !serviceIds.add(sr.serviceId)) {
                return "Invalid backup: duplicate or invalid service record ID.";
            }
            if (!vehicleIds.contains(sr.vehicleId)) {
                return "Invalid backup: service record #" + sr.serviceId + " references missing vehicle #" + sr.vehicleId + ".";
            }
            if (sr.maintenanceItemId != null && !maintIds.contains(sr.maintenanceItemId)) {
                return "Invalid backup: service record #" + sr.serviceId + " references missing maintenance item #" + sr.maintenanceItemId + ".";
            }
            if (sr.expenseId != null && !expenseIds.contains(sr.expenseId)) {
                return "Invalid backup: service record #" + sr.serviceId + " references missing expense #" + sr.expenseId + ".";
            }
        }

        Set<Long> reminderIds = new HashSet<>();
        for (ReminderEntity rem : p.reminders) {
            if (rem == null || rem.reminderId <= 0 || !reminderIds.add(rem.reminderId)) {
                return "Invalid backup: duplicate or invalid reminder ID.";
            }
            if (!vehicleIds.contains(rem.vehicleId)) {
                return "Invalid backup: reminder #" + rem.reminderId + " references missing vehicle #" + rem.vehicleId + ".";
            }
            if (!maintIds.contains(rem.maintenanceItemId)) {
                return "Invalid backup: reminder #" + rem.reminderId + " references missing maintenance item #" + rem.maintenanceItemId + ".";
            }
        }

        Set<Long> sessionIds = new HashSet<>();
        for (DiagnosticSessionEntity ds : p.diagnosticSessions) {
            if (ds == null || ds.sessionId <= 0 || !sessionIds.add(ds.sessionId)) {
                return "Invalid backup: duplicate or invalid diagnostic session ID.";
            }
            if (!vehicleIds.contains(ds.vehicleId)) {
                return "Invalid backup: diagnostic session #" + ds.sessionId + " references missing vehicle #" + ds.vehicleId + ".";
            }
        }
        return null;
    }

    private static void normalizeOptionalLists(BackupExportManager.BackupPayload p) {
        if (p.odometerAdjustments == null) p.odometerAdjustments = new ArrayList<>();
        if (p.locationSamples == null) p.locationSamples = new ArrayList<>();
        if (p.petrolStations == null) p.petrolStations = new ArrayList<>();
        if (p.fuelRecords == null) p.fuelRecords = new ArrayList<>();
        if (p.maintenanceItems == null) p.maintenanceItems = new ArrayList<>();
        if (p.serviceRecords == null) p.serviceRecords = new ArrayList<>();
        if (p.reminders == null) p.reminders = new ArrayList<>();
        if (p.receiptData == null) p.receiptData = new ArrayList<>();
        if (p.diagnosticSessions == null) p.diagnosticSessions = new ArrayList<>();
        if (p.settings == null) p.settings = new HashMap<>();
    }

    private static boolean containsDotDotSegment(String normalizedPath) {
        String[] parts = normalizedPath.split("/");
        for (String part : parts) {
            if ("..".equals(part)) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    private static String extractSafeMediaBasename(String pathOrUri) {
        if (pathOrUri == null) return null;
        String trimmed = pathOrUri.trim();
        if (trimmed.isEmpty()) return null;
        if (trimmed.toLowerCase(Locale.US).startsWith("content://")) {
            return null;
        }
        if (trimmed.startsWith("file://")) {
            trimmed = trimmed.substring(7);
        }
        String unified = trimmed.replace('\\', '/');
        int idx = unified.lastIndexOf('/');
        String name = idx >= 0 ? unified.substring(idx + 1) : unified;
        if (name.isEmpty() || ".".equals(name) || "..".equals(name)) {
            return null;
        }
        return name;
    }

    private static String stripPreviousRestorePrefix(String filename) {
        String result = filename;
        while (result.matches("^restored_[a-fA-F0-9]{8}_.+")) {
            result = result.substring("restored_12345678_".length());
        }
        return result;
    }

    private static void copyFile(File src, File dst) throws IOException {
        try (InputStream in = new BufferedInputStream(new FileInputStream(src));
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192];
            int len;
            while ((len = in.read(buf)) != -1) {
                out.write(buf, 0, len);
            }
            out.flush();
        }
    }

    private static void collectFiles(File dir, List<File> out) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File f : children) {
            if (f.isFile()) out.add(f);
        }
    }

    private static StagedBackup failStaging(File stagingDir, String message) {
        deleteRecursively(stagingDir);
        return StagedBackup.invalid(message);
    }

    private static void deleteRecursively(@Nullable File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
