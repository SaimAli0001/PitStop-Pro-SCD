package com.example.pitstoppro;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;

import com.example.pitstoppro.adapter.PendingTripAdapter;
import com.example.pitstoppro.boundary.AddFuelRecordActivity;
import com.example.pitstoppro.boundary.AutoTripVehicleConfirmationActivity;
import com.example.pitstoppro.boundary.VehicleSetupActivity;
import com.example.pitstoppro.control.AutoDriveDetector;
import com.example.pitstoppro.control.DriveDetectionTimingTracker;
import com.example.pitstoppro.control.LocationSampleFilter;
import com.example.pitstoppro.control.ProvisionalTripBuffer;
import com.example.pitstoppro.control.StationDwellDetector;
import com.example.pitstoppro.control.TrackingStateMachine;
import com.example.pitstoppro.control.VehicleAssociationPolicy;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.local.entity.TripEntity;
import com.example.pitstoppro.data.repository.FuelRepository;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.SettingsRepository;
import com.example.pitstoppro.data.repository.TripRepository;
import com.example.pitstoppro.data.repository.VehicleRepository;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.TripStatus;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.service.AutoTripPromptReceiver;
import com.example.pitstoppro.service.LocalStationDatasetProvider;
import com.example.pitstoppro.service.NotificationHelper;
import com.example.pitstoppro.service.TripTrackingService;
import com.example.pitstoppro.utils.Constants;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

