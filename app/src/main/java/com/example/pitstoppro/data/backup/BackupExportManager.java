package com.example.pitstoppro.data.backup;

import android.content.Context;
import android.net.Uri;

import com.example.pitstoppro.BuildConfig;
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
import com.example.pitstoppro.exception.BackupPersistenceException;
import com.example.pitstoppro.utils.MainThreadHelper;
import com.example.pitstoppro.utils.PitStopLogger;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Manual Storage Access Framework (SAF) local ZIP exporter packaging all Room tables into backup.json
 * alongside vehicle_photos/ and receipts/ media files. Zero network dependencies.
 */
public final class BackupExportManager {
    public static final int BACKUP_SCHEMA_VERSION = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().serializeNulls().create();

    private BackupExportManager() {}

    /** Serializable JSON root payload containing all 12 Room tables and exported app settings. */
    public static final class BackupPayload {
        public int schemaVersion = BACKUP_SCHEMA_VERSION;
        public String appVersion;
        public String exportedAtUtc;
        public String exportScope;
        public Map<String, Object> settings = new LinkedHashMap<>();
        public List<VehicleEntity> vehicles = new ArrayList<>();
        public List<OdometerAdjustmentEntity> odometerAdjustments = new ArrayList<>();
        public List<TripEntity> trips = new ArrayList<>();
        public List<LocationSampleEntity> locationSamples = new ArrayList<>();
        public List<PetrolStationEntity> petrolStations = new ArrayList<>();
        public List<ExpenseEntity> expenses = new ArrayList<>();
        public List<FuelRecordEntity> fuelRecords = new ArrayList<>();
        public List<MaintenanceItemEntity> maintenanceItems = new ArrayList<>();
        public List<ServiceRecordEntity> serviceRecords = new ArrayList<>();
        public List<ReminderEntity> reminders = new ArrayList<>();
        public List<ReceiptDataEntity> receiptData = new ArrayList<>();
        public List<DiagnosticSessionEntity> diagnosticSessions = new ArrayList<>();

        /** Returns the total number of database rows across all 12 entity lists in this payload. */
        public int totalRecordCount() {
            return vehicles.size() + odometerAdjustments.size() + trips.size()
                    + locationSamples.size() + petrolStations.size() + expenses.size()
                    + fuelRecords.size() + maintenanceItems.size() + serviceRecords.size()
                    + reminders.size() + receiptData.size() + diagnosticSessions.size();
        }
    }

    /** Immutable outcome summarizing a completed or failed ZIP backup export. */
    public static final class ExportResult {
        public final boolean success;
        public final int recordCount;
        public final int mediaCount;
        public final String errorMessage;

        /**
         * Creates an export outcome summary.
         *
         * @param success whether the export completed without error
         * @param recordCount total database rows written to {@code backup.json}
         * @param mediaCount total media files packaged into the archive
         * @param errorMessage error description on failure, or {@code null} on success
         */
        public ExportResult(boolean success, int recordCount, int mediaCount, String errorMessage) {
            this.success = success;
            this.recordCount = recordCount;
            this.mediaCount = mediaCount;
            this.errorMessage = errorMessage;
        }
    }

