package com.example.pitstoppro;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlertDialog;
import android.app.Application;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;

import com.example.pitstoppro.adapter.FuelRecordAdapter;
import com.example.pitstoppro.boundary.AddFuelRecordActivity;
import com.example.pitstoppro.boundary.AssistantFragment;
import com.example.pitstoppro.boundary.FuelTabFragment;
import com.example.pitstoppro.control.FuelController;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.local.entity.ExpenseEntity;
import com.example.pitstoppro.data.local.entity.FuelRecordEntity;
import com.example.pitstoppro.data.local.entity.MonthTotalRow;
import com.example.pitstoppro.data.local.entity.TripEntity;
import com.example.pitstoppro.data.remote.EklitreApiService;
import com.example.pitstoppro.data.remote.EklitreFuelPriceProvider;
import com.example.pitstoppro.data.remote.FuelPriceCache;
import com.example.pitstoppro.data.remote.FuelPriceProductType;
import com.example.pitstoppro.data.remote.FuelPriceProvider;
import com.example.pitstoppro.data.remote.FuelPriceQuote;
import com.example.pitstoppro.data.remote.FuelPriceSnapshot;
import com.example.pitstoppro.data.repository.ExpenseRepository;
import com.example.pitstoppro.data.repository.FuelRepository;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.ResultCallback;
import com.example.pitstoppro.data.repository.SettingsRepository;
import com.example.pitstoppro.data.repository.TripRepository;
import com.example.pitstoppro.data.repository.VehicleRepository;
import com.example.pitstoppro.entity.FuelEconomySummary;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.TripStatus;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.Constants;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowPopupMenu;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.ResponseBody;
import okio.Timeout;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Comprehensive tests (Cases 1–25) covering:
 * A. Fuel History deletion, atomic transactions, rollback, odometer integrity, full-tank economy, & multi-vehicle isolation.
 * B. Automatic Pakistan fuel prices (ek litre v2 parsing, cache/offline/stale/backoff, fuel mapping, & manual edit protection).
 * C. AI Assistant information card removal and layout integrity.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class FuelDeletionPriceAndAiCleanupTest {

    private static final String VALID_V2_JSON =
            "{"
                    + "\"day\":{"
                    + "\"effective_date\":\"2026-12-05\","
                    + "\"status\":\"verified\","
                    + "\"products\":{"
                    + "\"petrol\":{\"product\":\"petrol\",\"pump_price\":313.0,\"source\":\"ogra\",\"cross_checked\":true},"
                    + "\"diesel\":{\"product\":\"diesel\",\"pump_price\":341.0,\"source\":\"ogra\",\"cross_checked\":true},"
                    + "\"kerosene\":{\"product\":\"kerosene\",\"pump_price\":190.0},"
                    + "\"light_diesel\":{\"product\":\"light_diesel\",\"pump_price\":170.0}"
                    + "}"
                    + "},"
                    + "\"unsettled\":[]"
                    + "}";

    private Application appContext;
    private PitStopDatabase db;
    private VehicleRepository vehicleRepo;
    private TripRepository tripRepo;
    private FuelRepository fuelRepo;
    private ExpenseRepository expenseRepo;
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
        expenseRepo = provider.getExpenses();
        settingsRepo = provider.getSettings();

        runOnDbThread(() -> {
            db.wipeAllUserData();
            settingsRepo.clearAll();

            vehicleA = vehicleRepo.registerVehicleSync(
                    "Honda", "Civic", 2023, "Petrol", "LEA-101", "1500cc", "Sedan", 10_000.0, null);
            vehicleB = vehicleRepo.registerVehicleSync(
                    "Suzuki", "Swift", 2022, "Petrol (Super)", "LHR-202", "1200cc", "Hatchback", 20_000.0, null);
            vehicleC = vehicleRepo.registerVehicleSync(
                    "Toyota", "Hilux", 2024, "Diesel", "ISB-303", "2800cc", "Pickup", 30_000.0, null);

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
    // A. FUEL HISTORY DELETION TESTS (1–11)
    // -------------------------------------------------------------------------

    @Test
    public void fuelDelete_1_2_3_removesFuelAndLinkedExpenseWhilePreservingGeneralExpense() throws Exception {
        long[] ids = runOnDbThread(() -> {
            FuelRecord fuel = fuelRepo.saveFuelEntrySync(
                    vehicleA.getVehicleId(), 6260.0, 313.0, 20.0, 10_250.0, true,
                    "Petrol", "PSO Petrol", "7 Dec 2026", null, null, null);
            long generalId = expenseRepo.addGeneralExpenseSync(
                    vehicleA.getVehicleId(), "Other", "Car Wash", 900.0, "7 Dec 2026", null, null);
            return new long[]{fuel.getExpenseId(), generalId};
        });
        long fuelExpId = ids[0];
        long generalExpId = ids[1];

        runOnDbThread(() -> {
            // Attempting to pass a general expense ID into deleteFuelRecordSync must refuse safely
            assertFalse(fuelRepo.deleteFuelRecordSync(generalExpId));
            // Deleting the actual fuel record removes both FuelRecordEntity and ExpenseEntity
            assertTrue(fuelRepo.deleteFuelRecordSync(fuelExpId));

            assertNull(db.fuelDao().getFuelByExpenseIdSync(fuelExpId));
            List<ExpenseEntity> remainingExpenses = db.expenseDao().getExpensesForVehicleSync(vehicleA.getVehicleId());
            assertEquals(1, remainingExpenses.size());
            assertEquals(generalExpId, remainingExpenses.get(0).expenseId);
            assertEquals("Car Wash", remainingExpenses.get(0).description);
            return null;
        });
    }

    @Test
    public void fuelDelete_4_nonexistentFuelRecordFailsSafely() throws Exception {
        runOnDbThread(() -> {
            FuelRecord fuel = fuelRepo.saveFuelEntrySync(
                    vehicleA.getVehicleId(), 5000.0, 250.0, 20.0, 10_200.0, true,
                    "Petrol", "Shell", "7 Dec 2026", null, null, null);
            assertFalse(fuelRepo.deleteFuelRecordSync(999_999L));
            assertFalse(fuelRepo.deleteFuelRecordSync(-1L));
            assertNotNull(db.fuelDao().getFuelByExpenseIdSync(fuel.getExpenseId()));
            assertEquals(1, fuelRepo.getFuelHistorySync(vehicleA.getVehicleId()).size());
            return null;
        });
    }

    @Test
    public void fuelDelete_5_6_dialogCancelKeepsRecordAndConfirmRefreshesFuelHistoryUi() throws Exception {
        runOnDbThread(() -> {
            fuelRepo.saveFuelEntrySync(
                    vehicleA.getVehicleId(), 6260.0, 313.0, 20.0, 10_200.0, true,
                    "Petrol", "PSO Petrol", "7 Dec 2026", null, null, null);
            return null;
        });

        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity activity = controller.get();
            activity.navigateToTab(Constants.TAB_RECORDS, Constants.RECORDS_SUBTAB_FUEL);
            flushAsync();

            View container = activity.findViewById(R.id.rvFuelHistory);
            RecyclerView rv = (RecyclerView) container;
            assertEquals(1, rv.getAdapter().getItemCount());

            // Force ViewHolder creation & tap 3-dot overflow menu -> Delete -> Cancel
            rv.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.AT_MOST));
            rv.layout(0, 0, 1080, 1200);
            FuelRecordAdapter.ViewHolder vh = (FuelRecordAdapter.ViewHolder) rv.findViewHolderForAdapterPosition(0);
            assertNotNull(vh);
            assertNotNull(vh.btnMenu);

            vh.btnMenu.performClick();
            PopupMenu popup = ShadowPopupMenu.getLatestPopupMenu();
            assertNotNull(popup);
            assertEquals("Delete", popup.getMenu().getItem(0).getTitle().toString());
            assertTrue(popup.getMenu().performIdentifierAction(1, 0));

            AlertDialog cancelDialog = ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(cancelDialog);
            assertTrue(cancelDialog.isShowing());
            cancelDialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
            flushAsync();

            // Record still present after Cancel
            assertEquals(1, runOnDbThread(() -> fuelRepo.getFuelHistorySync(vehicleA.getVehicleId()).size()).intValue());
            assertEquals(1, rv.getAdapter().getItemCount());

            // Tap overflow menu -> Delete -> Confirm Delete
            vh.btnMenu.performClick();
            PopupMenu popup2 = ShadowPopupMenu.getLatestPopupMenu();
            assertNotNull(popup2);
            popup2.getMenu().performIdentifierAction(1, 0);

            AlertDialog confirmDialog = ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(confirmDialog);
            confirmDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            flushAsync();
            flushAsync();

            assertEquals(0, runOnDbThread(() -> fuelRepo.getFuelHistorySync(vehicleA.getVehicleId()).size()).intValue());
            assertEquals(View.GONE, rv.getVisibility());
            assertEquals(View.VISIBLE, activity.findViewById(R.id.tvFuelEmptyRecords).getVisibility());
            TextView tvSpend = activity.findViewById(R.id.tvFuelTotalSpend);
            assertTrue(tvSpend.getText().toString().contains("0"));
        }
    }

    @Test
    public void fuelDelete_7_monthlyAndTotalFuelExpensesRecalculate() throws Exception {
        long[] fuelIds = runOnDbThread(() -> {
            FuelRecord f1 = fuelRepo.saveFuelEntrySync(
                    vehicleA.getVehicleId(), 6000.0, 300.0, 20.0, 10_200.0, true,
                    "Petrol", "PSO", "1 Dec 2026", null, null, null);
            FuelRecord f2 = fuelRepo.saveFuelEntrySync(
                    vehicleA.getVehicleId(), 4500.0, 300.0, 15.0, 10_400.0, true,
                    "Petrol", "Total", "7 Dec 2026", null, null, null);
            return new long[]{f1.getExpenseId(), f2.getExpenseId()};
        });

        runOnDbThread(() -> {
            Vehicle before = vehicleRepo.getActiveVehicleSync();
            assertEquals(10_500.0, before.getTotalFuelSpendPkr(), 0.01);
            assertEquals(10_500.0, before.getMonthlyFuelSpendPkr(), 0.01);

            assertTrue(fuelRepo.deleteFuelRecordSync(fuelIds[1]));

            Vehicle after = vehicleRepo.getActiveVehicleSync();
            assertEquals(6_000.0, after.getTotalFuelSpendPkr(), 0.01);
            assertEquals(6_000.0, after.getMonthlyFuelSpendPkr(), 0.01);

            Map<String, Double> catTotals = expenseRepo.getCategoryTotalsSync(vehicleA.getVehicleId());
            assertEquals(6_000.0, catTotals.getOrDefault("Fuel", 0.0), 0.01);

            List<MonthTotalRow> monthlyRows = expenseRepo.getMonthlyTotalsSync(vehicleA.getVehicleId());
            double monthSum = 0.0;
            for (MonthTotalRow row : monthlyRows) monthSum += row.totalAmount;
            assertEquals(6_000.0, monthSum, 0.01);
            return null;
        });
    }

    @Test
    public void fuelDelete_8_fullTankFuelEconomyRecalculatesAndExcludesPartials() throws Exception {
        runOnDbThread(() -> {
            // F1: Full baseline at 10,000 km
            ExpenseEntity e1 = makeExpense(vehicleA.getVehicleId(), 3000.0, "1 Dec", 1_000L);
            FuelRecordEntity r1 = makeFuel(vehicleA.getVehicleId(), 10_000.0, 30.0, 300.0, true, "PSO");
            db.fuelDao().insertFuelTransaction(e1, r1);

            // P1: Partial fill +10 L at 10,100 km
            ExpenseEntity ep = makeExpense(vehicleA.getVehicleId(), 3000.0, "3 Dec", 2_000L);
            FuelRecordEntity rp = makeFuel(vehicleA.getVehicleId(), 10_100.0, 10.0, 300.0, false, "Shell");
            db.fuelDao().insertFuelTransaction(ep, rp);

            // F2: Intermediate Full tank +20 L at 10,300 km -> cycle1 = 300km / (10+20)L = 10.0 km/L
            ExpenseEntity e2 = makeExpense(vehicleA.getVehicleId(), 6000.0, "5 Dec", 3_000L);
            FuelRecordEntity r2 = makeFuel(vehicleA.getVehicleId(), 10_300.0, 20.0, 300.0, true, "PSO");
            long f2Id = db.fuelDao().insertFuelTransaction(e2, r2);

            // F3: Final Full tank +25 L at 10,600 km -> cycle2 = 300km / 25L = 12.0 km/L
            ExpenseEntity e3 = makeExpense(vehicleA.getVehicleId(), 7500.0, "7 Dec", 4_000L);
            FuelRecordEntity r3 = makeFuel(vehicleA.getVehicleId(), 10_600.0, 25.0, 300.0, true, "Attock");
            db.fuelDao().insertFuelTransaction(e3, r3);

            FuelEconomySummary beforeSummary = fuelRepo.recalculateAndPersistCyclesSync(vehicleA.getVehicleId());
            assertEquals(2, beforeSummary.getCompletedCyclesCount());
            assertEquals(600.0 / 55.0, beforeSummary.getAverageEconomyKmL(), 0.01);

            // Delete intermediate Full Tank F2: remaining F1 -> P1(10L) -> F3(25L) = 600km / 35L = 17.14 km/L!
            assertTrue(fuelRepo.deleteFuelRecordSync(f2Id));

            FuelEconomySummary afterSummary = fuelRepo.getFuelEconomySummarySync(vehicleA.getVehicleId());
            assertEquals(1, afterSummary.getCompletedCyclesCount());
            assertEquals(600.0 / 35.0, afterSummary.getAverageEconomyKmL(), 0.01);

            // Delete baseline F1: remaining P1 + F3 leaves 0 completed cycles (P1 excluded!)
            assertTrue(fuelRepo.deleteFuelRecordSync(e1.expenseId));
            FuelEconomySummary onlyOneFullLeft = fuelRepo.getFuelEconomySummarySync(vehicleA.getVehicleId());
            assertEquals(0, onlyOneFullLeft.getCompletedCyclesCount());
            assertEquals(0.0, onlyOneFullLeft.getAverageEconomyKmL(), 0.001);
            return null;
        });
    }

    @Test
    public void fuelDelete_9_multiVehicleIsolationVehicleADoesNotChangeWhenVehicleBDeleted() throws Exception {
        long[] ids = runOnDbThread(() -> {
            // Vehicle A: two full-tank fills -> 12.0 km/L, odo 10,300
            FuelRecord a1 = fuelRepo.saveFuelEntrySync(
                    vehicleA.getVehicleId(), 6000.0, 300.0, 20.0, 10_000.0, true,
                    "Petrol", "PSO A", "1 Dec", null, null, null);
            FuelRecord a2 = fuelRepo.saveFuelEntrySync(
                    vehicleA.getVehicleId(), 7500.0, 300.0, 25.0, 10_300.0, true,
                    "Petrol", "PSO A2", "4 Dec", null, null, null);
            // Vehicle B: two fills -> 20,250
            fuelRepo.saveFuelEntrySync(
                    vehicleB.getVehicleId(), 5000.0, 250.0, 20.0, 20_000.0, true,
                    "Petrol", "Shell B", "2 Dec", null, null, null);
            FuelRecord b2 = fuelRepo.saveFuelEntrySync(
                    vehicleB.getVehicleId(), 5000.0, 250.0, 20.0, 20_250.0, true,
                    "Petrol", "Shell B2", "6 Dec", null, null, null);
            // Vehicle C: Diesel fill -> 30,400
            fuelRepo.saveFuelEntrySync(
                    vehicleC.getVehicleId(), 6820.0, 341.0, 20.0, 30_400.0, true,
                    "Diesel", "PSO C", "5 Dec", null, null, null);
            return new long[]{b2.getExpenseId(), a1.getExpenseId(), a2.getExpenseId()};
        });

        runOnDbThread(() -> {
            assertTrue(fuelRepo.deleteFuelRecordSync(ids[0]));

            // Vehicle A completely untouched
            Vehicle freshA = vehicleRepo.getVehicleByIdSync(vehicleA.getVehicleId());
            assertEquals(10_300.0, freshA.getCurrentOdometerKm(), 0.001);
            assertEquals(13_500.0, freshA.getTotalFuelSpendPkr(), 0.01);
            assertEquals(12.0, freshA.getFuelEconomyKmL(), 0.01);
            assertEquals(2, fuelRepo.getFuelHistorySync(vehicleA.getVehicleId()).size());

            // Vehicle C completely untouched
            Vehicle freshC = vehicleRepo.getVehicleByIdSync(vehicleC.getVehicleId());
            assertEquals(30_400.0, freshC.getCurrentOdometerKm(), 0.001);
            assertEquals(6_820.0, freshC.getTotalFuelSpendPkr(), 0.01);
            assertEquals(1, fuelRepo.getFuelHistorySync(vehicleC.getVehicleId()).size());
            return null;
        });
    }

    @Test
    public void fuelDelete_10_odometerIntegrityAcrossOlderRecordNewerTripAndSoleAdvance() throws Exception {
        // Case 1: Fuel at 10,200, then Trip adds +50 km -> odo = 10,250. Deleting older Fuel(10,200) must NOT drop below 10,250!
        long oldFuelId = runOnDbThread(() -> {
            FuelRecord fOld = fuelRepo.saveFuelEntrySync(
                    vehicleA.getVehicleId(), 3000.0, 300.0, 10.0, 10_200.0, true,
                    "Petrol", "PSO", "5 Dec", null, null, null);
            TripEntity trip = new TripEntity();
            trip.vehicleId = vehicleA.getVehicleId();
            trip.startedAt = System.currentTimeMillis() + 1_000L;
            trip.endedAt = System.currentTimeMillis() + 5_000L;
            trip.distanceKm = 50.0;
            trip.status = TripStatus.COMPLETED;
            trip.trackingSource = "MANUAL_GPS";
            trip.startLocationLabel = "A";
            trip.endLocationLabel = "B";
            trip.beforeOdometerKm = 10_200.0;
            trip.afterOdometerKm = 10_250.0;
            trip.odometerApplied = true;
            db.tripDao().insertTrip(trip);
            db.vehicleDao().updateOdometer(vehicleA.getVehicleId(), 10_250.0, System.currentTimeMillis() + 5_000L);
            return fOld.getExpenseId();
        });

        runOnDbThread(() -> {
            assertEquals(10_250.0, db.vehicleDao().getVehicleByIdIncludingArchivedSync(vehicleA.getVehicleId()).currentOdometerKm, 0.001);
            assertTrue(fuelRepo.deleteFuelRecordSync(oldFuelId));
            // Must remain 10,250 because newer trip advanced odometer!
            assertEquals(10_250.0, db.vehicleDao().getVehicleByIdIncludingArchivedSync(vehicleA.getVehicleId()).currentOdometerKm, 0.001);
            return null;
        });

        // Case 2: Fuel entry on Vehicle B is the SOLE source of jumping odometer 20,000 -> 20,800 (typo).
        // Deleting that Fuel entry recalculates back to starting baseline + remaining trips (20,000).
        long typoFuelId = runOnDbThread(() -> {
            FuelRecord typo = fuelRepo.saveFuelEntrySync(
                    vehicleB.getVehicleId(), 3000.0, 300.0, 10.0, 20_800.0, true,
                    "Petrol", "PSO Typo", "7 Dec", null, null, null);
            return typo.getExpenseId();
        });
        assertEquals(20_800.0, currentOdo(vehicleB.getVehicleId()), 0.001);

        runOnDbThread(() -> {
            assertTrue(fuelRepo.deleteFuelRecordSync(typoFuelId));
            return null;
        });
        assertEquals(20_000.0, currentOdo(vehicleB.getVehicleId()), 0.001);
    }

    @Test
    public void fuelDelete_11_transactionRollbackPreventsPartialDeletion() throws Exception {
        long fuelExpId = runOnDbThread(() -> {
            FuelRecord fuel = fuelRepo.saveFuelEntrySync(
                    vehicleA.getVehicleId(), 6260.0, 313.0, 20.0, 10_350.0, true,
                    "Petrol", "PSO Rollback", "7 Dec 2026", null, null, null);
            return fuel.getExpenseId();
        });

        boolean threw = false;
        try {
            runOnDbThread(() -> fuelRepo.deleteFuelRecordInternal(fuelExpId, () -> {
                throw new RuntimeException("Simulated mid-transaction failure");
            }));
        } catch (Exception expected) {
            threw = true;
        }
        assertTrue(threw);

        runOnDbThread(() -> {
            // Both FuelRecordEntity and parent ExpenseEntity and vehicle odometer remain completely intact!
            assertNotNull(db.fuelDao().getFuelByExpenseIdSync(fuelExpId));
            assertEquals(1, db.expenseDao().getExpensesForVehicleSync(vehicleA.getVehicleId()).size());
            assertEquals(10_350.0, db.vehicleDao().getVehicleByIdIncludingArchivedSync(vehicleA.getVehicleId()).currentOdometerKm, 0.001);
            return null;
        });
    }

    // -------------------------------------------------------------------------
    // B. FUEL PRICE PROVIDER & ADD FUEL INTEGRATION TESTS (12–22)
    // -------------------------------------------------------------------------

    @Test
    public void fuelPrice_12_13_parsesValidV2PetrolDieselAndEffectiveDate() {
        InMemoryFuelPriceCache cache = new InMemoryFuelPriceCache();
        FakeEklitreApi api = new FakeEklitreApi();
        api.enqueueJson(VALID_V2_JSON);
        AtomicLong clock = new AtomicLong(1_000_000L);
        EklitreFuelPriceProvider provider = new EklitreFuelPriceProvider(
                api, cache, clock::get, new DirectExecutorService());

        FuelPriceQuote petrol = provider.getLatestPriceSync("Petrol", false);
        assertTrue(petrol.hasValidPrice());
        assertEquals(FuelPriceProductType.PETROL, petrol.productType);
        assertEquals(313.0, petrol.pricePerLitrePkr, 0.001);
        assertEquals("2026-12-05", petrol.effectiveDate);
        assertEquals("5 Dec 2026", petrol.formatEffectiveDateDisplay());
        assertEquals("verified", petrol.verificationStatus);
        assertFalse(petrol.fromCache);
        assertFalse(petrol.unsettled);

        // Cache hit for diesel within 6 hours -> 0 extra network calls
        FuelPriceQuote diesel = provider.getLatestPriceSync("Diesel", false);
        assertTrue(diesel.hasValidPrice());
        assertEquals(FuelPriceProductType.DIESEL, diesel.productType);
        assertEquals(341.0, diesel.pricePerLitrePkr, 0.001);
        assertEquals("2026-12-05", diesel.effectiveDate);
        assertTrue(diesel.fromCache);
        assertFalse(diesel.staleCache);
        assertEquals(1, api.callCount);
    }

    @Test
    public void fuelPrice_14_15_handlesNullProductsAndUnsettledPricesWithoutZeroOrHardcoded() {
        InMemoryFuelPriceCache cache = new InMemoryFuelPriceCache();
        FakeEklitreApi api = new FakeEklitreApi();
        AtomicLong clock = new AtomicLong(1_000_000L);
        EklitreFuelPriceProvider provider = new EklitreFuelPriceProvider(
                api, cache, clock::get, new DirectExecutorService());

        // Null products
        api.enqueueJson("{\"day\":{\"effective_date\":\"2026-12-06\",\"status\":\"verified\",\"products\":null}}");
        FuelPriceQuote nullProductsQuote = provider.getLatestPriceSync("Petrol", true);
        assertFalse(nullProductsQuote.hasValidPrice());
        assertNull(nullProductsQuote.pricePerLitrePkr);

        // Unsettled status & product listed in unsettled array
        api.enqueueJson("{\"day\":{\"effective_date\":\"2026-12-07\",\"status\":\"verified\","
                + "\"products\":{\"petrol\":{\"pump_price\":null,\"unsettled\":true},\"diesel\":{\"pump_price\":341.0}}},"
                + "\"unsettled\":[\"petrol\"]}");
        FuelPriceQuote unsettledPetrol = provider.getLatestPriceSync("Petrol", true);
        assertFalse(unsettledPetrol.hasValidPrice());
        assertTrue(unsettledPetrol.unsettled);
        assertNull(unsettledPetrol.pricePerLitrePkr);
    }

    @Test
    public void fuelPrice_16_17_handlesMalformedJsonAndHttpErrorsWithBackoff() {
        InMemoryFuelPriceCache cache = new InMemoryFuelPriceCache();
        FakeEklitreApi api = new FakeEklitreApi();
        AtomicLong clock = new AtomicLong(1_000_000L);
        EklitreFuelPriceProvider provider = new EklitreFuelPriceProvider(
                api, cache, clock::get, new DirectExecutorService());

        // Malformed JSON without cache -> safe unavailable, backoff active
        api.enqueueJson("{not-valid-json");
        FuelPriceQuote malformed = provider.getLatestPriceSync("Petrol", false);
        assertFalse(malformed.hasValidPrice());
        assertNull(malformed.pricePerLitrePkr);
        assertEquals(1, provider.getConsecutiveFailures());
        assertEquals(1, api.callCount);

        // Immediate retry without forceRefresh respects exponential backoff
        FuelPriceQuote duringBackoff = provider.getLatestPriceSync("Petrol", false);
        assertFalse(duringBackoff.hasValidPrice());
        assertEquals(1, api.callCount);

        // Force refresh bypasses backoff and handles HTTP 500 cleanly
        api.enqueueHttpError(500);
        FuelPriceQuote httpErr = provider.getLatestPriceSync("Petrol", true);
        assertFalse(httpErr.hasValidPrice());
        assertNull(httpErr.pricePerLitrePkr);
        assertEquals(2, api.callCount);
        assertEquals(2, provider.getConsecutiveFailures());
    }

    @Test
    public void fuelPrice_18_19_handlesFreshOfflineCacheAndStaleCacheBeyondSixHours() {
        InMemoryFuelPriceCache cache = new InMemoryFuelPriceCache();
        FakeEklitreApi api = new FakeEklitreApi();
        AtomicLong clock = new AtomicLong(10_000_000L);
        EklitreFuelPriceProvider provider = new EklitreFuelPriceProvider(
                api, cache, clock::get, new DirectExecutorService());

        api.enqueueJson(VALID_V2_JSON);
        FuelPriceQuote initial = provider.getLatestPriceSync("Petrol", false);
        assertTrue(initial.hasValidPrice());
        assertEquals(313.0, initial.pricePerLitrePkr, 0.001);

        // Offline within 6 hours -> returns fresh cache cleanly with zero network hits
        clock.addAndGet(TimeUnit.HOURS.toMillis(2));
        api.enqueueIoException();
        FuelPriceQuote freshCached = provider.getLatestPriceSync("Petrol", false);
        assertTrue(freshCached.hasValidPrice());
        assertTrue(freshCached.fromCache);
        assertFalse(freshCached.staleCache);
        assertEquals(1, api.callCount);

        // Beyond 6 hours AND offline -> triggers refresh, hits network failure, falls back to stale cache!
        clock.addAndGet(TimeUnit.HOURS.toMillis(5));
        FuelPriceQuote staleCached = provider.getLatestPriceSync("Petrol", false);
        assertEquals(2, api.callCount);
        assertTrue(staleCached.hasValidPrice());
        assertEquals(313.0, staleCached.pricePerLitrePkr, 0.001);
        assertEquals("2026-12-05", staleCached.effectiveDate);
        assertTrue(staleCached.fromCache);
        assertTrue(staleCached.staleCache);
    }

    @Test
    public void fuelPrice_20_preservesManualPriceEditAcrossRefreshAndVehicleSwitch() throws Exception {
        AtomicInteger fetchCounter = new AtomicInteger(0);
        FuelPriceProvider fakeProvider = new FuelPriceProvider() {
            @Override
            public void fetchLatestPriceAsync(String rawFuelType, boolean forceRefresh,
                                              ResultCallback<FuelPriceQuote> callback) {
                if (callback != null) {
                    callback.onResult(getLatestPriceSync(rawFuelType, forceRefresh));
                }
            }

            @Override
            public FuelPriceQuote getLatestPriceSync(String rawFuelType, boolean forceRefresh) {
                fetchCounter.incrementAndGet();
                FuelPriceProductType type = FuelPriceProductType.fromFuelType(rawFuelType);
                if (type == FuelPriceProductType.PETROL) {
                    return new FuelPriceQuote(FuelPriceProductType.PETROL, 313.0, "2026-12-05",
                            "ek litre (OGRA)", System.currentTimeMillis(), "verified", false, false, false, null);
                }
                if (type == FuelPriceProductType.DIESEL) {
                    return new FuelPriceQuote(FuelPriceProductType.DIESEL, 341.0, "2026-12-05",
                            "ek litre (OGRA)", System.currentTimeMillis(), "verified", false, false, false, null);
                }
                return FuelPriceQuote.unsupported(System.currentTimeMillis(), rawFuelType);
            }
        };
        RepositoryProvider.get().setFuelPriceProviderForTesting(fakeProvider);

        try (ActivityController<AddFuelRecordActivity> controller = Robolectric.buildActivity(
                AddFuelRecordActivity.class, new Intent(appContext, AddFuelRecordActivity.class)).setup()) {
            AddFuelRecordActivity activity = controller.get();
            flushAsync();

            EditText etPrice = activity.findViewById(R.id.etPricePerLitre);
            TextView tvMeta = activity.findViewById(R.id.tvFuelPriceRateMeta);

            // Auto-prefilled Petrol rate with effective date & source
            assertEquals("313.00", etPrice.getText().toString());
            assertFalse(activity.isUserEditedPrice());
            assertTrue(tvMeta.getText().toString().contains("5 Dec 2026"));
            assertTrue(tvMeta.getText().toString().contains("ek litre"));

            // User manually overrides price to 319.50
            etPrice.setText("319.50");
            assertTrue(activity.isUserEditedPrice());

            // Background refresh must NOT overwrite user's manual price
            activity.fetchFuelPriceForCurrentSelection(false, false, false);
            assertEquals("319.50", etPrice.getText().toString());

            // Switching to Diesel vehicle (without explicit fuel-type overwrite dialog) preserves 319.50!
            activity.selectVehicleForFuelEntry(vehicleC);
            assertEquals("319.50", etPrice.getText().toString());

            // Explicit fuel type change dialog: "Keep Mine" keeps 319.50, "Use Latest Rate" updates to 341.00
            activity.applyPriceInfoForUi(
                    FuelController.toFuelPriceInfo(fakeProvider.getLatestPriceSync("Diesel", true)), true, false);
            AlertDialog keepDlg = ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(keepDlg);
            keepDlg.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
            assertEquals("319.50", etPrice.getText().toString());

            activity.applyPriceInfoForUi(
                    FuelController.toFuelPriceInfo(fakeProvider.getLatestPriceSync("Diesel", true)), true, false);
            AlertDialog acceptDlg = ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(acceptDlg);
            acceptDlg.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            ShadowLooper.idleMainLooper();
            assertEquals("341.00", etPrice.getText().toString());
            assertTrue(fetchCounter.get() >= 2);
        }
    }

    @Test
    public void fuelPrice_21_22_mapsPetrolAndDieselAndExcludesLpgCngElectricOther() {
        assertEquals(FuelPriceProductType.PETROL, FuelPriceProductType.fromFuelType("Petrol"));
        assertEquals(FuelPriceProductType.PETROL, FuelPriceProductType.fromFuelType("Petrol (Super)"));
        assertEquals(FuelPriceProductType.PETROL, FuelPriceProductType.fromFuelType("Gasoline"));

        assertEquals(FuelPriceProductType.DIESEL, FuelPriceProductType.fromFuelType("Diesel"));
        assertEquals(FuelPriceProductType.DIESEL, FuelPriceProductType.fromFuelType("Diesel / HSD"));
        assertEquals(FuelPriceProductType.DIESEL, FuelPriceProductType.fromFuelType("HSD"));

        assertEquals(FuelPriceProductType.UNSUPPORTED, FuelPriceProductType.fromFuelType("LPG"));
        assertEquals(FuelPriceProductType.UNSUPPORTED, FuelPriceProductType.fromFuelType("CNG"));
        assertEquals(FuelPriceProductType.UNSUPPORTED, FuelPriceProductType.fromFuelType("Electric"));
        assertEquals(FuelPriceProductType.UNSUPPORTED, FuelPriceProductType.fromFuelType("Hi-Octane (97 RON)"));
        assertEquals(FuelPriceProductType.UNSUPPORTED, FuelPriceProductType.fromFuelType("Other"));
        assertEquals(FuelPriceProductType.UNSUPPORTED, FuelPriceProductType.fromFuelType("Hybrid"));
        assertEquals(FuelPriceProductType.UNSUPPORTED, FuelPriceProductType.fromFuelType(""));
        assertEquals(FuelPriceProductType.UNSUPPORTED, FuelPriceProductType.fromFuelType(null));
    }

    // -------------------------------------------------------------------------
    // C. AI INFORMATION BUTTON / DISCLAIMER REMOVAL TESTS (23–25)
    // -------------------------------------------------------------------------

    @Test
    public void aiUi_23_24_25_infoCardRemovedAndAssistantUiRendersNormally() throws Exception {
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity activity = controller.get();
            activity.navigateToTab(Constants.TAB_AI, -1);
            flushAsync();

            AssistantFragment aiFrag = (AssistantFragment) activity.getSupportFragmentManager()
                    .findFragmentById(R.id.fragment_container);
            assertNotNull(aiFrag);
            View root = aiFrag.getView();
            assertNotNull(root);

            // 23 & 24: No preliminary mechanical diagnosis disclaimer text and no clickable info icon
            List<TextView> texts = new ArrayList<>();
            List<ImageView> images = new ArrayList<>();
            collectViews(root, texts, images);
            for (TextView tv : texts) {
                String content = tv.getText() == null ? "" : tv.getText().toString().toLowerCase();
                assertFalse(content.contains("preliminary automotive guidance"));
                assertFalse(content.contains("confirmed mechanical diagnosis"));
            }
            for (ImageView iv : images) {
                assertFalse(iv.hasOnClickListeners() && iv.getId() != R.id.btnAiSend);
            }
            assertNull(ShadowAlertDialog.getLatestAlertDialog());

            // 25: Remaining AI Assistant UI renders and functions normally
            TextView tvContext = root.findViewById(R.id.tvAiVehicleContext);
            TextView tvStatus = root.findViewById(R.id.tvAiConnectionStatus);
            View emptyState = root.findViewById(R.id.layoutAiEmptyState);
            EditText etMessage = root.findViewById(R.id.etAiMessage);
            View btnSend = root.findViewById(R.id.btnAiSend);
            View chip1 = root.findViewById(R.id.chipAiPrompt1);

            assertNotNull(tvContext);
            assertTrue(tvContext.getText().toString().contains("Honda Civic"));
            assertNotNull(tvStatus);
            assertEquals(View.VISIBLE, emptyState.getVisibility());
            assertNotNull(etMessage);
            assertTrue(btnSend.hasOnClickListeners());
            assertTrue(chip1.hasOnClickListeners());
        }
    }

    // -------------------------------------------------------------------------
    // Test helpers
    // -------------------------------------------------------------------------

    private static ExpenseEntity makeExpense(long vehicleId, double amount, String dateLabel, long incurredAt) {
        ExpenseEntity e = new ExpenseEntity();
        e.vehicleId = vehicleId;
        e.expenseType = ExpenseEntity.TYPE_FUEL;
        e.category = "Fuel";
        e.amountPkr = BigDecimal.valueOf(amount);
        e.description = "Fuel Test";
        e.dateLabel = dateLabel;
        e.incurredAt = incurredAt;
        return e;
    }

    private static FuelRecordEntity makeFuel(long vehicleId, double odoKm, double litres,
                                             double pricePerLitre, boolean fullTank, String station) {
        FuelRecordEntity f = new FuelRecordEntity();
        f.vehicleId = vehicleId;
        f.odometerKm = odoKm;
        f.litres = litres;
        f.pricePerLitre = BigDecimal.valueOf(pricePerLitre);
        f.fullTank = fullTank;
        f.stationName = station;
        f.fuelGrade = "Petrol";
        f.cycleEconomyKmL = 0.0;
        return f;
    }

    private static void collectViews(View view, List<TextView> texts, List<ImageView> images) {
        if (view instanceof TextView) texts.add((TextView) view);
        if (view instanceof ImageView) images.add((ImageView) view);
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectViews(vg.getChildAt(i), texts, images);
            }
        }
    }

    private static final class InMemoryFuelPriceCache implements FuelPriceCache {
        @Nullable private FuelPriceSnapshot snapshot;

        @Nullable
        @Override
        public FuelPriceSnapshot loadSnapshot() {
            return snapshot;
        }

        @Override
        public void saveSnapshot(FuelPriceSnapshot snapshot) {
            this.snapshot = snapshot;
        }

        @Override
        public void clear() {
            this.snapshot = null;
        }
    }

    private static final class FakeEklitreApi implements EklitreApiService {
        private final Queue<Callable<Response<ResponseBody>>> responses = new ArrayDeque<>();
        int callCount = 0;

        void enqueueJson(String json) {
            responses.add(() -> Response.success(
                    ResponseBody.create(json, MediaType.get("application/json"))));
        }

        void enqueueHttpError(int code) {
            responses.add(() -> Response.error(code,
                    ResponseBody.create("{}", MediaType.get("application/json"))));
        }

        void enqueueIoException() {
            responses.add(() -> {
                throw new IOException("Simulated offline network");
            });
        }

        @Override
        public Call<ResponseBody> getLatestPrices() {
            return new Call<ResponseBody>() {
                @Override
                public Response<ResponseBody> execute() throws IOException {
                    callCount++;
                    Callable<Response<ResponseBody>> next = responses.poll();
                    if (next == null) {
                        throw new IOException("No fake response queued");
                    }
                    try {
                        return next.call();
                    } catch (IOException io) {
                        throw io;
                    } catch (Exception e) {
                        throw new IOException(e);
                    }
                }

                @Override public void enqueue(Callback<ResponseBody> callback) {}
                @Override public boolean isExecuted() { return false; }
                @Override public void cancel() {}
                @Override public boolean isCanceled() { return false; }
                @Override public Call<ResponseBody> clone() { return this; }
                @Override public Request request() {
                    return new Request.Builder().url("https://eklitre.pk/v2/latest").build();
                }
                @Override public Timeout timeout() { return Timeout.NONE; }
            };
        }
    }

    private static final class DirectExecutorService extends java.util.concurrent.AbstractExecutorService {
        private volatile boolean shutdown = false;

        @Override public void shutdown() { shutdown = true; }
        @Override public List<Runnable> shutdownNow() { shutdown = true; return java.util.Collections.emptyList(); }
        @Override public boolean isShutdown() { return shutdown; }
        @Override public boolean isTerminated() { return shutdown; }
        @Override public boolean awaitTermination(long timeout, TimeUnit unit) { return true; }
        @Override public void execute(Runnable command) { command.run(); }
    }
}
