package com.example.pitstoppro;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.Application;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Parcel;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.test.core.app.ApplicationProvider;

import com.example.pitstoppro.control.AutoDriveDetector;
import com.example.pitstoppro.control.AutoDriveDiagnostics;
import com.example.pitstoppro.data.backup.BackupExportManager;
import com.example.pitstoppro.data.backup.BackupImportManager;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.local.entity.LocationSampleEntity;
import com.example.pitstoppro.data.local.entity.TripEntity;
import com.example.pitstoppro.data.remote.EklitreApiService;
import com.example.pitstoppro.data.remote.EklitreFuelPriceProvider;
import com.example.pitstoppro.data.remote.FuelPriceProvider;
import com.example.pitstoppro.data.remote.FuelPriceQuote;
import com.example.pitstoppro.data.remote.FuelPriceSnapshot;
import com.example.pitstoppro.data.remote.SharedPrefsFuelPriceCache;
import com.example.pitstoppro.data.repository.AppDataRepository;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.ResultCallback;
import com.example.pitstoppro.data.repository.SettingsRepository;
import com.example.pitstoppro.data.repository.TripRepository;
import com.example.pitstoppro.data.repository.VehicleRepository;
import com.example.pitstoppro.entity.PendingStationEvent;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.TripStatus;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.service.ActivityTransitionManager;
import com.example.pitstoppro.service.ActivityTransitionReceiver;
import com.example.pitstoppro.service.AppLifecycleQuiesceCoordinator;
import com.example.pitstoppro.service.AutoTripPromptReceiver;
import com.example.pitstoppro.service.NotificationHelper;
import com.example.pitstoppro.service.StationPromptActionReceiver;
import com.example.pitstoppro.service.TripTrackingService;
import com.example.pitstoppro.utils.ImageLoadUtils;
import com.google.android.gms.location.ActivityTransition;
import com.google.android.gms.location.ActivityTransitionEvent;
import com.google.android.gms.location.ActivityTransitionResult;
import com.google.android.gms.location.DetectedActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowNotificationManager;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Focused regression tests verifying coordinated shutdown, cancellation, cache invalidation,
 * generation-epoch guards, and clean restart behavior for Clear Data and Backup Restore.
 * Note: Uses Shadow.extract(...) instead of org.robolectric.Shadows for API 37 compatibility.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class ResetRestoreLifecycleTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private Application appContext;
    private PitStopDatabase db;
    private VehicleRepository vehicleRepo;
    private TripRepository tripRepo;
    private SettingsRepository settingsRepo;
    private AppDataRepository appDataRepo;
    private FuelPriceProvider originalPriceProvider;

    @Before
    public void setUp() throws Exception {
        AppLifecycleQuiesceCoordinator.resetForTesting();
        appContext = ApplicationProvider.getApplicationContext();
        RepositoryProvider.init(appContext);
        RepositoryProvider rp = RepositoryProvider.get();
        db = rp.getDatabase();
        vehicleRepo = rp.getVehicles();
        tripRepo = rp.getTrips();
        settingsRepo = rp.getSettings();
        appDataRepo = rp.getAppData();
        originalPriceProvider = rp.getFuelPriceProvider();

        onDb(() -> {
            db.wipeAllUserData();
            settingsRepo.clearAll();
            new SharedPrefsFuelPriceCache(appContext).clear();
            ImageLoadUtils.clearAllPermanentMedia(appContext);
            return null;
        });
        AutoDriveDiagnostics.reset();
        ActivityTransitionManager.setUnregisterObserverForTesting(null);
        ActivityTransitionReceiver.resetState();
        TripTrackingService.resetStaticRuntimeState();
    }

    @After
    public void tearDown() throws Exception {
        AppLifecycleQuiesceCoordinator.resetForTesting();
        ActivityTransitionManager.setUnregisterObserverForTesting(null);
        if (RepositoryProvider.isInitialized()) {
            RepositoryProvider.get().setFuelPriceProviderForTesting(originalPriceProvider);
        }
        onDb(() -> {
            ImageLoadUtils.clearAllPermanentMedia(appContext);
            new SharedPrefsFuelPriceCache(appContext).clear();
            RepositoryProvider.resetForTesting();
            return null;
        });
        AutoDriveDiagnostics.reset();
        ActivityTransitionReceiver.resetState();
        TripTrackingService.resetStaticRuntimeState();
    }

    private <T> T onDb(Callable<T> task) throws Exception {
        return PitStopDatabase.DB_EXECUTOR.submit(task).get(10, TimeUnit.SECONDS);
    }

    private void flushDb() throws Exception {
        PitStopDatabase.DB_EXECUTOR.submit(() -> null).get(10, TimeUnit.SECONDS);
    }

    private static final class RecordingQuiesceDelegate extends AppLifecycleQuiesceCoordinator.DefaultQuiesceDelegate {
        final List<String> steps = Collections.synchronizedList(new ArrayList<>());
        final AtomicBoolean sawQuiescingDuringStop = new AtomicBoolean(false);
        final AtomicBoolean startBlockedDuringQuiesce = new AtomicBoolean(false);
        final AtomicBoolean transitionRegBlockedDuringQuiesce = new AtomicBoolean(false);

        @Override
        public void stopTrackingService(@NonNull Context appContext) {
            steps.add("stopTrackingService");
            sawQuiescingDuringStop.set(AppLifecycleQuiesceCoordinator.isQuiescing());
            boolean persistentStarted = TripTrackingService.startPersistentMonitoring(appContext);
            boolean autoStarted = TripTrackingService.startAutoMonitor(
                    appContext, 1L, AutoDriveDetector.ActivityState.IN_VEHICLE);
            startBlockedDuringQuiesce.set(!persistentStarted && !autoStarted);

            AtomicBoolean regSucceeded = new AtomicBoolean(true);
            ActivityTransitionManager.registerIfPermitted(appContext, (ok, detail) -> regSucceeded.set(ok));
            transitionRegBlockedDuringQuiesce.set(!regSucceeded.get());
            super.stopTrackingService(appContext);
        }

        @Override
        public void unregisterActivityTransitions(@NonNull Context appContext) {
            steps.add("unregisterActivityTransitions");
            super.unregisterActivityTransitions(appContext);
        }

        @Override
        public void cancelAppNotifications(@NonNull Context appContext) {
            steps.add("cancelAppNotifications");
            super.cancelAppNotifications(appContext);
        }

        @Override
        public void cancelPendingBackgroundWork(@NonNull Context appContext) {
            steps.add("cancelPendingBackgroundWork");
            super.cancelPendingBackgroundWork(appContext);
        }

        @Override
        public void clearRuntimeCaches(@NonNull Context appContext) {
            steps.add("clearRuntimeCaches");
            super.clearRuntimeCaches(appContext);
        }
    }

    private BackupImportManager.StagedBackup exportAndStageCurrentState() throws Exception {
        byte[] zipBytes = onDb(() -> {
            BackupExportManager.BackupPayload payload = BackupExportManager.buildFullBackupPayloadSync(appContext);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            BackupExportManager.ExportResult res = BackupExportManager.writePayloadToZipStream(payload, baos);
            assertTrue("Expected backup export success: " + res.errorMessage, res.success);
            return baos.toByteArray();
        });
        BackupImportManager.StagedBackup staged = BackupImportManager.inspectAndStageZipFromStreamSync(
                appContext, new ByteArrayInputStream(zipBytes));
        assertTrue("Expected staged backup valid: " + staged.errorMessage, staged.valid);
        return staged;
    }

    private void seedActiveVehicleAndTransientState(String make, String model) throws Exception {
        Vehicle veh = onDb(() -> vehicleRepo.registerVehicleSync(
                make, model, 2024, "Petrol", "TST-100", "1800cc", "Sedan", 12000.0, null));
        assertNotNull(veh);
        Trip trip = onDb(() -> tripRepo.startTripSync(veh.getVehicleId(), TripRepository.SOURCE_AUTO_GPS, "Origin"));
        assertNotNull(trip);
        settingsRepo.setAutoTripTracking(true);
        settingsRepo.setMonitoringState("VEHICLE_CANDIDATE");
        settingsRepo.setMonitoringVehicleId(veh.getVehicleId());
        settingsRepo.setActiveTripId(trip.getTripId());
        settingsRepo.setCandidateTripId(trip.getTripId());
        settingsRepo.setStationWatchContext(trip.getTripId(), veh.getVehicleId(), veh.getDisplayName());
        settingsRepo.savePendingStationEvent(new PendingStationEvent(
                "evt_1", null, "osm:123", "PSO Station", 31.5, 74.3,
                veh.getVehicleId(), veh.getDisplayName(), trip.getTripId(), System.currentTimeMillis(), false));
        settingsRepo.setProvisionalBufferJson("[{\"lat\":31.5}]");
        AutoDriveDiagnostics.recordCandidateEvent(trip.getTripId(), "candidate_created", "AUTO_CANDIDATE", System.currentTimeMillis());
    }

    // -------------------------------------------------------------------------
    // Scenario 1: Clear Data stops/invalidates tracking before wiping Room
    // -------------------------------------------------------------------------

    @Test
    public void clearData_quiescesActiveTrackingBeforeWipingDatabaseAndBlocksStartsDuringQuiesce() throws Exception {
        seedActiveVehicleAndTransientState("Honda", "Civic");
        RecordingQuiesceDelegate recorder = new RecordingQuiesceDelegate();
        AppLifecycleQuiesceCoordinator.setDelegateForTesting(recorder);

        onDb(() -> {
            appDataRepo.clearAllLocalDataSync();
            return null;
        });

        assertEquals(5, recorder.steps.size());
        assertEquals("stopTrackingService", recorder.steps.get(0));
        assertEquals("unregisterActivityTransitions", recorder.steps.get(1));
        assertEquals("cancelAppNotifications", recorder.steps.get(2));
        assertEquals("cancelPendingBackgroundWork", recorder.steps.get(3));
        assertEquals("clearRuntimeCaches", recorder.steps.get(4));
        assertTrue(recorder.sawQuiescingDuringStop.get());
        assertTrue(recorder.startBlockedDuringQuiesce.get());
        assertTrue(recorder.transitionRegBlockedDuringQuiesce.get());

        assertFalse(AppLifecycleQuiesceCoordinator.isQuiescing());
        assertFalse(TripTrackingService.isMonitoringOrTracking());
        assertFalse(TripTrackingService.isCurrentlyTracking());
        assertFalse(settingsRepo.isAutoTripTracking());
        assertEquals(0, onDb(() -> db.vehicleDao().getAllVehiclesIncludingArchivedSync().size()).intValue());
        assertEquals(0, onDb(() -> db.tripDao().getAllTripsSync().size()).intValue());
    }

    // -------------------------------------------------------------------------
    // Scenario 2: Backup Restore quiesces tracking before DB replacement
    // -------------------------------------------------------------------------

    @Test
    public void backupRestore_quiescesTrackingBeforeReplacingDatabaseAndPreservesRestoredData() throws Exception {
        Vehicle restoredVehicle = onDb(() -> vehicleRepo.registerVehicleSync(
                "Toyota", "Corolla", 2023, "Petrol", "AAA-111", "1600cc", "Sedan", 8000.0, null));
        settingsRepo.setAutoTripTracking(true);
        settingsRepo.setCurrencyUnit("PKR");
        BackupImportManager.StagedBackup staged = exportAndStageCurrentState();

        // Replace live state with stale vehicle/trip/context before restoring
        onDb(() -> {
            db.wipeAllUserData();
            return null;
        });
        seedActiveVehicleAndTransientState("Suzuki", "Alto");

        RecordingQuiesceDelegate recorder = new RecordingQuiesceDelegate();
        AppLifecycleQuiesceCoordinator.setDelegateForTesting(recorder);
        AtomicBoolean quiesceCompletedBeforeDbCommit = new AtomicBoolean(false);
        AtomicBoolean quiescingActiveAtDbCommit = new AtomicBoolean(false);

        BackupImportManager.RestoreResult result = onDb(() -> BackupImportManager.restoreStagedBackupInternal(
                appContext,
                staged,
                () -> {
                    quiesceCompletedBeforeDbCommit.set(recorder.steps.size() == 5);
                    quiescingActiveAtDbCommit.set(AppLifecycleQuiesceCoordinator.isQuiescing());
                },
                null,
                null));

        assertTrue("Restore should succeed: " + result.errorMessage, result.success);
        assertTrue(quiesceCompletedBeforeDbCommit.get());
        assertTrue(quiescingActiveAtDbCommit.get());
        assertTrue(recorder.startBlockedDuringQuiesce.get());
        assertFalse(AppLifecycleQuiesceCoordinator.isQuiescing());
        assertFalse(TripTrackingService.isMonitoringOrTracking());
        assertNull(settingsRepo.getPendingStationEvent());
        assertEquals(-1L, settingsRepo.getStationWatchTripId());
        assertEquals(-1L, settingsRepo.getActiveTripId());

        List<Vehicle> vehicles = onDb(() -> vehicleRepo.getGarageVehiclesSync());
        assertEquals(1, vehicles.size());
        assertEquals(restoredVehicle.getVehicleId(), vehicles.get(0).getVehicleId());
        assertEquals("Toyota", vehicles.get(0).getMake());
        assertTrue(settingsRepo.isAutoTripTracking());
    }

    // -------------------------------------------------------------------------
    // Scenario 3: Activity Transitions unregistered & receiver state reset
    // -------------------------------------------------------------------------

    @Test
    public void clearDataAndRestore_unregisterActivityTransitionsAndResetReceiverState() throws Exception {
        seedActiveVehicleAndTransientState("Honda", "City");
        BackupImportManager.StagedBackup staged = exportAndStageCurrentState();

        // Populate ActivityTransitionReceiver static state via a real ActivityTransitionResult intent
        Intent transitionIntent = new Intent();
        ActivityTransitionEvent enterVehicle = new ActivityTransitionEvent(
                DetectedActivity.IN_VEHICLE, ActivityTransition.ACTIVITY_TRANSITION_ENTER, 1000L);
        ActivityTransitionResult transitionResult = new ActivityTransitionResult(Collections.singletonList(enterVehicle));
        Parcel parcel = Parcel.obtain();
        try {
            transitionResult.writeToParcel(parcel, 0);
            parcel.setDataPosition(0);
            transitionIntent.putExtra(
                    "com.google.android.location.internal.EXTRA_ACTIVITY_TRANSITION_RESULT",
                    parcel.marshall());
        } finally {
            parcel.recycle();
        }
        new ActivityTransitionReceiver().onReceive(appContext, transitionIntent);
        flushDb();
        assertEquals(AutoDriveDetector.ActivityState.IN_VEHICLE, ActivityTransitionReceiver.getLastDetectedActivity());
        assertTrue(ActivityTransitionReceiver.getLastTransitionAtMs() > 0L);

        RecordingQuiesceDelegate recorder = new RecordingQuiesceDelegate();
        AppLifecycleQuiesceCoordinator.setDelegateForTesting(recorder);

        onDb(() -> {
            appDataRepo.clearAllLocalDataSync();
            return null;
        });
        assertTrue(recorder.steps.contains("unregisterActivityTransitions"));
        assertEquals(AutoDriveDetector.ActivityState.UNKNOWN, ActivityTransitionReceiver.getLastDetectedActivity());
        assertEquals(0L, ActivityTransitionReceiver.getLastTransitionAtMs());

        // Repeat for Backup Restore
        recorder.steps.clear();
        new ActivityTransitionReceiver().onReceive(appContext, transitionIntent);
        // Auto-tracking was disabled by clear data; re-enable so receiver records transition again
        settingsRepo.setAutoTripTracking(true);
        new ActivityTransitionReceiver().onReceive(appContext, transitionIntent);
        flushDb();
        assertEquals(AutoDriveDetector.ActivityState.IN_VEHICLE, ActivityTransitionReceiver.getLastDetectedActivity());

        BackupImportManager.RestoreResult res = onDb(() -> BackupImportManager.restoreStagedBackupSync(appContext, staged));
        assertTrue(res.success);
        assertTrue(recorder.steps.contains("unregisterActivityTransitions"));
        assertEquals(AutoDriveDetector.ActivityState.UNKNOWN, ActivityTransitionReceiver.getLastDetectedActivity());
        assertEquals(0L, ActivityTransitionReceiver.getLastTransitionAtMs());
    }

    // -------------------------------------------------------------------------
    // Scenario 4: Notifications and pending background work cancelled
    // -------------------------------------------------------------------------

    @Test
    public void clearDataAndRestore_cancelNotificationsAndPendingWorkManagerJobs() throws Exception {
        seedActiveVehicleAndTransientState("KIA", "Sportage");
        BackupImportManager.StagedBackup staged = exportAndStageCurrentState();

        NotificationHelper.ensureChannels(appContext);
        NotificationManager nm = (NotificationManager) appContext.getSystemService(Context.NOTIFICATION_SERVICE);
        assertNotNull(nm);
        ShadowNotificationManager shadowNm = Shadow.extract(nm);

        NotificationManagerCompat nmc = NotificationManagerCompat.from(appContext);
        nmc.notify(NotificationHelper.TRACKING_NOTIFICATION_ID,
                new NotificationCompat.Builder(appContext, NotificationHelper.CHANNEL_TRACKING)
                        .setSmallIcon(R.drawable.ic_nav_trips).setContentTitle("Tracking").build());
        nmc.notify(NotificationHelper.STATION_PROMPT_NOTIFICATION_ID,
                new NotificationCompat.Builder(appContext, NotificationHelper.CHANNEL_STATION_PROMPT)
                        .setSmallIcon(R.drawable.ic_bell).setContentTitle("Station").build());
        nmc.notify(NotificationHelper.AUTO_DRIVE_PROMPT_NOTIFICATION_BASE_ID + 1,
                new NotificationCompat.Builder(appContext, NotificationHelper.CHANNEL_AUTO_DRIVE_PROMPT)
                        .setSmallIcon(R.drawable.ic_nav_trips).setContentTitle("Driving?").build());
        nmc.notify(4305,
                new NotificationCompat.Builder(appContext, NotificationHelper.CHANNEL_MAINTENANCE_ALERTS)
                        .setSmallIcon(R.drawable.ic_bell).setContentTitle("Maintenance").build());
        assertEquals(4, shadowNm.getAllNotifications().size());

        RecordingQuiesceDelegate recorder = new RecordingQuiesceDelegate();
        AppLifecycleQuiesceCoordinator.setDelegateForTesting(recorder);

        // Clear Data cancels notifications and WorkManager unique work
        onDb(() -> {
            appDataRepo.clearAllLocalDataSync();
            return null;
        });
        assertTrue(recorder.steps.contains("cancelAppNotifications"));
        assertTrue(recorder.steps.contains("cancelPendingBackgroundWork"));
        assertEquals(0, shadowNm.getAllNotifications().size());

        // Re-post notification and verify Backup Restore cancels it and pending WorkManager work
        recorder.steps.clear();
        nmc.notify(NotificationHelper.TRACKING_NOTIFICATION_ID,
                new NotificationCompat.Builder(appContext, NotificationHelper.CHANNEL_TRACKING)
                        .setSmallIcon(R.drawable.ic_nav_trips).setContentTitle("Tracking").build());
        assertEquals(1, shadowNm.getAllNotifications().size());

        BackupImportManager.RestoreResult res = onDb(() -> BackupImportManager.restoreStagedBackupSync(appContext, staged));
        assertTrue(res.success);
        assertTrue(recorder.steps.contains("cancelAppNotifications"));
        assertTrue(recorder.steps.contains("cancelPendingBackgroundWork"));
        assertEquals(0, shadowNm.getAllNotifications().size());

        // Notifications must not post while quiescing
        try (AppLifecycleQuiesceCoordinator.QuiesceToken ignored =
                     AppLifecycleQuiesceCoordinator.beginQuiesce(appContext, "test_block")) {
            NotificationHelper.NotificationPostResult blockedPrompt =
                    NotificationHelper.postAutoDrivePromptNotification(appContext, 10L, 1.0, "Civic", 1);
            assertFalse(blockedPrompt.posted);
            assertEquals("lifecycle_quiescing", blockedPrompt.failureReason);
        }
    }

    // -------------------------------------------------------------------------
    // Scenario 5: Fuel price cache & runtime vehicle context invalidated
    // -------------------------------------------------------------------------

    @Test
    public void clearDataAndRestore_invalidateFuelPriceCacheAndRuntimeVehicleContext() throws Exception {
        seedActiveVehicleAndTransientState("Hyundai", "Elantra");
        BackupImportManager.StagedBackup staged = exportAndStageCurrentState();

        AtomicInteger providerClearCalls = new AtomicInteger(0);
        FuelPriceProvider trackingProvider = new FuelPriceProvider() {
            @Override
            public void fetchLatestPriceAsync(String rawFuelType, boolean forceRefresh, ResultCallback<FuelPriceQuote> cb) {}

            @Override
            public FuelPriceQuote getLatestPriceSync(String rawFuelType, boolean forceRefresh) {
                return null;
            }

            @Override
            public void clearCache() {
                providerClearCalls.incrementAndGet();
            }
        };
        RepositoryProvider.get().setFuelPriceProviderForTesting(trackingProvider);

        SharedPrefsFuelPriceCache prefsCache = new SharedPrefsFuelPriceCache(appContext);
        prefsCache.saveSnapshot(new FuelPriceSnapshot(
                "2026-12-01", "verified", System.currentTimeMillis(),
                275.50, "ek litre", false, 285.00, "ek litre", false));
        assertNotNull(prefsCache.loadSnapshot());

        // Clear Data
        onDb(() -> {
            appDataRepo.clearAllLocalDataSync();
            return null;
        });
        assertEquals(1, providerClearCalls.get());
        assertNull(prefsCache.loadSnapshot());
        assertEquals("IDLE", AutoDriveDiagnostics.getDetectorPhase());
        assertEquals(-1L, AutoDriveDiagnostics.getLastCandidateTripId());
        assertNull(settingsRepo.getPendingStationEvent());
        assertEquals(-1L, settingsRepo.getStationWatchTripId());
        assertEquals("", settingsRepo.getProvisionalBufferJson());

        // Repopulate cache & stale context, then Backup Restore
        prefsCache.saveSnapshot(new FuelPriceSnapshot(
                "2026-12-02", "verified", System.currentTimeMillis(),
                280.00, "ek litre", false, 290.00, "ek litre", false));
        settingsRepo.savePendingStationEvent(new PendingStationEvent(
                "evt_stale", null, "osm:999", "Stale Station", 31.4, 74.2,
                99L, "Old Car", 88L, System.currentTimeMillis(), false));
        settingsRepo.setStationWatchContext(88L, 99L, "Old Car");
        AutoDriveDiagnostics.recordCandidateEvent(88L, "stale", "AUTO_CANDIDATE", System.currentTimeMillis());

        BackupImportManager.RestoreResult res = onDb(() -> BackupImportManager.restoreStagedBackupSync(appContext, staged));
        assertTrue(res.success);
        assertEquals(2, providerClearCalls.get());
        assertNull(prefsCache.loadSnapshot());
        assertEquals("IDLE", AutoDriveDiagnostics.getDetectorPhase());
        assertEquals(-1L, AutoDriveDiagnostics.getLastCandidateTripId());
        assertNull(settingsRepo.getPendingStationEvent());
        assertEquals(-1L, settingsRepo.getStationWatchTripId());

        // Also verify EklitreFuelPriceProvider clears its in-memory backoff & underlying cache
        AtomicInteger eklitreAttempts = new AtomicInteger(0);
        EklitreApiService failingApi = () -> {
            eklitreAttempts.incrementAndGet();
            throw new IllegalStateException("offline");
        };
        EklitreFuelPriceProvider eklitre = new EklitreFuelPriceProvider(
                failingApi, prefsCache, () -> 1_000_000L, Executors.newSingleThreadExecutor());
        eklitre.getLatestPriceSync("Petrol", false);
        assertEquals(1, eklitreAttempts.get());
        // Within backoff window, second call must NOT retry API
        eklitre.getLatestPriceSync("Petrol", false);
        assertEquals(1, eklitreAttempts.get());
        prefsCache.saveSnapshot(new FuelPriceSnapshot(
                "2026-12-03", "verified", 1_000_000L,
                278.00, "ek litre", false, null, "ek litre", false));
        eklitre.clearCache();
        assertNull(prefsCache.loadSnapshot());
        // After clearCache(), backoff is reset so next call retries API immediately
        eklitre.getLatestPriceSync("Petrol", false);
        assertEquals(2, eklitreAttempts.get());
    }

    // -------------------------------------------------------------------------
    // Scenario 6: Late tracking callback cannot insert stale pre-reset data
    // -------------------------------------------------------------------------

    @Test
    public void lateTrackingCallback_afterClearDataOrRestore_cannotInsertStaleData() throws Exception {
        Vehicle veh = onDb(() -> vehicleRepo.registerVehicleSync(
                "Honda", "Civic", 2024, "Petrol", "OLD-1", "1800cc", "Sedan", 5000.0, null));
        Trip oldTrip = onDb(() -> tripRepo.startTripSync(veh.getVehicleId(), TripRepository.SOURCE_AUTO_GPS, "Old Start"));
        assertNotNull(oldTrip);
        BackupImportManager.StagedBackup staged = exportAndStageCurrentState();

        // Capture generation BEFORE Clear Data
        long preClearGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        onDb(() -> {
            appDataRepo.clearAllLocalDataSync();
            return null;
        });

        // Late sample callback captured before Clear Data must be rejected
        boolean wroteAfterClear = onDb(() -> TripTrackingService.persistSampleIfActive(
                preClearGen, oldTrip.getTripId(), 31.5204, 74.3587, 42.0, 5.0f, System.currentTimeMillis(), true));
        assertFalse(wroteAfterClear);
        assertEquals(0, onDb(() -> db.tripDao().getAllSamplesSync().size()).intValue());
        assertEquals(0, onDb(() -> db.tripDao().getAllTripsSync().size()).intValue());

        // Late AutoTripPromptReceiver reject broadcast captured before Clear Data
        Intent lateReject = new Intent(appContext, AutoTripPromptReceiver.class);
        lateReject.setAction(AutoTripPromptReceiver.ACTION_AUTO_NO);
        lateReject.putExtra(AutoTripPromptReceiver.EXTRA_TRIP_ID, oldTrip.getTripId());
        // Simulate running while quiesce is active
        try (AppLifecycleQuiesceCoordinator.QuiesceToken ignored =
                     AppLifecycleQuiesceCoordinator.beginQuiesce(appContext, "test_receiver_block")) {
            new AutoTripPromptReceiver().onReceive(appContext, lateReject);
        }
        flushDb();
        assertEquals(0, onDb(() -> db.tripDao().getAllTripsSync().size()).intValue());

        // Restore the backup, then verify a pre-restore generation callback still cannot write into restored trip
        long preRestoreGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        BackupImportManager.RestoreResult res = onDb(() -> BackupImportManager.restoreStagedBackupSync(appContext, staged));
        assertTrue(res.success);

        List<TripEntity> restoredTrips = onDb(() -> db.tripDao().getAllTripsSync());
        assertEquals(1, restoredTrips.size());
        long restoredTripId = restoredTrips.get(0).tripId;

        boolean wroteAfterRestore = onDb(() -> TripTrackingService.persistSampleIfActive(
                preRestoreGen, restoredTripId, 31.5300, 74.3600, 50.0, 5.0f, System.currentTimeMillis(), true));
        assertFalse(wroteAfterRestore);
        List<LocationSampleEntity> samples = onDb(() -> db.tripDao().getAllSamplesForTripSync(restoredTripId));
        assertTrue("Stale pre-restore callback must not insert sample into restored trip", samples.isEmpty());
    }

    // -------------------------------------------------------------------------
    // Scenario 7: Normal tracking works again after Clear Data and Restore
    // -------------------------------------------------------------------------

    @Test
    public void normalTracking_canStartAgainAfterClearDataAndAfterRestore() throws Exception {
        ShadowApplication shadowApp = Shadow.extract(appContext);
        shadowApp.grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);

        // 1. After Clear Data
        onDb(() -> {
            appDataRepo.clearAllLocalDataSync();
            return null;
        });
        assertTrue(AppLifecycleQuiesceCoordinator.canStartBackgroundWork());

        Vehicle v1 = onDb(() -> vehicleRepo.registerVehicleSync(
                "Honda", "Civic", 2025, "Petrol", "NEW-1", "1500cc", "Sedan", 100.0, null));
        settingsRepo.setAutoTripTracking(true);
        long postClearGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        assertTrue(AppLifecycleQuiesceCoordinator.isGenerationActive(postClearGen));
        assertTrue(TripTrackingService.startPersistentMonitoring(appContext));

        Trip freshTrip1 = onDb(() -> tripRepo.startTripSync(v1.getVehicleId(), TripRepository.SOURCE_AUTO_GPS, "Fresh Origin"));
        boolean persistedAfterClear = onDb(() -> TripTrackingService.persistSampleIfActive(
                postClearGen, freshTrip1.getTripId(), 31.5204, 74.3587, 35.0, 6.0f, System.currentTimeMillis(), true));
        assertTrue(persistedAfterClear);
        assertEquals(1, onDb(() -> db.tripDao().getAllSamplesForTripSync(freshTrip1.getTripId()).size()).intValue());

        // 2. After Backup Restore
        BackupImportManager.StagedBackup staged = exportAndStageCurrentState();
        BackupImportManager.RestoreResult restoreRes = onDb(() -> BackupImportManager.restoreStagedBackupSync(appContext, staged));
        assertTrue(restoreRes.success);
        assertTrue(AppLifecycleQuiesceCoordinator.canStartBackgroundWork());

        long postRestoreGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        assertTrue(AppLifecycleQuiesceCoordinator.isGenerationActive(postRestoreGen));
        assertTrue(TripTrackingService.startPersistentMonitoring(appContext));

        Trip freshTrip2 = onDb(() -> tripRepo.startTripSync(v1.getVehicleId(), TripRepository.SOURCE_AUTO_GPS, "Post-Restore Origin"));
        boolean persistedAfterRestore = onDb(() -> TripTrackingService.persistSampleIfActive(
                postRestoreGen, freshTrip2.getTripId(), 31.5400, 74.3700, 40.0, 6.0f, System.currentTimeMillis(), true));
        assertTrue(persistedAfterRestore);
        assertEquals(1, onDb(() -> db.tripDao().getAllSamplesForTripSync(freshTrip2.getTripId()).size()).intValue());
    }

    // -------------------------------------------------------------------------
    // Edge Case 1: Stale StationPromptActionReceiver & queued AutoTripPromptReceiver
    // -------------------------------------------------------------------------

    @Test
    public void promptActionReceivers_staleGenerationCannotMutateSettingsOrRoom() throws Exception {
        // Part A: StationPromptActionReceiver rejects stale generation before mutating settings or launching FuelActivity
        Vehicle veh = onDb(() -> vehicleRepo.registerVehicleSync(
                "Honda", "Civic", 2024, "Petrol", "STN-1", "1800cc", "Sedan", 9000.0, null));
        long staleGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        onDb(() -> {
            appDataRepo.clearAllLocalDataSync();
            return null;
        });

        PendingStationEvent freshEvent = new PendingStationEvent(
                "evt_fresh", null, "osm:fresh", "Fresh Station", 31.52, 74.35,
                veh.getVehicleId(), veh.getDisplayName(), -1L, System.currentTimeMillis(), false);
        settingsRepo.savePendingStationEvent(freshEvent);

        ShadowApplication shadowApp = Shadow.extract(appContext);
        Intent declineIntent = new Intent(appContext, StationPromptActionReceiver.class);
        declineIntent.setAction(StationPromptActionReceiver.ACTION_NO_DECLINED);
        declineIntent.putExtra(StationPromptActionReceiver.EXTRA_STATION_PLACE_ID, "osm:fresh");
        assertFalse(StationPromptActionReceiver.handleIntentForGeneration(appContext, declineIntent, staleGen));

        Intent snoozeIntent = new Intent(appContext, StationPromptActionReceiver.class);
        snoozeIntent.setAction(StationPromptActionReceiver.ACTION_LATER_SNOOZE);
        snoozeIntent.putExtra(StationPromptActionReceiver.EXTRA_STATION_PLACE_ID, "osm:fresh");
        assertFalse(StationPromptActionReceiver.handleIntentForGeneration(appContext, snoozeIntent, staleGen));

        Intent yesIntent = new Intent(appContext, StationPromptActionReceiver.class);
        yesIntent.setAction(StationPromptActionReceiver.ACTION_YES_REFUELLED);
        yesIntent.putExtra(StationPromptActionReceiver.EXTRA_STATION_PLACE_ID, "osm:fresh");
        assertFalse(StationPromptActionReceiver.handleIntentForGeneration(appContext, yesIntent, staleGen));

        PendingStationEvent after = settingsRepo.getPendingStationEvent();
        assertNotNull("Fresh station event must not be cleared by stale action", after);
        assertEquals("evt_fresh", after.eventId);
        assertFalse("Fresh station event must not be snoozed by stale action", after.snoozed);
        assertNull("Stale yes action must not launch FuelActivity", shadowApp.getNextStartedActivity());

        // Part B: Queued AutoTripPromptReceiver DB_EXECUTOR task cannot discard trip after generation advances
        Vehicle candVeh = onDb(() -> vehicleRepo.registerVehicleSync(
                "Toyota", "Yaris", 2024, "Petrol", "QRY-1", "1500cc", "Sedan", 2000.0, null));
        Trip candidate = onDb(() -> tripRepo.startCandidateTripSync(candVeh.getVehicleId(), "Start"));
        assertNotNull(candidate);

        CountDownLatch blockerEntered = new CountDownLatch(1);
        CountDownLatch releaseBlocker = new CountDownLatch(1);
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            blockerEntered.countDown();
            try {
                releaseBlocker.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        });
        assertTrue(blockerEntered.await(5, TimeUnit.SECONDS));

        // Queue ACTION_AUTO_NO while DB_EXECUTOR is blocked (captures current pre-quiesce generation)
        Intent rejectIntent = new Intent(appContext, AutoTripPromptReceiver.class);
        rejectIntent.setAction(AutoTripPromptReceiver.ACTION_AUTO_NO);
        rejectIntent.putExtra(AutoTripPromptReceiver.EXTRA_TRIP_ID, candidate.getTripId());
        new AutoTripPromptReceiver().onReceive(appContext, rejectIntent);

        // Run a complete quiesce cycle before the queued DB_EXECUTOR task executes
        try (AppLifecycleQuiesceCoordinator.QuiesceToken ignored =
                     AppLifecycleQuiesceCoordinator.beginQuiesce(appContext, "test_queued_prompt")) {
            assertTrue(AppLifecycleQuiesceCoordinator.isQuiescing());
        }

        releaseBlocker.countDown();
        flushDb();

        TripEntity stillPresent = onDb(() -> db.tripDao().getTripByIdSync(candidate.getTripId()));
        assertNotNull("Queued pre-quiesce reject task must not discard candidate trip", stillPresent);
        assertEquals(TripStatus.CANDIDATE, stillPresent.status);
    }

    // -------------------------------------------------------------------------
    // Edge Case 2: Delayed ActivityTransitionManager success after quiesce cycle
    // -------------------------------------------------------------------------

    @Test
    public void activityTransitionRegistration_delayedSuccessAfterQuiesceCycleUnregistersAndRejects() {
        long preQuiesceGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        try (AppLifecycleQuiesceCoordinator.QuiesceToken ignored =
                     AppLifecycleQuiesceCoordinator.beginQuiesce(appContext, "test_transition_cycle")) {
            assertTrue(AppLifecycleQuiesceCoordinator.isQuiescing());
        }
        assertFalse(AppLifecycleQuiesceCoordinator.isQuiescing());
        assertFalse(ActivityTransitionManager.isRegistrationGenerationActive(preQuiesceGen));

        AtomicBoolean unregisterCalled = new AtomicBoolean(false);
        ActivityTransitionManager.setUnregisterObserverForTesting(() -> unregisterCalled.set(true));

        AtomicBoolean cbSuccess = new AtomicBoolean(true);
        AtomicReference<String> cbDetail = new AtomicReference<>("");
        ActivityTransitionManager.handleRegistrationSuccess(
                appContext, preQuiesceGen, (ok, detail) -> {
                    cbSuccess.set(ok);
                    cbDetail.set(detail);
                });

        assertTrue("Delayed registration success after quiesce must trigger unregister()", unregisterCalled.get());
        assertFalse(cbSuccess.get());
        assertEquals("Cancelled by lifecycle reset or restore", cbDetail.get());
        assertFalse("Diagnostics must not report Registration succeeded for stale epoch",
                "Registration succeeded".equals(AutoDriveDiagnostics.getActivityRegistrationStatus()));
    }

    // -------------------------------------------------------------------------
    // Edge Case 3: BackupImportManager cleanup exception still releases token & lock
    // -------------------------------------------------------------------------

    @Test
    public void backupRestore_finallyCleanupException_stillReleasesQuiesceTokenAndRestoreLock() throws Exception {
        onDb(() -> vehicleRepo.registerVehicleSync(
                "Suzuki", "Swift", 2024, "Petrol", "FIN-1", "1200cc", "Hatchback", 3500.0, null));
        BackupImportManager.StagedBackup staged1 = exportAndStageCurrentState();

        boolean threw = false;
        try {
            onDb(() -> BackupImportManager.restoreStagedBackupInternal(
                    appContext,
                    staged1,
                    null,
                    null,
                    null,
                    null,
                    () -> { throw new RuntimeException("Simulated finally cleanup failure"); }));
        } catch (Exception ex) {
            threw = ex.getMessage() != null && ex.getMessage().contains("Simulated finally cleanup failure");
        }
        assertTrue("Expected simulated finally cleanup exception to propagate", threw);
        assertFalse("Quiesce token must be released even when cleanup throws",
                AppLifecycleQuiesceCoordinator.isQuiescing());
        assertTrue("Background work must be re-enabled after failed finally cleanup",
                AppLifecycleQuiesceCoordinator.canStartBackgroundWork());
        assertFalse("RESTORE_IN_PROGRESS lock must be released even when cleanup throws",
                BackupImportManager.isRestoreInProgress());

        // Subsequent restore must succeed normally
        BackupImportManager.StagedBackup staged2 = exportAndStageCurrentState();
        BackupImportManager.RestoreResult secondRestore = onDb(
                () -> BackupImportManager.restoreStagedBackupSync(appContext, staged2));
        assertTrue("Subsequent restore should succeed: " + secondRestore.errorMessage, secondRestore.success);
        assertFalse(AppLifecycleQuiesceCoordinator.isQuiescing());
        assertFalse(BackupImportManager.isRestoreInProgress());
    }
}