    /**
     * Exports all Room tables, settings, and referenced media files to a ZIP archive at
     * {@code destinationUri} on {@link PitStopDatabase#DB_EXECUTOR}, delivering the result on the
     * main thread.
     *
     * @param context Android context used to access the database and content resolver
     * @param destinationUri SAF destination URI for the output ZIP file
     * @param callback optional callback invoked on the main thread with the {@link ExportResult}
     */
    public static void exportAllDataToZip(Context context, Uri destinationUri, ResultCallback<ExportResult> callback) {
        if (context == null || destinationUri == null) {
            if (callback != null) callback.onResult(new ExportResult(false, 0, 0, "Invalid export destination."));
            return;
        }
        Context appCtx = context.getApplicationContext();
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            ExportResult res;
            try {
                BackupPayload payload = buildFullBackupPayloadSync(appCtx);
                res = writePayloadZip(appCtx, payload, destinationUri);
            } catch (Exception ex) {
                PitStopLogger.error("PitStopBackup", "Full backup export failed", ex);
                res = new ExportResult(false, 0, 0, ex.getMessage() != null ? ex.getMessage() : "Export failed");
            }
            ExportResult finalRes = res;
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(finalRes));
        });
    }

    /**
     * Exports data and referenced media files for a single vehicle to a ZIP archive at
     * {@code destinationUri} on {@link PitStopDatabase#DB_EXECUTOR}, delivering the result on the
     * main thread.
     *
     * @param context Android context used to access the database and content resolver
     * @param vehicleId positive identifier of the vehicle to export
     * @param destinationUri SAF destination URI for the output ZIP file
     * @param callback optional callback invoked on the main thread with the {@link ExportResult}
     */
    public static void exportVehicleToZip(Context context, long vehicleId, Uri destinationUri, ResultCallback<ExportResult> callback) {
        if (context == null || destinationUri == null || vehicleId <= 0) {
            if (callback != null) callback.onResult(new ExportResult(false, 0, 0, "Invalid vehicle export request."));
            return;
        }
        Context appCtx = context.getApplicationContext();
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            ExportResult res;
            try {
                BackupPayload payload = buildVehicleBackupPayloadSync(appCtx, vehicleId);
                res = writePayloadZip(appCtx, payload, destinationUri);
            } catch (Exception ex) {
                PitStopLogger.error("PitStopBackup", "Vehicle backup export failed for vehicleId=" + vehicleId, ex);
                res = new ExportResult(false, 0, 0, ex.getMessage() != null ? ex.getMessage() : "Vehicle export failed");
            }
            ExportResult finalRes = res;
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(finalRes));
        });
    }

    /**
     * Synchronously reads all 12 Room tables (including archived vehicles) and current settings
     * into a {@link BackupPayload} with {@code exportScope = "FULL"}.
     *
     * @param context Android context used to initialize repositories and database access
     * @return populated full backup payload
     */
    public static BackupPayload buildFullBackupPayloadSync(Context context) {
        RepositoryProvider.init(context);
        RepositoryProvider rp = RepositoryProvider.get();
        PitStopDatabase db = rp.getDatabase();

        BackupPayload p = new BackupPayload();
        p.schemaVersion = BACKUP_SCHEMA_VERSION;
        p.appVersion = BuildConfig.VERSION_NAME;
        p.exportedAtUtc = Instant.now().toString();
        p.exportScope = "FULL";
        p.settings = snapshotSettings(rp.getSettings());

        p.vehicles = nonNull(db.vehicleDao().getAllVehiclesIncludingArchivedSync());
        p.odometerAdjustments = nonNull(db.vehicleDao().getAllAdjustmentsSync());
        p.trips = nonNull(db.tripDao().getAllTripsSync());
        p.locationSamples = nonNull(db.tripDao().getAllSamplesSync());
        p.petrolStations = nonNull(db.petrolStationDao().getAllStationsSync());
        p.expenses = nonNull(db.expenseDao().getAllExpensesSync());
        p.fuelRecords = nonNull(db.fuelDao().getAllFuelRecordsSync());
        p.maintenanceItems = nonNull(db.maintenanceDao().getAllItemsSync());
        p.serviceRecords = nonNull(db.maintenanceDao().getAllServiceRecordsSync());
        p.reminders = nonNull(db.maintenanceDao().getAllRemindersSync());
        p.receiptData = nonNull(db.receiptDao().getAllReceiptsSync());
        p.diagnosticSessions = nonNull(db.diagnosticSessionDao().getAllSessionsSync());
        return p;
    }

    /**
     * Synchronously reads database records scoped to {@code vehicleId} (including archived lookup)
     * and current settings into a {@link BackupPayload} with {@code exportScope = "VEHICLE:<id>"}.
     *
     * @param context Android context used to initialize repositories and database access
     * @param vehicleId identifier of the vehicle to snapshot
     * @return populated vehicle-scoped backup payload
     */
    public static BackupPayload buildVehicleBackupPayloadSync(Context context, long vehicleId) {
        RepositoryProvider.init(context);
        RepositoryProvider rp = RepositoryProvider.get();
        PitStopDatabase db = rp.getDatabase();

        BackupPayload p = new BackupPayload();
        p.schemaVersion = BACKUP_SCHEMA_VERSION;
        p.appVersion = BuildConfig.VERSION_NAME;
        p.exportedAtUtc = Instant.now().toString();
        p.exportScope = "VEHICLE:" + vehicleId;
        p.settings = snapshotSettings(rp.getSettings());

        VehicleEntity v = db.vehicleDao().getVehicleByIdIncludingArchivedSync(vehicleId);
        if (v != null) {
            p.vehicles.add(v);
        }
        p.odometerAdjustments = nonNull(db.vehicleDao().getAdjustmentsForVehicleSync(vehicleId));
        p.trips = nonNull(db.tripDao().getTripsForVehicleSync(vehicleId));
        for (TripEntity t : p.trips) {
            p.locationSamples.addAll(nonNull(db.tripDao().getAllSamplesForTripSync(t.tripId)));
        }
        p.expenses = nonNull(db.expenseDao().getExpensesForVehicleSync(vehicleId));
        for (ExpenseEntity exp : p.expenses) {
            FuelRecordEntity fr = db.fuelDao().getFuelByExpenseIdSync(exp.expenseId);
            if (fr != null) {
                p.fuelRecords.add(fr);
            }
        }
        p.maintenanceItems = nonNull(db.maintenanceDao().getItemsForVehicleSync(vehicleId));
        p.serviceRecords = nonNull(db.maintenanceDao().getServiceHistoryForVehicleSync(vehicleId));
        p.reminders = nonNull(db.maintenanceDao().getRemindersForVehicleSync(vehicleId));
        p.receiptData = nonNull(db.receiptDao().getReceiptsForVehicleSync(vehicleId));
        p.diagnosticSessions = nonNull(db.diagnosticSessionDao().getSessionsForVehicleSync(vehicleId));
        return p;
    }

    /**
     * Serializes a backup payload to pretty-printed JSON with nulls preserved.
     *
     * @param payload backup payload to serialize
     * @return JSON representation produced by Gson
     */
    public static String serializePayload(BackupPayload payload) {
        return GSON.toJson(payload);
    }

    /**
     * Serializes a backup payload to JSON while enforcing non-null preconditions.
     *
     * @throws BackupPersistenceException if {@code payload} is null or serialization fails.
     */
    public static String serializePayloadOrThrow(BackupPayload payload) {
        if (payload == null) {
            throw new BackupPersistenceException(
                    BackupPersistenceException.Phase.EXPORT, false, "Backup payload must not be null.");
        }
        try {
            return GSON.toJson(payload);
        } catch (RuntimeException ex) {
            throw new BackupPersistenceException(
                    BackupPersistenceException.Phase.EXPORT, false,
                    "Failed to serialize backup payload to JSON.", ex);
        }
    }

    /**
     * Parses and validates backup JSON metadata.
     *
     * @throws BackupPersistenceException with {@link BackupPersistenceException.Phase#STAGE_VALIDATION}
     *         if the JSON is blank, syntactically invalid, or missing required fields.
     */
    public static BackupPayload parseBackupJsonOrThrow(String json) {
        if (json == null || json.trim().isEmpty()) {
            throw new BackupPersistenceException(
                    BackupPersistenceException.Phase.STAGE_VALIDATION, false, "Backup JSON is empty.");
        }
        final BackupPayload parsed;
        try {
            parsed = GSON.fromJson(json, BackupPayload.class);
        } catch (JsonSyntaxException ex) {
            throw new BackupPersistenceException(
                    BackupPersistenceException.Phase.STAGE_VALIDATION, false,
                    "Malformed backup JSON syntax.", ex);
        }
        if (parsed == null) {
            throw new BackupPersistenceException(
                    BackupPersistenceException.Phase.STAGE_VALIDATION, false, "Backup JSON parsed to null.");
        }
        if (parsed.schemaVersion < 1) {
            throw new BackupPersistenceException(
                    BackupPersistenceException.Phase.STAGE_VALIDATION, false,
                    "Unsupported backup schema version: " + parsed.schemaVersion);
        }
        if (parsed.exportedAtUtc == null || parsed.exportedAtUtc.trim().isEmpty()) {
            throw new BackupPersistenceException(
                    BackupPersistenceException.Phase.STAGE_VALIDATION, false,
                    "Backup JSON is missing exportedAtUtc.");
        }
        if (parsed.vehicles == null || parsed.expenses == null || parsed.trips == null) {
            throw new BackupPersistenceException(
                    BackupPersistenceException.Phase.STAGE_VALIDATION, false,
                    "Backup JSON is missing required core collections.");
        }
        return parsed;
    }

    /**
     * Validates backup JSON by delegating to {@link #parseBackupJsonOrThrow(String)} and catching
     * validation failures.
     *
     * @param json raw backup JSON text
     * @return {@code true} if the JSON parses and satisfies required metadata checks
     */
    public static boolean validateBackupJson(String json) {
        try {
            parseBackupJsonOrThrow(json);
            return true;
        } catch (BackupPersistenceException ex) {
            PitStopLogger.warn("PitStopBackup", "Backup JSON validation rejected: " + ex.getMessage(), ex);
            return false;
        }
    }

    /**
     * Deserializes raw backup JSON into a {@link BackupPayload} without extra metadata validation.
     *
     * @param json raw backup JSON text
     * @return parsed {@link BackupPayload}, or {@code null} if {@code json} is empty
     */
    public static BackupPayload parseBackupJson(String json) {
        return GSON.fromJson(json, BackupPayload.class);
    }

    private static ExportResult writePayloadZip(Context appCtx, BackupPayload payload, Uri destinationUri) throws IOException {
        try (OutputStream rawOut = appCtx.getContentResolver().openOutputStream(destinationUri)) {
            if (rawOut == null) {
                return new ExportResult(false, 0, 0, "Unable to open SAF output stream.");
            }
            return writePayloadToZipStream(payload, rawOut);
        }
    }

    /** Writes backup.json and referenced vehicle/receipt images to the provided ZIP output stream. */
    public static ExportResult writePayloadToZipStream(BackupPayload payload, OutputStream rawOut) throws IOException {
        if (payload == null || rawOut == null) {
            PitStopLogger.warn("PitStopBackup", "Skipping backup ZIP export due to null payload or output stream");
            return new ExportResult(false, 0, 0, "Invalid backup payload or output stream.");
        }
        String json = serializePayloadOrThrow(payload);
        int mediaCount = 0;
        try (ZipOutputStream zos = new ZipOutputStream(rawOut)) {
            ZipEntry jsonEntry = new ZipEntry("backup.json");
            zos.putNextEntry(jsonEntry);
            zos.write(json.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            Set<String> writtenEntries = new HashSet<>();
            for (VehicleEntity v : payload.vehicles) {
                if (writeMediaFile(zos, v.photoPath, "vehicle_photos", writtenEntries)) {
                    mediaCount++;
                }
            }
            for (ReceiptDataEntity r : payload.receiptData) {
                if (writeMediaFile(zos, r.imagePath, "receipts", writtenEntries)) {
                    mediaCount++;
                }
            }
            for (ExpenseEntity e : payload.expenses) {
                if (writeMediaFile(zos, e.receiptUri, "receipts", writtenEntries)) {
                    mediaCount++;
                }
            }
            zos.finish();
        }
        return new ExportResult(true, payload.totalRecordCount(), mediaCount, null);
    }

    private static boolean writeMediaFile(ZipOutputStream zos, String pathOrUri, String folderName,
                                          Set<String> writtenEntries) throws IOException {
        if (pathOrUri == null || pathOrUri.trim().isEmpty()) return false;
        String cleanPath = pathOrUri.startsWith("file://") ? pathOrUri.substring(7) : pathOrUri;
        File file = new File(cleanPath);
        if (!file.exists() || !file.isFile() || !file.canRead()) return false;

        String entryName = folderName + "/" + file.getName();
        if (!writtenEntries.add(entryName)) return false;

        zos.putNextEntry(new ZipEntry(entryName));
        byte[] buf = new byte[8192];
        try (BufferedInputStream bis = new BufferedInputStream(new FileInputStream(file))) {
            int read;
            while ((read = bis.read(buf)) != -1) {
                zos.write(buf, 0, read);
            }
        }
        zos.closeEntry();
        return true;
    }

    private static Map<String, Object> snapshotSettings(SettingsRepository s) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("selectedVehicleId", s.getSelectedVehicleId());
        map.put("autoTripTracking", s.isAutoTripTracking());
        map.put("maintenanceAlerts", s.isMaintenanceAlerts());
        map.put("petrolStationPrompts", s.isPetrolStationPrompts());
        map.put("currencyUnit", s.getCurrencyUnit());
        map.put("distanceUnit", s.getDistanceUnit());
        map.put("fuelVolumeUnit", s.getFuelVolumeUnit());
        map.put("economyUnit", s.getEconomyUnit());
        return map;
    }

    private static <T> List<T> nonNull(List<T> list) {
        return list != null ? list : Collections.emptyList();
    }
}
