package com.example.pitstoppro;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.app.PendingIntent;
import android.content.Intent;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;

import com.example.pitstoppro.adapter.PendingTripAdapter;
import com.example.pitstoppro.adapter.VehicleChoiceAdapter;
import com.example.pitstoppro.boundary.AddFuelRecordActivity;
import com.example.pitstoppro.boundary.AutoTripVehicleConfirmationActivity;
import com.example.pitstoppro.control.TripTrackingController;
import com.example.pitstoppro.control.VehicleAssociationPolicy;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.local.entity.ExpenseEntity;
import com.example.pitstoppro.data.local.entity.FuelRecordEntity;
import com.example.pitstoppro.data.local.entity.PetrolStationEntity;
import com.example.pitstoppro.data.local.entity.TripEntity;
import com.example.pitstoppro.data.repository.FuelRepository;
import com.example.pitstoppro.data.repository.MaintenanceRepository;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.SettingsRepository;
import com.example.pitstoppro.data.repository.TripRepository;
import com.example.pitstoppro.data.repository.VehicleRepository;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.entity.PendingStationEvent;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.TripStatus;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.service.AutoTripPromptReceiver;
import com.example.pitstoppro.service.NotificationHelper;
import com.example.pitstoppro.service.StationLookupProvider;
import com.example.pitstoppro.service.StationPromptActionReceiver;
import com.example.pitstoppro.utils.Constants;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowPendingIntent;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * End-to-end persistence and UI tests verifying multi-vehicle (Vehicle A, B, C) association,
 * explicit confirmation, active trip locking, petrol station attribution, stationId linkage,
 * transactional trip reassignment, archived vehicle safety, and cross-vehicle isolation.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class MultiVehicleAssociationRoomTest {
    private Application appContext;
    private PitStopDatabase db;
    private VehicleRepository vehicleRepo;
    private TripRepository tripRepo;
    private FuelRepository fuelRepo;
    private MaintenanceRepository maintenanceRepo;
    private SettingsRepository settingsRepo;

    private Vehicle vehicleA;
    private Vehicle vehicleB;
    private Vehicle vehicleC;

    @Before
    public void setUp() throws Exception {
        appContext = ApplicationProvider.getApplicationContext();
        RepositoryProvider.init(appContext);
        RepositoryProvider provider = RepositoryProvider.get();
        db = provider.getDatabase();
        vehicleRepo = provider.getVehicles();
        tripRepo = provider.getTrips();
        fuelRepo = provider.getFuel();
        maintenanceRepo = provider.getMaintenance();
        settingsRepo = provider.getSettings();

        runOnDbThread(() -> {
            db.wipeAllUserData();
            settingsRepo.clearAll();

            vehicleA = vehicleRepo.registerVehicleSync(
                    "Honda", "Civic", 2023, "Petrol (Super)", "LEA-101", "1500cc", "Sedan", 10000.0, null);
            vehicleB = vehicleRepo.registerVehicleSync(
                    "Suzuki", "Swift", 2022, "Hi-Octane (97 RON)", "LHR-202", "1200cc", "Hatchback", 20000.0, null);
            vehicleC = vehicleRepo.registerVehicleSync(
                    "Toyota", "Corolla", 2024, "Diesel", "ISB-303", "1800cc", "Sedan", 30000.0, null);

            // Default active selection = Vehicle A
            vehicleRepo.selectActiveVehicleSync(vehicleA.getVehicleId());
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

    private double currentOdo(long vehicleId) throws Exception {
        return runOnDbThread(() -> db.vehicleDao().getVehicleByIdIncludingArchivedSync(vehicleId).currentOdometerKm);
    }

    // -------------------------------------------------------------------------
    // TEST GROUP A — AUTOMATIC DRIVING
    // -------------------------------------------------------------------------

    @Test
    public void groupA_test1And5_candidateSuggestedUnderA_userSelectsBOnConfirmationScreen_onlyBCredited()
            throws Exception {
        Trip candidate = runOnDbThread(() -> {
            Trip t = tripRepo.startCandidateTripSync(vehicleA.getVehicleId(), "Home", System.currentTimeMillis() - 60_000L);
            tripRepo.appendSampleSync(t.getTripId(), 31.5204, 74.3587, 35.0, 6f, System.currentTimeMillis() - 30_000L, true);
            tripRepo.updateProvisionalTripProgressSync(t.getTripId(), 12.5, 35.0);
            return t;
        });

        // Odometer unchanged while unconfirmed
        assertEquals(10000.0, currentOdo(vehicleA.getVehicleId()), 0.001);
        assertEquals(20000.0, currentOdo(vehicleB.getVehicleId()), 0.001);

        Intent intent = new Intent(appContext, AutoTripVehicleConfirmationActivity.class);
        intent.putExtra(Constants.EXTRA_TRIP_ID, candidate.getTripId());
        ActivityController<AutoTripVehicleConfirmationActivity> controller =
                Robolectric.buildActivity(AutoTripVehicleConfirmationActivity.class, intent).setup();
        flushAsync();

        AutoTripVehicleConfirmationActivity activity = controller.get();
        RecyclerView rv = activity.findViewById(R.id.rvConfirmVehicleChoices);
        VehicleChoiceAdapter adapter = (VehicleChoiceAdapter) rv.getAdapter();
        assertNotNull(adapter);
        // Entering screen must NOT auto-select suggested vehicle A
        assertEquals(-1L, adapter.getSelectedVehicleId());

        rv.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY));
        rv.layout(0, 0, 1080, 1920);

        // User selects Vehicle B (Suzuki Swift) via adapter click
        int bPos = -1;
        for (int i = 0; i < rv.getChildCount(); i++) {
            RecyclerView.ViewHolder vh = rv.findViewHolderForAdapterPosition(i);
            TextView tvTitle = vh != null ? vh.itemView.findViewById(R.id.tvChoiceVehicleTitle) : null;
            if (tvTitle != null && tvTitle.getText().toString().contains("Suzuki Swift")) {
                bPos = i;
                vh.itemView.performClick();
                break;
            }
        }
        assertTrue("Expected Suzuki Swift row in confirmation list", bPos >= 0);
        assertEquals(vehicleB.getVehicleId(), adapter.getSelectedVehicleId());

        activity.findViewById(R.id.btnConfirmTripWithVehicle).performClick();
        flushAsync();

        // Since TripTrackingService isn't actively running in Robolectric activity test,
        // confirming via AutoTripVehicleConfirmationActivity completes the trip directly on Vehicle B
        // (and idempotent re-completion adds zero extra distance). Also test live candidate promotion (CANDIDATE -> ACTIVE).
        runOnDbThread(() -> {
            TripEntity confirmed = db.tripDao().getTripByIdSync(candidate.getTripId());
            assertEquals(vehicleB.getVehicleId(), confirmed.vehicleId);
            assertEquals(TripStatus.COMPLETED, confirmed.status);
            assertTrue(confirmed.odometerApplied);
            assertEquals(1, db.tripDao().getAcceptedSamplesForTripSync(candidate.getTripId()).size());
            tripRepo.completeTripSync(candidate.getTripId(), 12.5, "Office", 35.0);

            Trip liveCand = tripRepo.startCandidateTripSync(vehicleA.getVehicleId(), "GPS Origin", System.currentTimeMillis());
            tripRepo.appendSampleSync(liveCand.getTripId(), 31.521, 74.359, 40.0, 5f, System.currentTimeMillis(), true);
            TripRepository.TripConfirmationResult liveRes =
                    tripRepo.reassignAndPromoteCandidateToActiveSync(liveCand.getTripId(), vehicleB.getVehicleId());
            assertTrue(liveRes.success);
            assertEquals(TripStatus.ACTIVE, liveRes.trip.getStatus());
            assertEquals(vehicleB.getVehicleId(), liveRes.trip.getVehicleId());
            assertEquals(20012.5, liveRes.trip.getBeforeOdometerKm(), 0.001);
            assertFalse(liveRes.trip.isOdometerApplied());
            assertEquals(1, db.tripDao().getAcceptedSamplesForTripSync(liveCand.getTripId()).size());
            tripRepo.deleteTripSync(liveCand.getTripId());
            return null;
        });

        assertEquals(10000.0, currentOdo(vehicleA.getVehicleId()), 0.001);
        assertEquals(20012.5, currentOdo(vehicleB.getVehicleId()), 0.001);
        assertEquals(30000.0, currentOdo(vehicleC.getVehicleId()), 0.001);
        assertEquals(0, runOnDbThread(() -> tripRepo.getTripsForVehicleSync(vehicleA.getVehicleId(), "All")).size());
        assertEquals(1, runOnDbThread(() -> tripRepo.getTripsForVehicleSync(vehicleB.getVehicleId(), "All")).size());
    }

    @Test
    public void groupA_test2_singleNonArchivedVehicleRetainsOneTapConfirmation() throws Exception {
        runOnDbThread(() -> {
            vehicleRepo.archiveVehicleSync(vehicleB.getVehicleId());
            vehicleRepo.archiveVehicleSync(vehicleC.getVehicleId());
            return null;
        });

        int count = runOnDbThread(() -> vehicleRepo.getGarageVehiclesSync().size());
        assertEquals(1, count);
        assertTrue(VehicleAssociationPolicy.canOneTapConfirm(count));
        assertFalse(VehicleAssociationPolicy.requiresExplicitVehicleSelection(count));

        NotificationHelper.NotificationPostResult post = NotificationHelper.dispatchAutoDrivePrompt(
                55L, vehicleA.getDisplayName(), count, true, true, true, 4,
                (id, ch, title, msg, actions) -> {
                    assertEquals(NotificationHelper.AUTO_DRIVE_PROMPT_TITLE, title);
                    assertEquals(NotificationHelper.ACTION_LABEL_YES, actions[0]);
                });
        assertTrue(post.posted);

        Trip candidate = runOnDbThread(() -> {
            Trip t = tripRepo.startCandidateTripSync(vehicleA.getVehicleId(), "Start", System.currentTimeMillis());
            return tripRepo.finalizeAsPendingConfirmationSync(t.getTripId(), 8.0, "End", 30.0);
        });
        TripRepository.TripConfirmationResult res = runOnDbThread(
                () -> tripRepo.confirmPendingTripForVehicleSync(candidate.getTripId(), vehicleA.getVehicleId()));
        assertTrue(res.success);
        assertEquals(10008.0, currentOdo(vehicleA.getVehicleId()), 0.001);
    }

    @Test
    public void groupA_test3_multipleVehiclesGenericYesDoesNotAutoConfirmSuggestedVehicle() throws Exception {
        Trip candidate = runOnDbThread(() ->
                tripRepo.startCandidateTripSync(vehicleA.getVehicleId(), "Origin", System.currentTimeMillis()));

        // Multi-vehicle notification uses "Choose Vehicle" rather than generic immediate confirm
        NotificationHelper.NotificationPostResult post = NotificationHelper.dispatchAutoDrivePrompt(
                candidate.getTripId(), vehicleA.getDisplayName(), 3, true, true, true, 4,
                (id, ch, title, msg, actions) -> {
                    assertEquals(NotificationHelper.AUTO_DRIVE_MULTI_VEHICLE_TITLE, title);
                    assertEquals(NotificationHelper.ACTION_LABEL_CHOOSE_VEHICLE, actions[0]);
                });
        assertTrue(post.posted);

        // Even if ACTION_AUTO_YES arrives via receiver, multi-vehicle policy launches chooser without confirming
        AutoTripPromptReceiver receiver = new AutoTripPromptReceiver();
        Intent yesIntent = new Intent(appContext, AutoTripPromptReceiver.class);
        yesIntent.setAction(AutoTripPromptReceiver.ACTION_AUTO_YES);
        yesIntent.putExtra(AutoTripPromptReceiver.EXTRA_TRIP_ID, candidate.getTripId());
        receiver.onReceive(appContext, yesIntent);
        flushAsync();

        TripEntity stillCandidate = runOnDbThread(() -> db.tripDao().getTripByIdSync(candidate.getTripId()));
        assertEquals(TripStatus.CANDIDATE, stillCandidate.status);
        assertFalse(stillCandidate.odometerApplied);
        Intent nextStarted = ((ShadowApplication) Shadow.extract(appContext)).getNextStartedActivity();
        assertNotNull(nextStarted);
        assertEquals(AutoTripVehicleConfirmationActivity.class.getName(), nextStarted.getComponent().getClassName());
    }

    @Test
    public void groupA_test4_archivedSuggestedVehicleShowsWarningAndRequiresValidSelection() throws Exception {
        Trip candidate = runOnDbThread(() -> {
            Trip t = tripRepo.startCandidateTripSync(vehicleA.getVehicleId(), "Origin", System.currentTimeMillis());
            t = tripRepo.finalizeAsPendingConfirmationSync(t.getTripId(), 9.0, "Dest", 40.0);
            vehicleRepo.archiveVehicleSync(vehicleA.getVehicleId());
            return t;
        });

        // Attempting to confirm against archived Vehicle A must fail cleanly
        TripRepository.TripConfirmationResult archivedRes = runOnDbThread(
                () -> tripRepo.confirmPendingTripForVehicleSync(candidate.getTripId(), vehicleA.getVehicleId()));
        assertFalse(archivedRes.success);
        assertEquals(VehicleAssociationPolicy.VehicleValidationStatus.ARCHIVED, archivedRes.vehicleStatus);
        assertEquals(10000.0, currentOdo(vehicleA.getVehicleId()), 0.001);

        // Opening confirmation screen shows warning banner
        Intent intent = new Intent(appContext, AutoTripVehicleConfirmationActivity.class);
        intent.putExtra(Constants.EXTRA_TRIP_ID, candidate.getTripId());
        ActivityController<AutoTripVehicleConfirmationActivity> controller =
                Robolectric.buildActivity(AutoTripVehicleConfirmationActivity.class, intent).setup();
        flushAsync();
        View warningCard = controller.get().findViewById(R.id.cardAutoConfirmWarning);
        assertEquals(View.VISIBLE, warningCard.getVisibility());

        // Choosing valid Vehicle B succeeds cleanly
        TripRepository.TripConfirmationResult validRes = runOnDbThread(
                () -> tripRepo.confirmPendingTripForVehicleSync(candidate.getTripId(), vehicleB.getVehicleId()));
        assertTrue(validRes.success);
        assertEquals(vehicleB.getVehicleId(), validRes.trip.getVehicleId());
        assertEquals(20009.0, currentOdo(vehicleB.getVehicleId()), 0.001);
        assertEquals(10000.0, currentOdo(vehicleA.getVehicleId()), 0.001);
    }

    @Test
    public void groupA_test6And7_laterKeepsPendingRecoverableAndConfirmAppliesOnceNoDuplicates()
            throws Exception {
        Trip pending = runOnDbThread(() -> {
            Trip t = tripRepo.startCandidateTripSync(vehicleA.getVehicleId(), "Start", System.currentTimeMillis());
            return tripRepo.finalizeAsPendingConfirmationSync(t.getTripId(), 14.0, "Stop", 38.0);
        });

        // Tap Later
        AutoTripPromptReceiver receiver = new AutoTripPromptReceiver();
        Intent later = new Intent(appContext, AutoTripPromptReceiver.class);
        later.setAction(AutoTripPromptReceiver.ACTION_AUTO_LATER);
        later.putExtra(AutoTripPromptReceiver.EXTRA_TRIP_ID, pending.getTripId());
        receiver.onReceive(appContext, later);
        flushAsync();

        // Still recoverable across all vehicles even when C is active
        runOnDbThread(() -> {
            vehicleRepo.selectActiveVehicleSync(vehicleC.getVehicleId());
            return null;
        });
        List<Trip> allPending = runOnDbThread(() -> tripRepo.getAllPendingTripsSync());
        assertEquals(1, allPending.size());
        assertEquals(pending.getTripId(), allPending.get(0).getTripId());

        // Confirm from Pending UI for B, then simulate duplicate confirm tap — odometer applies only once!
        TripRepository.TripConfirmationResult first = runOnDbThread(
                () -> tripRepo.confirmPendingTripForVehicleSync(pending.getTripId(), vehicleB.getVehicleId()));
        TripRepository.TripConfirmationResult second = runOnDbThread(
                () -> tripRepo.confirmPendingTripForVehicleSync(pending.getTripId(), vehicleB.getVehicleId()));
        assertTrue(first.success);
        assertTrue(second.success);
        assertEquals(20014.0, currentOdo(vehicleB.getVehicleId()), 0.001);
        assertEquals(10000.0, currentOdo(vehicleA.getVehicleId()), 0.001);
        assertEquals(30000.0, currentOdo(vehicleC.getVehicleId()), 0.001);
        assertEquals(1, runOnDbThread(() -> tripRepo.getTripsForVehicleSync(vehicleB.getVehicleId(), "All")).size());
    }

    // -------------------------------------------------------------------------
    // TEST GROUP B — ACTIVE TRIP LOCKING (AUTO + MANUAL)
    // -------------------------------------------------------------------------

    @Test
    public void groupB_test8To11_activeAutoAndManualTripsStayLockedAcrossVehicleSwitch() throws Exception {
        // Auto candidate confirmed for B while A was selected
        Trip autoTrip = runOnDbThread(() -> {
            Trip cand = tripRepo.startCandidateTripSync(vehicleA.getVehicleId(), "Origin", System.currentTimeMillis());
            TripRepository.TripConfirmationResult res =
                    tripRepo.reassignAndPromoteCandidateToActiveSync(cand.getTripId(), vehicleB.getVehicleId());
            assertTrue(res.success);
            // Switch selected vehicle to C mid-trip
            vehicleRepo.selectActiveVehicleSync(vehicleC.getVehicleId());
            assertEquals(vehicleC.getVehicleId(), vehicleRepo.getActiveVehicleSync().getVehicleId());
            assertEquals(vehicleC.getVehicleId(), settingsRepo.getMonitoringVehicleId());
            // Finalize the in-progress trip
            return tripRepo.completeTripSync(cand.getTripId(), 18.0, "End", 42.0);
        });

        assertEquals(vehicleB.getVehicleId(), autoTrip.getVehicleId());
        assertEquals(20018.0, currentOdo(vehicleB.getVehicleId()), 0.001);
        assertEquals(10000.0, currentOdo(vehicleA.getVehicleId()), 0.001);
        assertEquals(30000.0, currentOdo(vehicleC.getVehicleId()), 0.001);

        // Next candidate defaults to C (latest selected vehicle)
        Trip nextCandidate = runOnDbThread(() ->
                tripRepo.startCandidateTripSync(
                        vehicleRepo.getActiveVehicleSync().getVehicleId(), "Next", System.currentTimeMillis()));
        assertEquals(vehicleC.getVehicleId(), nextCandidate.getVehicleId());

        // Repeat locking assertion for explicit Manual GPS trip started under B then switched to A mid-trip
        Trip manualTrip = runOnDbThread(() -> {
            Trip m = tripRepo.startTripSync(vehicleB.getVehicleId(), TripRepository.SOURCE_MANUAL_GPS, "Manual Start");
            vehicleRepo.selectActiveVehicleSync(vehicleA.getVehicleId());
            return tripRepo.completeTripSync(m.getTripId(), 7.0, "Manual End", 32.0);
        });
        assertEquals(vehicleB.getVehicleId(), manualTrip.getVehicleId());
        assertEquals(20025.0, currentOdo(vehicleB.getVehicleId()), 0.001);
        assertEquals(10000.0, currentOdo(vehicleA.getVehicleId()), 0.001);
        assertEquals(30000.0, currentOdo(vehicleC.getVehicleId()), 0.001);
    }

    // -------------------------------------------------------------------------
    // TEST GROUP C — PETROL STATION ATTRIBUTION, PROCESS DEATH & stationId
    // -------------------------------------------------------------------------

    @Test
    public void groupC_test12To20_stationEventAttributionSelectorSwitchProcessDeathArchiveAndStationId()
            throws Exception {
        // Insert a known PetrolStationEntity row in Room
        long knownStationDbId = runOnDbThread(() -> {
            PetrolStationEntity st = new PetrolStationEntity();
            st.placeId = "osm:node:987654";
            st.name = "PSO F-7 Markaz";
            st.latitude = 33.7215;
            st.longitude = 73.0561;
            st.address = "F-7 Markaz, Islamabad";
            st.stationId = db.petrolStationDao().upsertStation(st);
            return st.stationId;
        });

        // 12. Confirmed trip belongs to B while active selection is A -> station context resolves B + notification names Vehicle B
        VehicleAssociationPolicy.StationVehicleContext activeCtx = VehicleAssociationPolicy.resolveStationEventVehicle(
                true, 501L, vehicleB.getVehicleId(), vehicleB.getDisplayName(),
                false, -1L, -1L, "");
        assertEquals(vehicleB.getVehicleId(), activeCtx.vehicleId);
        StationLookupProvider.StationInfo stationInfo = new StationLookupProvider.StationInfo(
                "osm:node:987654", "PSO F-7 Markaz", "PSO", 33.7215, 73.0561, "Islamabad", 12.0, "F-7");
        NotificationHelper.dispatchStationPrompt(
                stationInfo, vehicleB.getDisplayName(), true, true, true, 4,
                (id, ch, title, msg, actions) -> {
                    assertTrue(msg.contains("Vehicle: " + vehicleB.getDisplayName()));
                    assertEquals(NotificationHelper.STATION_ACTION_YES_LOG, actions[0]);
                });

        // 15. Active trip finalized BEFORE dwell fires -> post-trip station watch still preserves B!
        VehicleAssociationPolicy.StationVehicleContext postTripCtx = VehicleAssociationPolicy.resolveStationEventVehicle(
                false, -1L, -1L, "",
                true, 501L, vehicleB.getVehicleId(), vehicleB.getDisplayName());
        assertEquals(501L, postTripCtx.tripId);
        assertEquals(vehicleB.getVehicleId(), postTripCtx.vehicleId);

        // Save PendingStationEvent + StationWatch context & verify survival across new SettingsRepository (16 & 17)
        PendingStationEvent ev = new PendingStationEvent(
                "evt_501", knownStationDbId, "osm:node:987654", "PSO F-7 Markaz",
                33.7215, 73.0561, vehicleB.getVehicleId(), vehicleB.getDisplayName(), 501L, 1_700_000_000_000L, false);
        settingsRepo.savePendingStationEvent(ev);
        settingsRepo.setStationWatchContext(501L, vehicleB.getVehicleId(), vehicleB.getDisplayName());
        settingsRepo.markPendingStationSnoozed("osm:node:987654", true); // simulates Later snooze

        SettingsRepository freshAfterProcessDeath = new SettingsRepository(appContext);
        PendingStationEvent recovered = freshAfterProcessDeath.getPendingStationEvent();
        assertNotNull(recovered);
        assertEquals(vehicleB.getVehicleId(), recovered.vehicleId);
        assertEquals(501L, recovered.tripId);
        assertEquals(Long.valueOf(knownStationDbId), recovered.stationId);
        assertTrue(recovered.snoozed);
        assertEquals(vehicleB.getVehicleId(), freshAfterProcessDeath.getStationWatchVehicleId());

        // 13. Launch AddFuelRecordActivity from station prompt -> preselects B & saves to B with known stationId
        Intent fuelIntentB = NotificationHelper.buildStationFuelIntent(appContext, stationInfo, ev);
        ActivityController<AddFuelRecordActivity> acB =
                Robolectric.buildActivity(AddFuelRecordActivity.class, fuelIntentB).setup();
        flushAsync();
        AddFuelRecordActivity actB = acB.get();
        assertNotNull(actB.getSelectedVehicle());
        assertEquals(vehicleB.getVehicleId(), actB.getSelectedVehicle().getVehicleId());
        assertEquals("20000", ((EditText) actB.findViewById(R.id.etFuelOdometer)).getText().toString());
        ((EditText) actB.findViewById(R.id.etAmountPaidPkr)).setText("5000");
        ((EditText) actB.findViewById(R.id.etPricePerLitre)).setText("250");
        ((EditText) actB.findViewById(R.id.etFuelOdometer)).setText("20150");
        actB.findViewById(R.id.btnSaveFuelExpense).performClick();
        flushAsync();

        List<FuelRecordEntity> bFuels = runOnDbThread(() -> db.fuelDao().getAllFuelRecordsSync());
        assertEquals(1, bFuels.size());
        assertEquals(vehicleB.getVehicleId(), bFuels.get(0).vehicleId);
        assertEquals(Long.valueOf(knownStationDbId), bFuels.get(0).stationId);
        assertEquals(20150.0, currentOdo(vehicleB.getVehicleId()), 0.001);
        assertEquals(10000.0, currentOdo(vehicleA.getVehicleId()), 0.001);
        assertNull(settingsRepo.getPendingStationEvent()); // deliberately cleared after submission

        // 14. Re-open station prompt for B, switch selector B -> C, submit -> goes strictly to C, B untouched!
        PendingStationEvent ev2 = new PendingStationEvent(
                "evt_502", knownStationDbId, "osm:node:987654", "PSO F-7 Markaz",
                33.7215, 73.0561, vehicleB.getVehicleId(), vehicleB.getDisplayName(), 502L, 1_700_000_100_000L, false);
        settingsRepo.savePendingStationEvent(ev2);
        ActivityController<AddFuelRecordActivity> acC =
                Robolectric.buildActivity(AddFuelRecordActivity.class,
                        NotificationHelper.buildStationFuelIntent(appContext, stationInfo, ev2)).setup();
        flushAsync();
        AddFuelRecordActivity actC = acC.get();
        actC.selectVehicleForFuelEntry(vehicleC);
        ((EditText) actC.findViewById(R.id.etAmountPaidPkr)).setText("6000");
        ((EditText) actC.findViewById(R.id.etPricePerLitre)).setText("300");
        ((EditText) actC.findViewById(R.id.etFuelOdometer)).setText("30200");
        actC.findViewById(R.id.btnSaveFuelExpense).performClick();
        flushAsync();

        assertEquals(20150.0, currentOdo(vehicleB.getVehicleId()), 0.001);
        assertEquals(30200.0, currentOdo(vehicleC.getVehicleId()), 0.001);
        assertEquals(1, runOnDbThread(() -> fuelRepo.getFuelHistorySync(vehicleC.getVehicleId())).size());
        assertEquals(1, runOnDbThread(() -> db.expenseDao().getExpensesForVehicleSync(vehicleC.getVehicleId())).size());

        // 18. Archive station event vehicle (B) before opening AddFuelRecordActivity -> shows warning, does NOT silently pick A/C
        runOnDbThread(() -> {
            vehicleRepo.archiveVehicleSync(vehicleB.getVehicleId());
            return null;
        });
        ActivityController<AddFuelRecordActivity> acArchived =
                Robolectric.buildActivity(AddFuelRecordActivity.class,
                        NotificationHelper.buildStationFuelIntent(appContext, stationInfo, ev)).setup();
        flushAsync();
        AddFuelRecordActivity actArch = acArchived.get();
        assertNull(actArch.getSelectedVehicle());
        assertEquals(View.VISIBLE, actArch.findViewById(R.id.cardFuelVehicleWarning).getVisibility());

        // 19 & 20. Open Add Fuel manually (no station context) -> defaults to active (A), editable, unknown station stores stationId = null
        ActivityController<AddFuelRecordActivity> acManual =
                Robolectric.buildActivity(AddFuelRecordActivity.class, new Intent(appContext, AddFuelRecordActivity.class)).setup();
        flushAsync();
        AddFuelRecordActivity actManual = acManual.get();
        assertNotNull(actManual.getSelectedVehicle());
        assertEquals(vehicleA.getVehicleId(), actManual.getSelectedVehicle().getVehicleId());
        assertEquals(View.GONE, actManual.findViewById(R.id.cardStationPrefill).getVisibility());
        ((EditText) actManual.findViewById(R.id.etAmountPaidPkr)).setText("2500");
        ((EditText) actManual.findViewById(R.id.etPricePerLitre)).setText("250");
        ((EditText) actManual.findViewById(R.id.etPetrolStation)).setText("Neighborhood Pump");
        actManual.findViewById(R.id.btnSaveFuelExpense).performClick();
        flushAsync();

        List<FuelRecordEntity> allFuels = runOnDbThread(() -> db.fuelDao().getAllFuelRecordsSync());
        FuelRecordEntity manualFuel = allFuels.get(allFuels.size() - 1);
        assertEquals(vehicleA.getVehicleId(), manualFuel.vehicleId);
        assertNull(manualFuel.stationId);
    }

    // -------------------------------------------------------------------------
    // TEST GROUP D — REASSIGNMENT & ODOMETER ISOLATION
    // -------------------------------------------------------------------------

    @Test
    public void groupD_test21To24_reassignCompletedTripRecalculatesBothVehiclesAndIsolatesMaintenance()
            throws Exception {
        long t1Id = runOnDbThread(() -> {
            Trip t1 = tripRepo.addManualTripSync(vehicleA.getVehicleId(), 50.0, "S1", "E1", 40);
            tripRepo.appendSampleSync(t1.getTripId(), 31.50, 74.30, 40.0, 5f, System.currentTimeMillis(), true);
            tripRepo.addManualTripSync(vehicleA.getVehicleId(), 20.0, "S2", "E2", 20);
            tripRepo.addManualTripSync(vehicleB.getVehicleId(), 30.0, "B1", "B2", 25);
            return t1.getTripId();
        });
        assertEquals(10070.0, currentOdo(vehicleA.getVehicleId()), 0.001);
        assertEquals(20030.0, currentOdo(vehicleB.getVehicleId()), 0.001);

        // Configure maintenance on both A and B cleanly near thresholds
        MaintenanceItem maintA = runOnDbThread(() -> maintenanceRepo.createItemSync(
                vehicleA.getVehicleId(), "Oil Filter A", 100.0, 20.0, 10000.0, null, null));
        MaintenanceItem maintB = runOnDbThread(() -> maintenanceRepo.createItemSync(
                vehicleB.getVehicleId(), "Brake Pad B", 75.0, 20.0, 20000.0, null, null));
        assertNotNull(maintA);
        assertNotNull(maintB);

        // 21. Reassign t1 (50 km) from A to B
        TripRepository.TripReassignmentResult reassign = runOnDbThread(
                () -> tripRepo.reassignTripVehicleSync(t1Id, vehicleB.getVehicleId()));
        assertTrue(reassign.success);
        assertEquals(vehicleB.getVehicleId(), reassign.updatedTrip.getVehicleId());
        assertEquals(10020.0, currentOdo(vehicleA.getVehicleId()), 0.001);
        assertEquals(20080.0, currentOdo(vehicleB.getVehicleId()), 0.001);
        assertEquals(30000.0, currentOdo(vehicleC.getVehicleId()), 0.001);
        // Route samples preserved on the reassigned trip!
        assertEquals(1, runOnDbThread(() -> tripRepo.getAcceptedSamplesForTripSync(t1Id)).size());

        // 24. Maintenance evaluation isolated per vehicle: B crossed 20075 overdue; A dropped back to ON_TRACK
        MaintenanceItem refreshedA = runOnDbThread(() -> maintenanceRepo.getItemByIdSync(maintA.getItemId()));
        MaintenanceItem refreshedB = runOnDbThread(() -> maintenanceRepo.getItemByIdSync(maintB.getItemId()));
        assertEquals(MaintenanceStatus.ON_TRACK, refreshedA.getStatus());
        assertEquals(MaintenanceStatus.OVERDUE, refreshedB.getStatus());

        // 22. Attempting to reassign an ACTIVE trip is rejected
        Trip activeTrip = runOnDbThread(() -> tripRepo.startTripSync(
                vehicleA.getVehicleId(), TripRepository.SOURCE_MANUAL_GPS, "Active Start"));
        TripRepository.TripReassignmentResult activeReject = runOnDbThread(
                () -> tripRepo.reassignTripVehicleSync(activeTrip.getTripId(), vehicleC.getVehicleId()));
        assertFalse(activeReject.success);

        // 23. Deleting t1 after reassignment recalculates only B, leaving A & C untouched
        assertTrue(runOnDbThread(() -> tripRepo.deleteTripSync(t1Id)));
        assertEquals(20030.0, currentOdo(vehicleB.getVehicleId()), 0.001);
        assertEquals(10020.0, currentOdo(vehicleA.getVehicleId()), 0.001);
        assertEquals(30000.0, currentOdo(vehicleC.getVehicleId()), 0.001);
    }

    // -------------------------------------------------------------------------
    // TEST GROUP E — UI, PENDING TRIPS VISIBILITY & PENDINGINTENT ISOLATION
    // -------------------------------------------------------------------------

    @Test
    public void groupE_test25To29_vehiclePickerFilteringPendingIntentIsolationDynamicFuelAndCrossVehiclePending()
            throws Exception {
        // 25. Non-archived picker excludes archived C while keeping A and B
        runOnDbThread(() -> {
            vehicleRepo.archiveVehicleSync(vehicleC.getVehicleId());
            return null;
        });
        List<Vehicle> pickerVehicles = runOnDbThread(() -> vehicleRepo.getGarageVehiclesSync());
        assertEquals(2, pickerVehicles.size());
        for (Vehicle v : pickerVehicles) {
            assertNotEquals(vehicleC.getVehicleId(), v.getVehicleId());
        }

        // Unarchive C back for full 3-vehicle assertions
        runOnDbThread(() -> {
            db.vehicleDao().restoreVehicleRow(vehicleC.getVehicleId(), System.currentTimeMillis());
            return null;
        });

        // 26 & 27. Notification PendingIntents for trip 101 and trip 102 carry distinct Data URIs & trip IDs
        PendingIntent pi101 = NotificationHelper.buildPromptActionPendingIntent(
                appContext, AutoTripPromptReceiver.ACTION_AUTO_YES, 101L, 4601, 1001);
        PendingIntent pi102 = NotificationHelper.buildPromptActionPendingIntent(
                appContext, AutoTripPromptReceiver.ACTION_AUTO_YES, 102L, 4602, 1002);
        ShadowPendingIntent sp101 = (ShadowPendingIntent) Shadow.extract(pi101);
        ShadowPendingIntent sp102 = (ShadowPendingIntent) Shadow.extract(pi102);
        assertNotEquals(sp101.getSavedIntent().getData(), sp102.getSavedIntent().getData());
        assertEquals(101L, sp101.getSavedIntent().getLongExtra(AutoTripPromptReceiver.EXTRA_TRIP_ID, -1L));
        assertEquals(102L, sp102.getSavedIntent().getLongExtra(AutoTripPromptReceiver.EXTRA_TRIP_ID, -1L));

        Intent actIntent101 = NotificationHelper.buildAutoTripChooseVehicleIntent(appContext, 101L, 4601);
        Intent actIntent102 = NotificationHelper.buildAutoTripChooseVehicleIntent(appContext, 102L, 4602);
        assertEquals(101L, actIntent101.getLongExtra(Constants.EXTRA_TRIP_ID, -1L));
        assertEquals(102L, actIntent102.getLongExtra(Constants.EXTRA_TRIP_ID, -1L));
        assertNotEquals(actIntent101.getData(), actIntent102.getData());

        // 28. AddFuelRecordActivity dynamically updates defaults when switching vehicles before user edits
        ActivityController<AddFuelRecordActivity> acFuel =
                Robolectric.buildActivity(AddFuelRecordActivity.class, new Intent(appContext, AddFuelRecordActivity.class)).setup();
        flushAsync();
        AddFuelRecordActivity fuelAct = acFuel.get();
        EditText etOdo = fuelAct.findViewById(R.id.etFuelOdometer);
        TextView tvGrade = fuelAct.findViewById(R.id.tvSelectedFuelGrade);
        assertEquals("10000", etOdo.getText().toString());
        assertEquals("Petrol (Super)", tvGrade.getText().toString());

        fuelAct.selectVehicleForFuelEntry(vehicleC);
        assertEquals("30000", etOdo.getText().toString());
        assertEquals("Diesel", tvGrade.getText().toString());

        // Once user manually types an odometer reading, switching vehicles preserves user's input
        etOdo.setText("20555");
        fuelAct.selectVehicleForFuelEntry(vehicleB);
        assertEquals("20555", etOdo.getText().toString());

        // 29. Pending trip recorded for A stays visible even when selected vehicle is switched to C
        Trip pendingOnA = runOnDbThread(() -> {
            Trip t = tripRepo.startCandidateTripSync(vehicleA.getVehicleId(), "S", System.currentTimeMillis());
            return tripRepo.finalizeAsPendingConfirmationSync(t.getTripId(), 5.0, "E", 25.0);
        });
        runOnDbThread(() -> {
            vehicleRepo.selectActiveVehicleSync(vehicleC.getVehicleId());
            return null;
        });

        AtomicReference<TripTrackingController.PendingTripsBundle> pendingBundleRef = new AtomicReference<>();
        new TripTrackingController().getPendingTripsBundleAsync(pendingBundleRef::set);
        flushAsync();
        assertNotNull(pendingBundleRef.get());
        assertEquals(1, pendingBundleRef.get().pendingTrips.size());
        assertEquals(pendingOnA.getTripId(), pendingBundleRef.get().pendingTrips.get(0).getTripId());
        Map<Long, Vehicle> allMap = pendingBundleRef.get().allVehiclesById;
        PendingTripAdapter pendingAdapter = new PendingTripAdapter(
                pendingBundleRef.get().pendingTrips,
                pendingBundleRef.get().nonArchivedVehicles,
                allMap,
                null);
        assertEquals(1, pendingAdapter.getItemCount());
    }
}