/**
 * Automated tests verifying:
 * 1) Faster confidence-based automatic driving detection, timing telemetry & walking/running/cycling protection.
 * 2) Zero / Single / Multiple vehicle UX & live confirmation-time count re-evaluation.
 * 3) Edge-to-edge WindowInsets keyboard resizing, bottom nav hiding, and form ScrollViews.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class AutoDriveSpeedSingleVehicleAndKeyboardTest {
    private Application appContext;
    private PitStopDatabase db;
    private VehicleRepository vehicleRepo;
    private TripRepository tripRepo;
    private FuelRepository fuelRepo;
    private SettingsRepository settingsRepo;

    @Before
    public void setUp() throws Exception {
        appContext = ApplicationProvider.getApplicationContext();
        RepositoryProvider.init(appContext);
        RepositoryProvider provider = RepositoryProvider.get();
        db = provider.getDatabase();
        vehicleRepo = provider.getVehicles();
        tripRepo = provider.getTrips();
        fuelRepo = provider.getFuel();
        settingsRepo = provider.getSettings();

        runOnDbThread(() -> {
            db.wipeAllUserData();
            settingsRepo.clearAll();
            return null;
        });
    }

    @After
    public void tearDown() throws Exception {
        flushAsync();
        runOnDbThread(() -> {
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

    private static AutoDriveDetector.SpeedObservation hiConfObs(double speedKmh, float accM,
                                                                 double speedAccKmh, long tsMs) {
        return new AutoDriveDetector.SpeedObservation(speedKmh, true, accM, true, speedAccKmh, tsMs, true);
    }

    // -------------------------------------------------------------------------
    // PART 1 — AUTOMATIC DETECTION SPEED, LATENCY & FALSE-POSITIVE PROTECTION
    // -------------------------------------------------------------------------

    @Test
    public void autoDrive_1_highConfidenceInVehicleTriggersInTwoReadingsOneSecondAndTracksTiming() {
        AutoDriveDetector detector = new AutoDriveDetector();
        DriveDetectionTimingTracker tracker = new DriveDetectionTimingTracker();

        long t0 = 100_000L;
        detector.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, t0);
        tracker.markActivityTransition("IN_VEHICLE", t0);

        // 1st valid reading >= 10 km/h with tight accuracy
        tracker.markFirstLocation(t0 + 250L);
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                detector.evaluateCandidate(hiConfObs(18.0, 10f, 2.0, t0 + 250L)));
        tracker.markFirstValidSpeed(18.0, 10f, t0 + 250L);

        // Sub-1.2s reading (t0 + 900ms) -> waits for >= 1200ms span
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                detector.evaluateCandidate(hiConfObs(22.0, 10f, 2.0, t0 + 900L)));

        // High-confidence reading at 1.25s from first valid speed -> triggers without 3-reading / 2s wait!
        long triggerTs = t0 + 1_500L;
        AutoDriveDetector.DetectionDecision decision =
                detector.evaluateCandidate(hiConfObs(25.0, 9f, 1.8, triggerTs));
        assertEquals(AutoDriveDetector.DetectionDecision.TRIGGER_CANDIDATE, decision);

        tracker.markCandidateDetected(detector.getConsecutiveValidCount(),
                detector.getCurrentSustainedDurationMs(), triggerTs);
        tracker.markCandidatePersisted(77L, triggerTs + 15L);
        tracker.markNotificationPosted(77L, true, triggerTs + 25L);

        assertEquals(1_250L, tracker.getElapsedFromFirstSpeedToCandidateMs());
        assertEquals(25L, tracker.getElapsedFromCandidateToNotificationMs());
        assertEquals(1_275L, tracker.getElapsedFromTriggerToNotificationMs());
        assertTrue(tracker.getElapsedFromTriggerToNotificationMs() <= 5_000L);
    }

    @Test
    public void autoDrive_2_walkingAndOnFootNeverTriggerEvenWithHighConfidenceAccuracy() {
        AutoDriveDetector detector = new AutoDriveDetector();

        // Low walking speeds under UNKNOWN
        detector.onActivityChanged(AutoDriveDetector.ActivityState.UNKNOWN, 1_000L);
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                detector.evaluateCandidate(hiConfObs(4.5, 6f, 1.0, 2_000L)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                detector.evaluateCandidate(hiConfObs(5.5, 6f, 1.0, 4_000L)));

        // Even transient 12 km/h GPS bounce while Activity Recognition reports WALKING or ON_FOOT is suppressed
        detector.onActivityChanged(AutoDriveDetector.ActivityState.WALKING, 5_000L);
        assertEquals(AutoDriveDetector.DetectionDecision.SUPPRESSED_ACTIVITY,
                detector.evaluateCandidate(hiConfObs(12.0, 6f, 1.0, 6_000L)));

        detector.onActivityChanged(AutoDriveDetector.ActivityState.ON_FOOT, 10_000L);
        assertEquals(AutoDriveDetector.DetectionDecision.SUPPRESSED_ACTIVITY,
                detector.evaluateCandidate(hiConfObs(14.0, 6f, 1.0, 12_000L)));
    }

    @Test
    public void autoDrive_3_runningSuppressedAndCyclingCannotUseFastOneSecondPath() {
        AutoDriveDetector detector = new AutoDriveDetector();

        detector.onActivityChanged(AutoDriveDetector.ActivityState.RUNNING, 1_000L);
        assertEquals(AutoDriveDetector.DetectionDecision.SUPPRESSED_ACTIVITY,
                detector.evaluateCandidate(hiConfObs(16.0, 8f, 1.5, 2_000L)));

        // ON_BICYCLE cannot trigger on 2 readings / 1.1s fast path — must still wait >= 3 readings & 2.0s + confirm
        detector.onActivityChanged(AutoDriveDetector.ActivityState.ON_BICYCLE, 10_000L);
        assertTrue(detector.requiresConfirmationForCurrentActivity());
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                detector.evaluateCandidate(hiConfObs(15.0, 8f, 1.5, 11_000L)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                detector.evaluateCandidate(hiConfObs(16.0, 8f, 1.5, 12_100L)));
        assertEquals(AutoDriveDetector.DetectionDecision.TRIGGER_CANDIDATE,
                detector.evaluateCandidate(hiConfObs(17.0, 8f, 1.5, 13_100L)));
    }

    @Test
    public void autoDrive_4_unknownActivityRequiresStricterConfidenceAndExpiresOnlyStaleStill() {
        AutoDriveDetector detector = new AutoDriveDetector();
        detector.onActivityChanged(AutoDriveDetector.ActivityState.UNKNOWN, 1_000L);

        // UNKNOWN requires >= 3 readings spanning >= 2s (cannot trigger in 2 readings / 1.1s)
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                detector.evaluateCandidate(hiConfObs(22.0, 10f, 1.5, 2_000L)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                detector.evaluateCandidate(hiConfObs(24.0, 10f, 1.5, 3_100L)));
        assertEquals(AutoDriveDetector.DetectionDecision.TRIGGER_CANDIDATE,
                detector.evaluateCandidate(hiConfObs(26.0, 10f, 1.5, 4_100L)));

        // Fresh STILL (< 20s) suppresses driving prompts; stale STILL (>= 20s) + >= 15 km/h expires cleanly
        detector.resetAll();
        detector.onActivityChanged(AutoDriveDetector.ActivityState.STILL, 10_000L);
        assertFalse(detector.expireStaleStillIfDriving(20.0, true, 10f, 20_000L));
        assertTrue(detector.expireStaleStillIfDriving(20.0, true, 10f, 35_000L));
        assertEquals(AutoDriveDetector.ActivityState.UNKNOWN, detector.getCurrentActivity());
    }

    @Test
    public void autoDrive_5_6_7_8_bufferPreservedIdleDisplacementWakesResumesIdleAndStationWorks() {
        // 5. Initial provisional samples preserved (realistic ~45 km/h over 9s -> ~111m, no teleport rejection)
        ProvisionalTripBuffer buffer = new ProvisionalTripBuffer();
        assertTrue(buffer.recordSample(31.5200, 74.3500, 8f, 18.0, 1_000L).accepted);
        assertTrue(buffer.recordSample(31.5210, 74.3500, 8f, 44.0, 10_000L).accepted);
        ProvisionalTripBuffer.PromotionSnapshot snap = buffer.drainForCandidatePromotion();
        assertEquals(2, snap.samples.size());
        assertTrue(snap.totalDistanceKm > 0.10);

        // 6. Idle escalation works cleanly on balanced-power displacement >= 25m at >= 15 km/h implied speed
        LocationSampleFilter.Sample prevIdle = new LocationSampleFilter.Sample(
                31.5200, 74.3500, 12f, 0.0, 10_000L);
        // Walking 4m in 5s (< 25m) -> stays idle
        assertFalse(TripTrackingService.shouldEscalateFromIdle(
                0.0, false, 12f, prevIdle, 31.52003, 74.35002, 15_000L));
        // Driving ~140m north in 15s (~33 km/h implied speed even with hasSpeed=false) -> wakes immediately!
        assertTrue(TripTrackingService.shouldEscalateFromIdle(
                0.0, false, 12f, prevIdle, 31.52126, 74.35000, 25_000L));

        // 7. Battery-efficient LOW_POWER_IDLE resumes after stationary cooldown
        TrackingStateMachine sm = new TrackingStateMachine();
        sm.enableMonitoring();
        assertEquals(TrackingStateMachine.GpsPowerProfile.LOW_POWER_IDLE, sm.getPowerProfile());
        sm.onProbableVehicleMovement();
        assertEquals(TrackingStateMachine.GpsPowerProfile.HIGH_ACCURACY_ACTIVE, sm.getPowerProfile());
        sm.onCandidatePromotedToProvisional();
        sm.onCandidateConfirmed();
        sm.onVehicleStopped();
        assertEquals(TrackingStateMachine.GpsPowerProfile.STATIONARY_WATCH, sm.getPowerProfile());
        sm.onStationaryIdleCooldownElapsed();
        assertEquals(TrackingStateMachine.MonitoringState.IDLE_MONITORING, sm.getState());
        assertEquals(TrackingStateMachine.GpsPowerProfile.LOW_POWER_IDLE, sm.getPowerProfile());

        // 8. Existing 5-second station detection remains functional
        StationDwellDetector dwell = new StationDwellDetector();
        LocalStationDatasetProvider provider = new LocalStationDatasetProvider();
        dwell.evaluateFix(33.7215, 73.0561, 5.0, 8f, 1_000L, provider);
        dwell.evaluateFix(33.7215, 73.0561, 1.0, 8f, 3_000L, provider);
        dwell.evaluateFix(33.7215, 73.0561, 0.5, 8f, 5_500L, provider);
        StationDwellDetector.EvaluationResult res =
                dwell.evaluateFix(33.7215, 73.0561, 0.0, 8f, 8_200L, provider);
        assertNotNull(res.triggeredStation);
        assertEquals("PSO F-7 Markaz", res.triggeredStation.name);
    }

    // -------------------------------------------------------------------------
    // PART 3 — ZERO / SINGLE / MULTIPLE VEHICLE POLICY & FUEL UX
    // -------------------------------------------------------------------------

    @Test
    public void singleVehicle_9_10_11_12_notificationAndPolicyAcrossZeroOneAndMultiple() throws Exception {
        // 11. Zero vehicles -> ZERO_VEHICLES, confirmation blocked
        assertEquals(VehicleAssociationPolicy.VehicleSelectionMode.ZERO_VEHICLES,
                VehicleAssociationPolicy.resolveSelectionMode(0));
        assertFalse(VehicleAssociationPolicy.shouldBypassVehicleChooser(
                0, VehicleAssociationPolicy.VehicleValidationStatus.VALID));

        // 9. Exactly one non-archived vehicle -> SINGLE_VEHICLE bypasses chooser & notification YES confirms directly
        Vehicle onlyCar = runOnDbThread(() -> vehicleRepo.registerVehicleSync(
                "Honda", "Civic", 2023, "Petrol (Super)", "LEA-1", "1500cc", "Sedan", 10000.0, null));
        assertEquals(1, (int) runOnDbThread(() -> vehicleRepo.countNonArchivedVehiclesSync()));
        Trip pendingOne = runOnDbThread(() -> {
            Trip t = tripRepo.startCandidateTripSync(onlyCar.getVehicleId(), "Home", System.currentTimeMillis());
            return tripRepo.finalizeAsPendingConfirmationSync(t.getTripId(), 11.0, "Work", 40.0);
        });

        AutoTripPromptReceiver receiver = new AutoTripPromptReceiver();
        Intent yesIntent = new Intent(appContext, AutoTripPromptReceiver.class);
        yesIntent.setAction(AutoTripPromptReceiver.ACTION_AUTO_YES);
        yesIntent.putExtra(AutoTripPromptReceiver.EXTRA_TRIP_ID, pendingOne.getTripId());
        receiver.onReceive(appContext, yesIntent);
        flushAsync();

        TripEntity confirmed = runOnDbThread(() -> db.tripDao().getTripByIdSync(pendingOne.getTripId()));
        assertEquals(TripStatus.COMPLETED, confirmed.status);
        assertEquals(10011.0, runOnDbThread(() ->
                db.vehicleDao().getVehicleByIdIncludingArchivedSync(onlyCar.getVehicleId()).currentOdometerKm), 0.001);

        // 10. One non-archived vehicle + archived vehicle still evaluates count as 1 and confirms via Activity without user tap
        runOnDbThread(() -> {
            Vehicle archivedCar = vehicleRepo.registerVehicleSync(
                    "Suzuki", "Alto", 2021, "Petrol (Super)", "LHR-2", "660cc", "Hatchback", 5000.0, null);
            vehicleRepo.archiveVehicleSync(archivedCar.getVehicleId());
            return null;
        });
        assertEquals(1, (int) runOnDbThread(() -> vehicleRepo.countNonArchivedVehiclesSync()));

        Trip pendingWithArchivedPresent = runOnDbThread(() -> {
            Trip t = tripRepo.startCandidateTripSync(onlyCar.getVehicleId(), "Start", System.currentTimeMillis());
            return tripRepo.finalizeAsPendingConfirmationSync(t.getTripId(), 6.0, "End", 30.0);
        });
        Intent confirmActIntent = NotificationHelper.buildAutoTripChooseVehicleIntent(
                appContext, pendingWithArchivedPresent.getTripId(), 4601);
        Robolectric.buildActivity(AutoTripVehicleConfirmationActivity.class, confirmActIntent).setup();
        flushAsync();

        TripEntity autoConfirmed = runOnDbThread(() ->
                db.tripDao().getTripByIdSync(pendingWithArchivedPresent.getTripId()));
        assertEquals(TripStatus.COMPLETED, autoConfirmed.status);
        assertEquals(onlyCar.getVehicleId(), autoConfirmed.vehicleId);
        assertEquals(10017.0, runOnDbThread(() ->
                db.vehicleDao().getVehicleByIdIncludingArchivedSync(onlyCar.getVehicleId()).currentOdometerKm), 0.001);

        // 12. Multiple (2+) non-archived vehicles -> chooser stays mandatory
        runOnDbThread(() -> vehicleRepo.registerVehicleSync(
                "Toyota", "Yaris", 2024, "Petrol (Super)", "ISB-3", "1300cc", "Sedan", 2000.0, null));
        assertEquals(2, (int) runOnDbThread(() -> vehicleRepo.countNonArchivedVehiclesSync()));
        Trip multiTrip = runOnDbThread(() ->
                tripRepo.startCandidateTripSync(onlyCar.getVehicleId(), "Multi", System.currentTimeMillis()));
        ActivityController<AutoTripVehicleConfirmationActivity> multiAc =
                Robolectric.buildActivity(AutoTripVehicleConfirmationActivity.class,
                        NotificationHelper.buildAutoTripChooseVehicleIntent(appContext, multiTrip.getTripId(), 4602))
                        .setup();
        flushAsync();
        assertEquals(TripStatus.CANDIDATE, runOnDbThread(() ->
                db.tripDao().getTripByIdSync(multiTrip.getTripId()).status));
        assertFalse(multiAc.get().isFinishing());
    }

    @Test
    public void singleVehicle_13_14_dynamicCountChangeAndPendingTripsPolicy() throws Exception {
        Vehicle vA = runOnDbThread(() -> vehicleRepo.registerVehicleSync(
                "Honda", "Civic", 2023, "Petrol (Super)", "A-1", "1500cc", "Sedan", 1000.0, null));
        Vehicle vB = runOnDbThread(() -> vehicleRepo.registerVehicleSync(
                "Suzuki", "Swift", 2022, "Petrol (Super)", "B-2", "1200cc", "Hatchback", 2000.0, null));
        Vehicle vC = runOnDbThread(() -> vehicleRepo.registerVehicleSync(
                "Toyota", "Corolla", 2024, "Diesel", "C-3", "1800cc", "Sedan", 3000.0, null));

        // 13a. Candidate created while 3 vehicles existed; B and C are archived -> 1 remains (A), auto-confirms cleanly!
        Trip cand3To1 = runOnDbThread(() -> {
            Trip t = tripRepo.startCandidateTripSync(vA.getVehicleId(), "S", System.currentTimeMillis());
            t = tripRepo.finalizeAsPendingConfirmationSync(t.getTripId(), 5.0, "E", 25.0);
            vehicleRepo.archiveVehicleSync(vB.getVehicleId());
            vehicleRepo.archiveVehicleSync(vC.getVehicleId());
            return t;
        });

        // 14. PendingTripAdapter hides dropdown selector when only 1 valid vehicle exists and confirms in 1 tap
        List<Vehicle> singleActiveList = runOnDbThread(() -> vehicleRepo.getGarageVehiclesSync());
        PendingTripAdapter singleAdapter = new PendingTripAdapter(
                Collections.singletonList(cand3To1),
                singleActiveList,
                runOnDbThread(() -> vehicleRepo.getAllVehiclesIncludingArchivedMapSync()),
                null);
        RecyclerView rv = new RecyclerView(appContext);
        rv.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(appContext));
        PendingTripAdapter.VH holder = singleAdapter.onCreateViewHolder(rv, 0);
        singleAdapter.onBindViewHolder(holder, 0);
        assertEquals(View.GONE, holder.itemView.findViewById(R.id.layoutPendingVehicleSelector).getVisibility());

        // Confirm via AutoTripPromptReceiver directly
        Intent yes13 = new Intent(appContext, AutoTripPromptReceiver.class);
        yes13.setAction(AutoTripPromptReceiver.ACTION_AUTO_YES);
        yes13.putExtra(AutoTripPromptReceiver.EXTRA_TRIP_ID, cand3To1.getTripId());
        new AutoTripPromptReceiver().onReceive(appContext, yes13);
        flushAsync();
        assertEquals(TripStatus.COMPLETED, runOnDbThread(() ->
                db.tripDao().getTripByIdSync(cand3To1.getTripId()).status));

        // 13b. Another trip created while 1 vehicle existed (A), then second vehicle restored/added before confirm -> requires explicit chooser!
        Trip cand1To2 = runOnDbThread(() -> {
            Trip t = tripRepo.startCandidateTripSync(vA.getVehicleId(), "S2", System.currentTimeMillis());
            db.vehicleDao().restoreVehicleRow(vB.getVehicleId(), System.currentTimeMillis());
            return t;
        });
        Intent yes1To2 = new Intent(appContext, AutoTripPromptReceiver.class);
        yes1To2.setAction(AutoTripPromptReceiver.ACTION_AUTO_YES);
        yes1To2.putExtra(AutoTripPromptReceiver.EXTRA_TRIP_ID, cand1To2.getTripId());
        new AutoTripPromptReceiver().onReceive(appContext, yes1To2);
        flushAsync();
        assertEquals(TripStatus.CANDIDATE, runOnDbThread(() ->
                db.tripDao().getTripByIdSync(cand1To2.getTripId()).status));

        // PendingTripAdapter now shows dropdown when 2 vehicles exist
        List<Vehicle> multiList = runOnDbThread(() -> vehicleRepo.getGarageVehiclesSync());
        PendingTripAdapter multiAdapter = new PendingTripAdapter(
                Collections.singletonList(cand1To2),
                multiList,
                runOnDbThread(() -> vehicleRepo.getAllVehiclesIncludingArchivedMapSync()),
                null);
        PendingTripAdapter.VH multiHolder = multiAdapter.onCreateViewHolder(rv, 0);
        multiAdapter.onBindViewHolder(multiHolder, 0);
        assertEquals(View.VISIBLE, multiHolder.itemView.findViewById(R.id.layoutPendingVehicleSelector).getVisibility());

        // Zero active vehicles blocks pending confirmation cleanly
        PendingTripAdapter zeroAdapter = new PendingTripAdapter(
                Collections.singletonList(cand1To2),
                Collections.emptyList(),
                runOnDbThread(() -> vehicleRepo.getAllVehiclesIncludingArchivedMapSync()),
                null);
        PendingTripAdapter.VH zeroHolder = zeroAdapter.onCreateViewHolder(rv, 0);
        zeroAdapter.onBindViewHolder(zeroHolder, 0);
        assertEquals(View.VISIBLE, zeroHolder.itemView.findViewById(R.id.tvPendingVehicleWarning).getVisibility());
        assertEquals(View.GONE, zeroHolder.itemView.findViewById(R.id.layoutPendingVehicleSelector).getVisibility());
    }

    @Test
    public void singleVehicle_15_addFuelBypassesDropdownForOneVehicleAndShowsForMultiple() throws Exception {
        Vehicle soleCar = runOnDbThread(() -> vehicleRepo.registerVehicleSync(
                "Suzuki", "Cultus", 2023, "Petrol (Super)", "LEA-99", "1000cc", "Hatchback", 15000.0, null));

        // 1 vehicle -> hides redundant dropdown & warning, pre-fills odometer & fuel type, saves cleanly
        ActivityController<AddFuelRecordActivity> acOne =
                Robolectric.buildActivity(AddFuelRecordActivity.class, new Intent(appContext, AddFuelRecordActivity.class)).setup();
        flushAsync();
        AddFuelRecordActivity oneAct = acOne.get();
        assertEquals(View.GONE, oneAct.findViewById(R.id.dropdownFuelVehicle).getVisibility());
        assertEquals(View.GONE, oneAct.findViewById(R.id.tvFuelVehicleLabel).getVisibility());
        assertEquals(View.GONE, oneAct.findViewById(R.id.cardFuelVehicleWarning).getVisibility());
        assertEquals("15000", ((EditText) oneAct.findViewById(R.id.etFuelOdometer)).getText().toString());
        assertEquals("Petrol (Super)", ((TextView) oneAct.findViewById(R.id.tvSelectedFuelGrade)).getText().toString());

        ((EditText) oneAct.findViewById(R.id.etAmountPaidPkr)).setText("3000");
        ((EditText) oneAct.findViewById(R.id.etPricePerLitre)).setText("250");
        oneAct.findViewById(R.id.btnSaveFuelExpense).performClick();
        flushAsync();
        assertEquals(1, runOnDbThread(() -> fuelRepo.getFuelHistorySync(soleCar.getVehicleId())).size());

        // Add 2nd vehicle -> dropdown becomes visible & editable
        runOnDbThread(() -> vehicleRepo.registerVehicleSync(
                "Kia", "Sportage", 2024, "Hi-Octane (97 RON)", "ISB-77", "2000cc", "SUV", 8000.0, null));
        ActivityController<AddFuelRecordActivity> acTwo =
                Robolectric.buildActivity(AddFuelRecordActivity.class, new Intent(appContext, AddFuelRecordActivity.class)).setup();
        flushAsync();
        AddFuelRecordActivity twoAct = acTwo.get();
        assertEquals(View.VISIBLE, twoAct.findViewById(R.id.dropdownFuelVehicle).getVisibility());
        assertEquals(View.VISIBLE, twoAct.findViewById(R.id.tvFuelVehicleLabel).getVisibility());
    }

    // -------------------------------------------------------------------------
    // PART 2 — KEYBOARD / WINDOWINSETS / FORM SCROLLABILITY TESTS
    // -------------------------------------------------------------------------

    @Test
    public void keyboard_16_17_18_19_20_imeInsetsResizeRootHideBottomNavAndScrollForms() throws Exception {
        Vehicle soleCar = runOnDbThread(() -> vehicleRepo.registerVehicleSync(
                "Honda", "City", 2024, "Petrol (Super)", "KHI-88", "1500cc", "Sedan", 12000.0, null));
        assertNotNull(soleCar);

        // 16, 17, 18: AddFuelRecordActivity has weighted scrollable ScrollView containing bottom fields & Save button,
        // and root applies IME bottom inset padding when keyboard opens, restoring when dismissed.
        ActivityController<AddFuelRecordActivity> fuelAc =
                Robolectric.buildActivity(AddFuelRecordActivity.class, new Intent(appContext, AddFuelRecordActivity.class)).setup();
        flushAsync();
        AddFuelRecordActivity fuelAct = fuelAc.get();
        View fuelRoot = fuelAct.findViewById(R.id.addFuelRoot);
        ScrollView fuelScroll = fuelAct.findViewById(R.id.scrollAddFuel);
        assertNotNull(fuelScroll);
        assertNotNull(fuelScroll.findViewById(R.id.etPetrolStation));
        assertNotNull(fuelScroll.findViewById(R.id.etFuelDateTime));
        assertNotNull(fuelScroll.findViewById(R.id.btnSaveFuelExpense));

        WindowInsetsCompat imeOpen = new WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, 48, 0, 24))
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, 620))
                .setVisible(WindowInsetsCompat.Type.ime(), true)
                .build();
        ViewCompat.dispatchApplyWindowInsets(fuelRoot, imeOpen);
        assertEquals(620, fuelRoot.getPaddingBottom());

        WindowInsetsCompat imeClosed = new WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, 48, 0, 24))
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, 0))
                .setVisible(WindowInsetsCompat.Type.ime(), false)
                .build();
        ViewCompat.dispatchApplyWindowInsets(fuelRoot, imeClosed);
        assertEquals(24, fuelRoot.getPaddingBottom());

        // 19: VehicleSetupActivity has weighted ScrollView containing odometer & Continue button + IME insets resize
        ActivityController<VehicleSetupActivity> setupAc =
                Robolectric.buildActivity(VehicleSetupActivity.class, new Intent(appContext, VehicleSetupActivity.class)).setup();
        VehicleSetupActivity setupAct = setupAc.get();
        View setupRoot = setupAct.findViewById(R.id.setupRoot);
        ScrollView setupScroll = setupAct.findViewById(R.id.scrollVehicleSetup);
        assertNotNull(setupScroll);
        assertNotNull(setupScroll.findViewById(R.id.etOdometer));
        assertNotNull(setupScroll.findViewById(R.id.btnContinueSetup));
        ViewCompat.dispatchApplyWindowInsets(setupRoot, imeOpen);
        assertEquals(620, setupRoot.getPaddingBottom());
        ViewCompat.dispatchApplyWindowInsets(setupRoot, imeClosed);
        assertEquals(24, setupRoot.getPaddingBottom());

        // 20: MainActivity AI Assistant tab keeps input + send button usable and hides bottom nav while IME is open
        Intent aiIntent = new Intent(appContext, MainActivity.class);
        aiIntent.putExtra(Constants.EXTRA_TARGET_TAB, Constants.TAB_AI);
        ActivityController<MainActivity> mainAc = Robolectric.buildActivity(MainActivity.class, aiIntent).setup();
        flushAsync();
        MainActivity mainAct = mainAc.get();
        View mainRoot = mainAct.findViewById(R.id.main);
        View bottomNav = mainAct.findViewById(R.id.bottomNavRoot);
        assertNotNull(mainAct.findViewById(R.id.etAiMessage));
        assertNotNull(mainAct.findViewById(R.id.btnAiSend));

        ViewCompat.dispatchApplyWindowInsets(mainRoot, imeOpen);
        assertEquals(620, mainRoot.getPaddingBottom());
        assertEquals(View.GONE, bottomNav.getVisibility());

        ViewCompat.dispatchApplyWindowInsets(mainRoot, imeClosed);
        assertEquals(24, mainRoot.getPaddingBottom());
        assertEquals(View.VISIBLE, bottomNav.getVisibility());

        // Expense dialog layout is wrapped in ScrollView so description/amount/buttons scroll inside dialog
        View expDialogRoot = LayoutInflater.from(mainAct).inflate(R.layout.dialog_add_expense, null);
        assertTrue(expDialogRoot instanceof ScrollView);
        assertNotNull(expDialogRoot.findViewById(R.id.etExpDescription));
        assertNotNull(expDialogRoot.findViewById(R.id.etExpAmount));
        assertNotNull(expDialogRoot.findViewById(R.id.btnExpSave));
    }
}
