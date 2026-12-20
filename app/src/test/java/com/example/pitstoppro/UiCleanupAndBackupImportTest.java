package com.example.pitstoppro;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;

import com.example.pitstoppro.boundary.SettingsActivity;
import com.example.pitstoppro.data.backup.BackupExportManager;
import com.example.pitstoppro.data.backup.BackupImportManager;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.local.entity.DiagnosticSessionEntity;
import com.example.pitstoppro.data.local.entity.ExpenseEntity;
import com.example.pitstoppro.data.local.entity.LocationSampleEntity;
import com.example.pitstoppro.data.local.entity.OdometerAdjustmentEntity;
import com.example.pitstoppro.data.local.entity.PetrolStationEntity;
import com.example.pitstoppro.data.local.entity.ReceiptDataEntity;
import com.example.pitstoppro.data.local.entity.ReminderEntity;
import com.example.pitstoppro.data.local.entity.ServiceRecordEntity;
import com.example.pitstoppro.data.local.entity.TripEntity;
import com.example.pitstoppro.data.local.entity.VehicleEntity;
import com.example.pitstoppro.data.repository.ExpenseRepository;
import com.example.pitstoppro.data.repository.FuelRepository;
import com.example.pitstoppro.data.repository.MaintenanceRepository;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.SettingsRepository;
import com.example.pitstoppro.data.repository.TripRepository;
import com.example.pitstoppro.data.repository.VehicleRepository;
import com.example.pitstoppro.entity.ActivityFeedItem;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.entity.TripStatus;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.ImageLoadUtils;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Tests covering:
 * - Home Recent Activities "GPS tracking" label for auto-GPS trips (while preserving manual & profile labels)
 * - Removal of requested Trip Settings and Settings informational/warning sections
 * - Defensive ZIP Backup Import/Restore across all 12 Room tables, media files, validation errors,
 *   transaction rollback, non-duplication replacement, and persistence across app restart.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class UiCleanupAndBackupImportTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private Application appContext;
    private PitStopDatabase db;
    private VehicleRepository vehicleRepo;
    private TripRepository tripRepo;
    private FuelRepository fuelRepo;
    private ExpenseRepository expenseRepo;
    private MaintenanceRepository maintRepo;
    private SettingsRepository settingsRepo;

    @Before
    public void setUp() throws Exception {
        appContext = ApplicationProvider.getApplicationContext();
        RepositoryProvider.init(appContext);
        RepositoryProvider rp = RepositoryProvider.get();
        db = rp.getDatabase();
        vehicleRepo = rp.getVehicles();
        tripRepo = rp.getTrips();
        fuelRepo = rp.getFuel();
        expenseRepo = rp.getExpenses();
        maintRepo = rp.getMaintenance();
        settingsRepo = rp.getSettings();

        runOnDbThread(() -> {
            db.wipeAllUserData();
            settingsRepo.clearAll();
            ImageLoadUtils.clearAllPermanentMedia(appContext);
            return null;
        });
    }

    @After
    public void tearDown() throws Exception {
        flushAsync();
        runOnDbThread(() -> {
            ImageLoadUtils.clearAllPermanentMedia(appContext);
            RepositoryProvider.resetForTesting();
            return null;
        });
    }

    private <T> T runOnDbThread(Callable<T> task) throws Exception {
        return PitStopDatabase.DB_EXECUTOR.submit(task).get(10, TimeUnit.SECONDS);
    }

    private void flushAsync() throws Exception {
        PitStopDatabase.DB_EXECUTOR.submit(() -> null).get(10, TimeUnit.SECONDS);
        ShadowLooper.idleMainLooper();
        PitStopDatabase.DB_EXECUTOR.submit(() -> null).get(10, TimeUnit.SECONDS);
        ShadowLooper.idleMainLooper();
    }

    // -------------------------------------------------------------------------
    // UI CLEANUP TESTS
    // -------------------------------------------------------------------------

    @Test
    public void homeRecentActivities_showsGpsTrackingForAutoTripAndKeepsManualAndProfileLabels() throws Exception {
        Vehicle civic = runOnDbThread(() -> {
            Vehicle v = vehicleRepo.registerVehicleSync(
                    "Honda", "Civic", 2023, "Petrol", "LEA-100", "1500cc", "Sedan", 25000.0, null);

            TripEntity autoTrip = new TripEntity();
            autoTrip.vehicleId = v.getVehicleId();
            autoTrip.startedAt = 10_000L;
            autoTrip.endedAt = 20_000L;
            autoTrip.distanceKm = 8.4;
            autoTrip.status = TripStatus.COMPLETED;
            autoTrip.trackingSource = TripRepository.SOURCE_AUTO_GPS;
            autoTrip.startLocationLabel = "Gulberg III";
            autoTrip.endLocationLabel = "DHA Phase 5";
            autoTrip.beforeOdometerKm = 25000.0;
            autoTrip.afterOdometerKm = 25008.4;
            autoTrip.odometerApplied = true;
            db.tripDao().insertTrip(autoTrip);

            TripEntity manualTrip = new TripEntity();
            manualTrip.vehicleId = v.getVehicleId();
            manualTrip.startedAt = 5_000L;
            manualTrip.endedAt = 8_000L;
            manualTrip.distanceKm = 4.2;
            manualTrip.status = TripStatus.COMPLETED;
            manualTrip.trackingSource = TripRepository.SOURCE_MANUAL_GPS;
            manualTrip.startLocationLabel = "Home";
            manualTrip.endLocationLabel = "Office";
            manualTrip.beforeOdometerKm = 24995.8;
            manualTrip.afterOdometerKm = 25000.0;
            manualTrip.odometerApplied = true;
            db.tripDao().insertTrip(manualTrip);
            return v;
        });

        runOnDbThread(() -> {
            List<ActivityFeedItem> homeFeed = vehicleRepo.getRecentActivitySync(civic.getVehicleId(), true);
            assertEquals(2, homeFeed.size());
            assertEquals("GPS tracking", homeFeed.get(0).getTitle());
            assertTrue(homeFeed.get(0).getSubtitle().contains("8.4 km"));
            assertEquals("Home → Office", homeFeed.get(1).getTitle());

            // Non-Home consumers (VehicleProfileActivity) retain full route label
            List<ActivityFeedItem> profileFeed = vehicleRepo.getRecentActivitySync(civic.getVehicleId(), false);
            assertEquals("Gulberg III → DHA Phase 5", profileFeed.get(0).getTitle());
            assertEquals("Home → Office", profileFeed.get(1).getTitle());
            return null;
        });

        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity activity = controller.get();
            flushAsync();
            flushAsync();

            RecyclerView rv = activity.findViewById(R.id.rvRecentActivity);
            assertEquals(View.VISIBLE, rv.getVisibility());
            rv.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.AT_MOST));
            rv.layout(0, 0, 1080, 1200);
            TextView firstTitle = rv.findViewHolderForAdapterPosition(0).itemView.findViewById(R.id.tvActivityTitle);
            assertEquals("GPS tracking", firstTitle.getText().toString());
        }
    }

    @Test
    public void tripsAndSettingsUi_removedUnnecessaryInfoSectionsAndAddedImportBackupCard() throws Exception {
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity main = controller.get();
            main.navigateToTab(Constants.TAB_TRIPS, -1);
            flushAsync();
            View tripsRoot = main.findViewById(R.id.fragment_container);
            assertFalse(collectAllVisibleText(tripsRoot).contains("breadcrumbs locally"));
            assertTrue(tripsRoot.findViewById(R.id.tvLiveDistance) != null);
        }

        // Enable auto tracking with no permissions -> yellow status warning still must NOT appear
        settingsRepo.setAutoTripTracking(true);
        try (ActivityController<SettingsActivity> controller = Robolectric.buildActivity(SettingsActivity.class).setup()) {
            SettingsActivity settings = controller.get();
            flushAsync();

            View root = settings.findViewById(R.id.settingsRoot);
            String allText = collectAllVisibleText(root);
            assertFalse(allText.contains("auto detection starts only while the app is open"));
            assertFalse(allText.contains("battery optimization"));
            assertFalse(allText.contains("never conceals active gps tracking"));
            assertFalse(allText.contains("measure trip kilometres and detect stationary"));

            View exportRow = settings.findViewById(R.id.rowExportBackup);
            View importRow = settings.findViewById(R.id.rowImportBackup);
            assertNotNull(exportRow);
            assertNotNull(importRow);
            assertEquals(View.VISIBLE, importRow.getVisibility());
            assertTrue(importRow.hasOnClickListeners());
        }
    }

    // -------------------------------------------------------------------------
    // BACKUP IMPORT & RESTORE TESTS (Cases 1–12)
    // -------------------------------------------------------------------------

    @Test
    public void backupImport_1_to_5_and_11_12_fullRoundTripRestoresAllTablesMediaAndSurvivesRestart() throws Exception {
        byte[] exportedZip = runOnDbThread(() -> {
            // Prepare permanent media files matching real app exports
            File vehDir = ImageLoadUtils.getVehiclePhotosDir(appContext);
            File srcPhoto = new File(vehDir, "veh_test_civic.jpg");
            Files.write(srcPhoto.toPath(), new byte[]{10, 20, 30, 40});

            File rcptDir = ImageLoadUtils.getReceiptsDir(appContext);
            File srcReceipt = new File(rcptDir, "rcpt_test_pso.jpg");
            Files.write(srcReceipt.toPath(), new byte[]{50, 60, 70, 80});

            Vehicle activeVeh = vehicleRepo.registerVehicleSync(
                    "Honda", "Civic", 2023, "Petrol", "LEA-555", "1500cc", "Sedan", 40_000.0, srcPhoto.getAbsolutePath());
            Vehicle archivedVeh = vehicleRepo.registerVehicleSync(
                    "Suzuki", "Alto", 2020, "Petrol", "LHR-111", "660cc", "Hatchback", 18_000.0, null);
            vehicleRepo.archiveVehicleSync(archivedVeh.getVehicleId());
            vehicleRepo.selectActiveVehicleSync(activeVeh.getVehicleId());

            PetrolStationEntity st = new PetrolStationEntity();
            st.placeId = "osm_node_9001";
            st.name = "PSO Liberty";
            st.latitude = 31.5123;
            st.longitude = 74.3456;
            st.address = "Gulberg III";
            long stationId = db.petrolStationDao().upsertStation(st);

            OdometerAdjustmentEntity adj = new OdometerAdjustmentEntity();
            adj.vehicleId = activeVeh.getVehicleId();
            adj.previousOdometerKm = 39_900.0;
            adj.newOdometerKm = 40_000.0;
            adj.reason = "Cluster check";
            adj.recordedAt = 100_000L;
            db.vehicleDao().insertOdometerAdjustment(adj);

            TripEntity trip = new TripEntity();
            trip.vehicleId = activeVeh.getVehicleId();
            trip.startedAt = 200_000L;
            trip.endedAt = 260_000L;
            trip.distanceKm = 15.5;
            trip.status = TripStatus.COMPLETED;
            trip.trackingSource = TripRepository.SOURCE_AUTO_GPS;
            trip.startLocationLabel = "Gulberg";
            trip.endLocationLabel = "DHA";
            trip.beforeOdometerKm = 40_000.0;
            trip.afterOdometerKm = 40_015.5;
            trip.odometerApplied = true;
            long tripId = db.tripDao().insertTrip(trip);

            LocationSampleEntity s1 = new LocationSampleEntity();
            s1.tripId = tripId;
            s1.latitude = 31.51;
            s1.longitude = 74.34;
            s1.speedKmh = 35.0;
            s1.accuracyM = 6f;
            s1.recordedAt = 205_000L;
            s1.accepted = true;
            db.tripDao().insertSample(s1);

            ReceiptDataEntity rcpt = new ReceiptDataEntity();
            rcpt.vehicleId = activeVeh.getVehicleId();
            rcpt.imagePath = srcReceipt.getAbsolutePath();
            rcpt.extractedText = "PSO PKR 6260";
            rcpt.merchantText = "PSO Liberty";
            rcpt.amountText = "6260";
            rcpt.reviewStatus = "CONFIRMED";
            rcpt.createdAt = 300_000L;
            long rcptId = db.receiptDao().insertReceipt(rcpt);

            FuelRecord fuel = fuelRepo.saveFuelEntrySync(
                    activeVeh.getVehicleId(), 6260.0, 313.0, 20.0, 40_015.5, true,
                    "Petrol", "PSO Liberty", "8 Dec 2026", stationId, rcptId, srcReceipt.getAbsolutePath());
            assertNotNull(fuel);

            expenseRepo.addGeneralExpenseSync(
                    activeVeh.getVehicleId(), "Other", "Car Wash", 700.0, "8 Dec 2026", null, null);

            MaintenanceItem oil = maintRepo.createItemSync(
                    activeVeh.getVehicleId(), "Engine Oil", 5000.0, 500.0, 38_000.0, null, null);
            ServiceRecordEntity sr = new ServiceRecordEntity();
            sr.vehicleId = activeVeh.getVehicleId();
            sr.maintenanceItemId = oil.getItemId();
            sr.odometerKm = 38_000.0;
            sr.serviceType = "Engine Oil";
            sr.workshopName = "Honda Point";
            sr.notes = "0W-20";
            sr.amountPkr = new BigDecimal("9500.00");
            sr.dateLabel = "1 Nov 2026";
            sr.servicedAt = 50_000L;
            db.maintenanceDao().insertServiceRecord(sr);

            ReminderEntity rem = new ReminderEntity();
            rem.vehicleId = activeVeh.getVehicleId();
            rem.maintenanceItemId = oil.getItemId();
            rem.title = "Engine Oil Due";
            rem.message = "Due soon";
            rem.triggerOdometerKm = 42_500.0;
            rem.status = "PENDING";
            rem.createdAt = 400_000L;
            db.maintenanceDao().insertReminder(rem);

            DiagnosticSessionEntity ds = new DiagnosticSessionEntity();
            ds.vehicleId = activeVeh.getVehicleId();
            ds.question = "Idle rough";
            ds.vehicleContextSnapshot = "Honda Civic";
            ds.response = "Check spark plugs";
            ds.urgencyLabel = "Low";
            ds.possibleCauses = Arrays.asList("Spark plugs", "Air filter");
            ds.basicInspection = "Inspect idle RPM";
            ds.safetyWarning = "Informational guidance only.";
            ds.providerName = "cohere";
            ds.status = "COMPLETED";
            ds.createdAt = 500_000L;
            db.diagnosticSessionDao().insertSession(ds);

            settingsRepo.setCurrencyUnit("PKR");
            settingsRepo.setDistanceUnit("km");
            settingsRepo.setAutoTripTracking(true);

            BackupExportManager.BackupPayload fullPayload = BackupExportManager.buildFullBackupPayloadSync(appContext);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            BackupExportManager.ExportResult res = BackupExportManager.writePayloadToZipStream(fullPayload, baos);
            assertTrue(res.success);
            assertEquals(2, res.mediaCount);
            return baos.toByteArray();
        });

        // Replace local state with completely different "post-loss / new vehicle" dataset to verify full non-duplicating replace
        runOnDbThread(() -> {
            db.wipeAllUserData();
            settingsRepo.clearAll();
            ImageLoadUtils.clearAllPermanentMedia(appContext);
            vehicleRepo.registerVehicleSync(
                    "Kia", "Sportage", 2024, "Petrol", "NEW-999", "2000cc", "SUV", 500.0, null);
            return null;
        });

        BackupImportManager.StagedBackup staged = runOnDbThread(() ->
                BackupImportManager.inspectAndStageZipFromStreamSync(appContext, new ByteArrayInputStream(exportedZip)));
        assertTrue(staged.errorMessage, staged.valid);
        assertEquals(2, staged.mediaCount);

        BackupImportManager.RestoreResult restored = runOnDbThread(() ->
                BackupImportManager.restoreStagedBackupSync(appContext, staged));
        assertTrue(restored.errorMessage, restored.success);
        assertEquals(2, restored.restoredMediaCount);

        // Verify ALL tables restored cleanly without keeping the pre-restore Kia Sportage (no duplicate/merge)
        runOnDbThread(() -> {
            assertEquals(2, db.vehicleDao().getAllVehiclesIncludingArchivedSync().size());
            assertEquals(1, db.vehicleDao().getActiveGarageVehiclesSync().size());
            VehicleEntity activeRestored = db.vehicleDao().getActiveVehicleSync();
            assertEquals("Civic", activeRestored.model);
            assertNotNull(activeRestored.photoPath);
            assertTrue(new File(activeRestored.photoPath).exists());
            assertNotEquals("Sportage", activeRestored.model);

            assertEquals(1, db.vehicleDao().getArchivedVehiclesSync().size());
            assertEquals(1, db.petrolStationDao().getAllStationsSync().size());
            assertEquals(1, db.vehicleDao().getAllAdjustmentsSync().size());
            assertEquals(1, db.tripDao().getAllTripsSync().size());
            assertEquals(1, db.tripDao().getAllSamplesSync().size());
            assertEquals(1, db.fuelDao().getAllFuelRecordsSync().size());
            assertEquals(2, db.expenseDao().getAllExpensesSync().size());
            assertEquals(1, db.maintenanceDao().getAllItemsSync().size());
            assertEquals(1, db.maintenanceDao().getAllServiceRecordsSync().size());
            assertEquals(1, db.maintenanceDao().getAllRemindersSync().size());
            assertEquals(1, db.receiptDao().getAllReceiptsSync().size());
            ReceiptDataEntity r = db.receiptDao().getAllReceiptsSync().get(0);
            assertTrue(new File(r.imagePath).exists());
            assertEquals(1, db.diagnosticSessionDao().getAllSessionsSync().size());
            assertTrue(settingsRepo.isAutoTripTracking());
            return null;
        });

        // 12. Simulate full app close & restart (reset Room & RepositoryProvider singletons, re-init)
        runOnDbThread(() -> {
            RepositoryProvider.resetForTesting();
            RepositoryProvider.init(appContext);
            db = RepositoryProvider.get().getDatabase();
            assertEquals("Civic", db.vehicleDao().getActiveVehicleSync().model);
            assertEquals(1, db.tripDao().getAllTripsSync().size());
            assertEquals(1, db.fuelDao().getAllFuelRecordsSync().size());
            assertEquals(2, db.expenseDao().getAllExpensesSync().size());
            return null;
        });
    }

    @Test
    public void backupImport_6_7_8_9_rejectsCorruptMissingJsonUnsupportedVersionTraversalAndBrokenRefsWithoutTouchingDb() throws Exception {
        Vehicle sentinel = runOnDbThread(() -> vehicleRepo.registerVehicleSync(
                "Toyota", "Yaris", 2022, "Petrol", "KEEP-1", "1300cc", "Sedan", 12_000.0, null));

        // 6. Corrupted / non-ZIP bytes
        BackupImportManager.StagedBackup corrupt = runOnDbThread(() ->
                BackupImportManager.inspectAndStageZipFromStreamSync(
                        appContext, new ByteArrayInputStream("NOT_A_ZIP_FILE_12345".getBytes(StandardCharsets.UTF_8))));
        assertFalse(corrupt.valid);

        // 7. Valid ZIP missing backup.json
        byte[] missingJsonZip = buildCustomZip("vehicle_photos/only.jpg", new byte[]{1, 2});
        BackupImportManager.StagedBackup noJson = runOnDbThread(() ->
                BackupImportManager.inspectAndStageZipFromStreamSync(appContext, new ByteArrayInputStream(missingJsonZip)));
        assertFalse(noJson.valid);
        assertTrue(noJson.errorMessage.toLowerCase().contains("backup.json"));

        // 8a. Unsupported schema version
        BackupExportManager.BackupPayload v99 = new BackupExportManager.BackupPayload();
        v99.schemaVersion = 99;
        v99.exportedAtUtc = "2026-12-08T00:00:00Z";
        byte[] badVerZip = buildCustomZip("backup.json", BackupExportManager.serializePayload(v99).getBytes(StandardCharsets.UTF_8));
        BackupImportManager.StagedBackup unsupported = runOnDbThread(() ->
                BackupImportManager.inspectAndStageZipFromStreamSync(appContext, new ByteArrayInputStream(badVerZip)));
        assertFalse(unsupported.valid);
        assertTrue(unsupported.errorMessage.toLowerCase().contains("version"));

        // 8b. ZIP path traversal attempt
        byte[] traversalZip = buildCustomZip("../evil.txt", "oops".getBytes(StandardCharsets.UTF_8));
        BackupImportManager.StagedBackup traversal = runOnDbThread(() ->
                BackupImportManager.inspectAndStageZipFromStreamSync(appContext, new ByteArrayInputStream(traversalZip)));
        assertFalse(traversal.valid);

        // 9. Missing referenced media / broken FK
        BackupExportManager.BackupPayload missingMediaPayload = new BackupExportManager.BackupPayload();
        missingMediaPayload.schemaVersion = 1;
        missingMediaPayload.exportedAtUtc = "2026-12-08T00:00:00Z";
        VehicleEntity v = new VehicleEntity();
        v.vehicleId = 55L;
        v.make = "Honda";
        v.model = "City";
        v.photoPath = "/missing/veh_city.jpg";
        missingMediaPayload.vehicles.add(v);
        byte[] incompleteZip = buildCustomZip("backup.json",
                BackupExportManager.serializePayload(missingMediaPayload).getBytes(StandardCharsets.UTF_8));
        BackupImportManager.StagedBackup incomplete = runOnDbThread(() ->
                BackupImportManager.inspectAndStageZipFromStreamSync(appContext, new ByteArrayInputStream(incompleteZip)));
        assertFalse(incomplete.valid);
        assertTrue(incomplete.errorMessage.toLowerCase().contains("missing vehicle photo"));

        // Existing DB preserved completely across all failed validations!
        runOnDbThread(() -> {
            assertEquals(1, db.vehicleDao().getAllVehiclesIncludingArchivedSync().size());
            assertEquals(sentinel.getVehicleId(), db.vehicleDao().getActiveVehicleSync().vehicleId);
            return null;
        });
    }

    @Test
    public void backupImport_10_transactionFailurePreservesPreviousDatabaseAndCleansStagedMedia() throws Exception {
        // Current live DB has Toyota Corolla + photo
        File curPhoto = tempFolder.newFile("cur_corolla.jpg");
        Files.write(curPhoto.toPath(), new byte[]{7, 7, 7});
        runOnDbThread(() -> vehicleRepo.registerVehicleSync(
                "Toyota", "Corolla", 2021, "Petrol", "LIVE-77", "1800cc", "Sedan", 33_000.0, curPhoto.getAbsolutePath()));

        // Valid backup contains Suzuki Swift + new photo
        File bakPhoto = tempFolder.newFile("bak_swift.jpg");
        Files.write(bakPhoto.toPath(), new byte[]{9, 9, 9});
        BackupExportManager.BackupPayload incoming = new BackupExportManager.BackupPayload();
        incoming.schemaVersion = 1;
        incoming.appVersion = "1.0";
        incoming.exportedAtUtc = "2026-12-08T00:00:00Z";
        VehicleEntity swift = new VehicleEntity();
        swift.vehicleId = 88L;
        swift.make = "Suzuki";
        swift.model = "Swift";
        swift.modelYear = 2023;
        swift.fuelType = "Petrol";
        swift.photoPath = bakPhoto.getAbsolutePath();
        swift.active = true;
        incoming.vehicles.add(swift);

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        BackupExportManager.writePayloadToZipStream(incoming, baos);

        BackupImportManager.StagedBackup staged = runOnDbThread(() ->
                BackupImportManager.inspectAndStageZipFromStreamSync(appContext, new ByteArrayInputStream(baos.toByteArray())));
        assertTrue(staged.valid);

        int existingPhotoCount = ImageLoadUtils.getVehiclePhotosDir(appContext).listFiles().length;

        BackupImportManager.RestoreResult failed = runOnDbThread(() ->
                BackupImportManager.restoreStagedBackupInternal(appContext, staged, () -> {
                    throw new RuntimeException("Simulated mid-transaction crash");
                }));
        assertFalse(failed.success);

        // Previous database & permanent media preserved; no stray restored media left behind
        runOnDbThread(() -> {
            assertEquals(1, db.vehicleDao().getAllVehiclesIncludingArchivedSync().size());
            assertEquals("Corolla", db.vehicleDao().getActiveVehicleSync().model);
            assertEquals(existingPhotoCount, ImageLoadUtils.getVehiclePhotosDir(appContext).listFiles().length);
            return null;
        });
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static byte[] buildCustomZip(String entryName, byte[] data) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            zos.putNextEntry(new ZipEntry(entryName));
            zos.write(data);
            zos.closeEntry();
        }
        return baos.toByteArray();
    }

    private static String collectAllVisibleText(View root) {
        StringBuilder sb = new StringBuilder();
        collectTextRecursive(root, sb);
        return sb.toString().toLowerCase();
    }

    private static void collectTextRecursive(View view, StringBuilder sb) {
        if (view == null || view.getVisibility() == View.GONE) return;
        if (view instanceof TextView) {
            CharSequence t = ((TextView) view).getText();
            if (t != null) sb.append(t).append('\n');
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectTextRecursive(vg.getChildAt(i), sb);
            }
        }
    }
}
