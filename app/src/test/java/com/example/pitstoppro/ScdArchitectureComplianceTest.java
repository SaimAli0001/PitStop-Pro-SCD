package com.example.pitstoppro;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Application;
import android.content.Intent;
import android.net.Uri;
import android.widget.CheckBox;

import androidx.fragment.app.Fragment;
import androidx.lifecycle.Observer;
import androidx.test.core.app.ApplicationProvider;

import com.example.pitstoppro.adapter.FuelRecordAdapter;
import com.example.pitstoppro.boundary.AddFuelRecordActivity;
import com.example.pitstoppro.boundary.AssistantActivity;
import com.example.pitstoppro.boundary.AssistantFragment;
import com.example.pitstoppro.boundary.DashboardActivity;
import com.example.pitstoppro.boundary.ExpenseActivity;
import com.example.pitstoppro.boundary.ExpensesTabFragment;
import com.example.pitstoppro.boundary.FuelActivity;
import com.example.pitstoppro.boundary.FuelTabFragment;
import com.example.pitstoppro.boundary.GarageFragment;
import com.example.pitstoppro.boundary.HomeFragment;
import com.example.pitstoppro.boundary.MaintenanceActivity;
import com.example.pitstoppro.boundary.MaintenanceDetailActivity;
import com.example.pitstoppro.boundary.MaintenanceTabFragment;
import com.example.pitstoppro.boundary.ReceiptScannerActivity;
import com.example.pitstoppro.boundary.SettingsActivity;
import com.example.pitstoppro.boundary.TripActivity;
import com.example.pitstoppro.boundary.TripDetailsActivity;
import com.example.pitstoppro.boundary.TripsFragment;
import com.example.pitstoppro.boundary.VehicleActivity;
import com.example.pitstoppro.boundary.VehicleSetupActivity;
import com.example.pitstoppro.boundary.view.MonthlySpendingChartView;
import com.example.pitstoppro.control.AIAdvisorController;
import com.example.pitstoppro.control.DashboardController;
import com.example.pitstoppro.control.ExpenseController;
import com.example.pitstoppro.control.FuelController;
import com.example.pitstoppro.control.MaintenanceController;
import com.example.pitstoppro.control.SettingsController;
import com.example.pitstoppro.control.TripTrackingController;
import com.example.pitstoppro.control.VehicleController;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.remote.FuelPriceProductType;
import com.example.pitstoppro.data.remote.FuelPriceProvider;
import com.example.pitstoppro.data.remote.FuelPriceQuote;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.entity.DiagnosticSession;
import com.example.pitstoppro.entity.Expense;
import com.example.pitstoppro.entity.FuelPriceInfo;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.GeneralExpense;
import com.example.pitstoppro.entity.LocationSample;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MonthlySpendingPoint;
import com.example.pitstoppro.entity.PetrolStation;
import com.example.pitstoppro.entity.ReceiptData;
import com.example.pitstoppro.entity.Reminder;
import com.example.pitstoppro.entity.ServiceRecord;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.service.LocalStationDatasetProvider;
import com.example.pitstoppro.service.OverpassStationLookupProvider;
import com.example.pitstoppro.service.StationLookupProvider;
import com.example.pitstoppro.service.TripTrackingService;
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

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Comprehensive SCD Entity-Boundary-Control (EBC) architecture, dependency direction,
 * repository encapsulation, domain model, live Boundary activity, and design-pattern compliance tests.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class ScdArchitectureComplianceTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private Application appContext;
    private FuelPriceProvider originalPriceProvider;

    @Before
    public void setUp() throws Exception {
        appContext = ApplicationProvider.getApplicationContext();
        RepositoryProvider.init(appContext);
        originalPriceProvider = RepositoryProvider.get().getFuelPriceProvider();
        PitStopDatabase.DB_EXECUTOR.submit(() -> {
            RepositoryProvider.get().getDatabase().wipeAllUserData();
            RepositoryProvider.get().getSettings().clearAll();
            ImageLoadUtils.clearAllPermanentMedia(appContext);
            return null;
        }).get(10, TimeUnit.SECONDS);
    }

    @After
    public void tearDown() throws Exception {
        flushAsync();
        if (RepositoryProvider.isInitialized()) {
            RepositoryProvider.get().setFuelPriceProviderForTesting(originalPriceProvider);
        }
        PitStopDatabase.DB_EXECUTOR.submit(() -> {
            ImageLoadUtils.clearAllPermanentMedia(appContext);
            RepositoryProvider.resetForTesting();
            return null;
        }).get(10, TimeUnit.SECONDS);
    }

    private static File resolveJavaSourceRoot() {
        File direct = new File("src/main/java/com/example/pitstoppro");
        if (direct.isDirectory()) return direct;
        File fromRoot = new File("app/src/main/java/com/example/pitstoppro");
        if (fromRoot.isDirectory()) return fromRoot;
        fail("Could not locate PitStop Pro Java source root");
        return direct;
    }

    private static List<File> collectJavaFiles(File dir) {
        List<File> out = new ArrayList<>();
        if (dir == null || !dir.exists()) return out;
        File[] children = dir.listFiles();
        if (children == null) return out;
        for (File f : children) {
            if (f.isDirectory()) {
                out.addAll(collectJavaFiles(f));
            } else if (f.getName().endsWith(".java")) {
                out.add(f);
            }
        }
        return out;
    }

    private static void flushAsync() throws Exception {
        PitStopDatabase.DB_EXECUTOR.submit(() -> null).get(10, TimeUnit.SECONDS);
        ShadowLooper.idleMainLooper();
        PitStopDatabase.DB_EXECUTOR.submit(() -> null).get(10, TimeUnit.SECONDS);
        ShadowLooper.idleMainLooper();
    }

    // -------------------------------------------------------------------------
    // 1 & 2. Strict EBC Dependency Direction Across Boundary & Control Layers
    // -------------------------------------------------------------------------

    @Test
    public void test01_02_boundaryLayerHasZeroDataDaoRoomOrRepositoryDependencies() throws IOException {
        File srcRoot = resolveJavaSourceRoot();
        List<File> uiFiles = new ArrayList<>();
        uiFiles.addAll(collectJavaFiles(new File(srcRoot, "boundary")));
        uiFiles.addAll(collectJavaFiles(new File(srcRoot, "adapter")));
        File mainAct = new File(srcRoot, "MainActivity.java");
        assertTrue("MainActivity.java must exist", mainAct.isFile());
        uiFiles.add(mainAct);

        assertFalse("UI layer must not be empty", uiFiles.isEmpty());
        for (File file : uiFiles) {
            String content = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            assertFalse("Forbidden data-layer reference in " + file.getName(),
                    content.contains("com.example.pitstoppro.data."));
            assertFalse("Forbidden RepositoryProvider reference in " + file.getName(),
                    content.contains("RepositoryProvider"));
            assertFalse("Forbidden PitStopDatabase reference in " + file.getName(),
                    content.contains("PitStopDatabase"));
            assertFalse("Forbidden SettingsRepository reference in " + file.getName(),
                    content.contains("SettingsRepository"));
            assertFalse("Forbidden AppDataRepository reference in " + file.getName(),
                    content.contains("AppDataRepository"));
            assertFalse("Forbidden MonthTotalRow reference in " + file.getName(),
                    content.contains("MonthTotalRow"));
        }
    }

    @Test
    public void test03_controlLayerHasZeroUiDatabaseBackupOrDaoDependencies() throws IOException {
        File srcRoot = resolveJavaSourceRoot();
        List<File> controlFiles = collectJavaFiles(new File(srcRoot, "control"));
        assertFalse("Control layer must not be empty", controlFiles.isEmpty());

        List<String> forbidden = Arrays.asList(
                "import android.view.",
                "import android.widget.",
                "import android.app.Activity",
                "import android.app.AlertDialog",
                "import androidx.fragment.",
                "import androidx.appcompat.",
                "import androidx.recyclerview.",
                "import com.google.android.material.",
                "com.example.pitstoppro.data.database.",
                "PitStopDatabase",
                ".getDatabase()",
                "com.example.pitstoppro.data.dao.",
                "com.example.pitstoppro.data.local.entity.",
                "com.example.pitstoppro.data.backup.",
                "BackupExportManager",
                "BackupImportManager",
                "MonthTotalRow",
                "EklitreFuelPriceProvider"
        );
        for (File file : controlFiles) {
            String content = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            for (String token : forbidden) {
                assertFalse("Forbidden dependency '" + token + "' in control class " + file.getName(),
                        content.contains(token));
            }
        }
    }

    // -------------------------------------------------------------------------
    // 3, 4, 5, 6. Required 12 Entities, Abstract Expense, and 7 Controllers
    // -------------------------------------------------------------------------

    @Test
    public void test04_05_06_all12ScdEntitiesExistAndExpenseInheritanceIsPreserved() throws Exception {
        List<Class<?>> scdEntities = Arrays.asList(
                Vehicle.class,
                Trip.class,
                LocationSample.class,
                Expense.class,
                FuelRecord.class,
                ServiceRecord.class,
                GeneralExpense.class,
                MaintenanceItem.class,
                ReceiptData.class,
                DiagnosticSession.class,
                Reminder.class,
                PetrolStation.class
        );
        assertEquals(12, scdEntities.size());
        for (Class<?> cls : scdEntities) {
            assertEquals("com.example.pitstoppro.entity", cls.getPackage().getName());
            assertFalse("Domain entity must stay separate from Room *Entity naming: " + cls.getSimpleName(),
                    cls.getSimpleName().endsWith("Entity"));
        }

        assertTrue("Expense must remain abstract", Modifier.isAbstract(Expense.class.getModifiers()));
        Method getCategory = Expense.class.getDeclaredMethod("getCategory");
        assertTrue("Expense.getCategory() must remain abstract", Modifier.isAbstract(getCategory.getModifiers()));

        assertEquals(Expense.class, FuelRecord.class.getSuperclass());
        assertEquals(Expense.class, ServiceRecord.class.getSuperclass());
        assertEquals(Expense.class, GeneralExpense.class.getSuperclass());
    }

    @Test
    public void test07_allSevenRequiredControllersAndSettingsControllerArePresent() {
        List<Class<?>> requiredControllers = Arrays.asList(
                DashboardController.class,
                VehicleController.class,
                TripTrackingController.class,
                FuelController.class,
                MaintenanceController.class,
                ExpenseController.class,
                AIAdvisorController.class
        );
        assertEquals(7, requiredControllers.size());
        for (Class<?> cls : requiredControllers) {
            assertEquals("com.example.pitstoppro.control", cls.getPackage().getName());
        }
        assertEquals("com.example.pitstoppro.control", SettingsController.class.getPackage().getName());
    }

    // -------------------------------------------------------------------------
    // 7 & 8. All Seven SCD Boundary Activities Are Real Live Application Screens
    // -------------------------------------------------------------------------

    @Test
    public void test08_allSevenScdBoundaryActivitiesImplementRealApplicationScreensAndControllers() throws Exception {
        // Legacy screen names are compatibility subclasses of the SCD Boundary Activities
        assertTrue(DashboardActivity.class.isAssignableFrom(MainActivity.class));
        assertTrue(VehicleActivity.class.isAssignableFrom(VehicleSetupActivity.class));
        assertTrue(FuelActivity.class.isAssignableFrom(AddFuelRecordActivity.class));
        assertTrue(TripActivity.class.isAssignableFrom(TripDetailsActivity.class));
        assertTrue(MaintenanceActivity.class.isAssignableFrom(MaintenanceDetailActivity.class));
        assertTrue(ExpenseActivity.class.isAssignableFrom(ReceiptScannerActivity.class));

        // 1. DashboardActivity: hosts live 5-tab HomeFragment + bottom navigation
        try (ActivityController<DashboardActivity> dashAc = Robolectric.buildActivity(DashboardActivity.class).setup()) {
            DashboardActivity dash = dashAc.get();
            flushAsync();
            assertNotNull(dash.getDashboardController());
            assertNotNull(dash.findViewById(R.id.bottomNavRoot));
            Fragment home = dash.getSupportFragmentManager().findFragmentById(R.id.fragment_container);
            assertTrue(home instanceof HomeFragment);
            dash.displaySummary();
        }

        // 2. VehicleActivity: renders Vehicle Setup / Registration form directly + supports Garage list mode
        try (ActivityController<VehicleActivity> vehAc = Robolectric.buildActivity(VehicleActivity.class).setup()) {
            VehicleActivity veh = vehAc.get();
            assertNotNull(veh.getVehicleController());
            assertNotNull(veh.findViewById(R.id.setupRoot));
            assertNotNull(veh.findViewById(R.id.btnContinueSetup));
        }

        // 3. TripActivity: live tracking mode & route detail mode
        try (ActivityController<TripActivity> tripAc = Robolectric.buildActivity(TripActivity.class).setup()) {
            TripActivity trip = tripAc.get();
            flushAsync();
            assertNotNull(trip.getTripTrackingController());
            assertTrue(trip.getSupportFragmentManager().findFragmentById(R.id.boundary_fragment_container) instanceof TripsFragment);
            trip.showActiveTrip();
        }
        Intent tripDetailIntent = new Intent(appContext, TripActivity.class);
        tripDetailIntent.putExtra(Constants.EXTRA_TRIP_ID, 999L);
        try (ActivityController<TripActivity> tripDetAc = Robolectric.buildActivity(TripActivity.class, tripDetailIntent).setup()) {
            TripActivity tripDet = tripDetAc.get();
            flushAsync();
            assertNotNull(tripDet.findViewById(R.id.tripDetailsRoot));
        }

        // 4. FuelActivity: renders Fuel Entry / Station Prompt form directly + supports mileage list mode
        try (ActivityController<FuelActivity> fuelAc = Robolectric.buildActivity(FuelActivity.class).setup()) {
            FuelActivity fuel = fuelAc.get();
            assertNotNull(fuel.getFuelController());
            assertNotNull(fuel.findViewById(R.id.addFuelRoot));
            assertNotNull(fuel.findViewById(R.id.btnSaveFuelExpense));
        }
        Intent fuelListIntent = new Intent(appContext, FuelActivity.class);
        fuelListIntent.putExtra(FuelActivity.EXTRA_FUEL_LIST_MODE, true);
        try (ActivityController<FuelActivity> fuelListAc = Robolectric.buildActivity(FuelActivity.class, fuelListIntent).setup()) {
            FuelActivity fuelList = fuelListAc.get();
            flushAsync();
            assertTrue(fuelList.getSupportFragmentManager().findFragmentById(R.id.boundary_fragment_container) instanceof FuelTabFragment);
        }

        // 5. MaintenanceActivity: list mode & detail / service submission mode
        try (ActivityController<MaintenanceActivity> maintAc = Robolectric.buildActivity(MaintenanceActivity.class).setup()) {
            MaintenanceActivity maint = maintAc.get();
            flushAsync();
            assertNotNull(maint.getMaintenanceController());
            assertTrue(maint.getSupportFragmentManager().findFragmentById(R.id.boundary_fragment_container) instanceof MaintenanceTabFragment);
            maint.showMaintenanceList();
        }
        Intent maintDetailIntent = new Intent(appContext, MaintenanceActivity.class);
        maintDetailIntent.putExtra(Constants.EXTRA_MAINTENANCE_ITEM_ID, 999L);
        try (ActivityController<MaintenanceActivity> maintDetAc = Robolectric.buildActivity(MaintenanceActivity.class, maintDetailIntent).setup()) {
            MaintenanceActivity maintDet = maintDetAc.get();
            flushAsync();
            assertNotNull(maintDet.findViewById(R.id.maintDetailRoot));
        }

        // 6. ExpenseActivity: receipt capture/OCR form directly + supports expenses analytics list mode
        try (ActivityController<ExpenseActivity> expAc = Robolectric.buildActivity(ExpenseActivity.class).setup()) {
            ExpenseActivity exp = expAc.get();
            assertNotNull(exp.getExpenseController());
            assertNotNull(exp.findViewById(R.id.scannerRoot));
            assertNotNull(exp.findViewById(R.id.btnConfirmExpense));
        }
        Intent expListIntent = new Intent(appContext, ExpenseActivity.class);
        expListIntent.putExtra(ExpenseActivity.EXTRA_EXPENSE_LIST_MODE, true);
        try (ActivityController<ExpenseActivity> expListAc = Robolectric.buildActivity(ExpenseActivity.class, expListIntent).setup()) {
            ExpenseActivity expList = expListAc.get();
            flushAsync();
            assertTrue(expList.getSupportFragmentManager().findFragmentById(R.id.boundary_fragment_container) instanceof ExpensesTabFragment);
        }

        // 7. AssistantActivity: standalone companion hosting live AssistantFragment & AIAdvisorController
        try (ActivityController<AssistantActivity> aiAc = Robolectric.buildActivity(AssistantActivity.class).setup()) {
            AssistantActivity ai = aiAc.get();
            flushAsync();
            assertNotNull(ai.getAiAdvisorController());
            assertTrue(ai.getSupportFragmentManager().findFragmentById(R.id.boundary_fragment_container) instanceof AssistantFragment);
            ai.displayAdvice();
        }
    }

    // -------------------------------------------------------------------------
    // 9 & 10. Controller & Repository Encapsulation, Wipe, Backup, and Patterns
    // -------------------------------------------------------------------------

    @Test
    public void test09_controllersAndSettingsRepositoryEncapsulatePersistenceAndWipe() throws Exception {
        VehicleController vehicleController = new VehicleController();
        AtomicReference<Vehicle> regRef = new AtomicReference<>();
        vehicleController.registerVehicleAsync(
                "Honda", "Civic", 2022, "Petrol", "LEA-1001", "1800cc", "Sedan", 24000.0, null,
                regRef::set);
        flushAsync();
        Vehicle active = regRef.get();
        assertNotNull(active);

        // ExpenseController: draft receipt + confirmed expense + MonthlySpendingPoint conversion inside repository
        ExpenseController expenseController = new ExpenseController();
        AtomicReference<ReceiptData> draftRef = new AtomicReference<>();
        expenseController.saveDraftReceiptAsync(
                null, "TOTAL PARCO PKR 4500", "Total Parco", "4500", "310", "14.5", "08 Dec 2026", 0.9f,
                draftRef::set);
        flushAsync();
        assertNotNull(draftRef.get());
        assertTrue(draftRef.get().hasRequiredFields());
        assertEquals("Total Parco", draftRef.get().getMerchantText());

        AtomicReference<Boolean> doneRef = new AtomicReference<>(false);
        expenseController.addGeneralExpenseAsync(
                active.getVehicleId(), "Other", "Oil Top-up", 1800.0, "Today",
                draftRef.get().getReceiptId(), null, () -> doneRef.set(true));
        flushAsync();
        assertTrue(doneRef.get());

        AtomicReference<ExpenseController.ExpensesTabBundle> expBundleRef = new AtomicReference<>();
        expenseController.getExpensesTabBundleAsync("All", "", expBundleRef::set);
        flushAsync();
        assertNotNull(expBundleRef.get());
        assertEquals(1, expBundleRef.get().expenses.size());
        assertFalse(expBundleRef.get().monthlyTotals.isEmpty());
        for (MonthlySpendingPoint pt : expBundleRef.get().monthlyTotals) {
            assertTrue(pt.totalAmount >= 0.0);
        }
        assertFalse(MonthlySpendingChartView.buildBarData(expBundleRef.get().monthlyTotals).isEmpty());

        // FuelController: attribution URL & FuelPriceInfo via FuelPriceProvider Strategy
        RepositoryProvider.get().setFuelPriceProviderForTesting(new FuelPriceProvider() {
            @Override
            public void fetchLatestPriceAsync(String rawFuelType, boolean forceRefresh,
                                              com.example.pitstoppro.data.repository.ResultCallback<FuelPriceQuote> cb) {
                cb.onResult(getLatestPriceSync(rawFuelType, forceRefresh));
            }

            @Override
            public FuelPriceQuote getLatestPriceSync(String rawFuelType, boolean forceRefresh) {
                return new FuelPriceQuote(FuelPriceProductType.PETROL, 279.75, "2026-12-01",
                        "ek litre (OGRA)", System.currentTimeMillis(), "verified", false, false, false, null);
            }
        });
        FuelController fuelController = new FuelController();
        assertEquals("https://eklitre.pk/data/", fuelController.getFuelPriceAttributionUrl());
        AtomicReference<FuelPriceInfo> priceInfoRef = new AtomicReference<>();
        fuelController.fetchLatestFuelPriceAsync("Petrol", false, priceInfoRef::set);
        assertNotNull(priceInfoRef.get());
        assertTrue(priceInfoRef.get().hasValidPrice());
        assertEquals(279.75, priceInfoRef.get().pricePerLitrePkr, 0.01);

        // TripTrackingController: TripConfirmationBundle
        Trip cand = PitStopDatabase.DB_EXECUTOR.submit(() -> {
            Trip started = RepositoryProvider.get().getTrips().startCandidateTripSync(active.getVehicleId(), "Start");
            RepositoryProvider.get().getTrips().finalizeAsPendingConfirmationSync(started.getTripId(), 6.5, "End", 32.0);
            return started;
        }).get(5, TimeUnit.SECONDS);

        TripTrackingController tripController = new TripTrackingController();
        AtomicReference<TripTrackingController.TripConfirmationBundle> confirmBundleRef = new AtomicReference<>();
        tripController.getTripConfirmationBundleAsync(cand.getTripId(), confirmBundleRef::set);
        flushAsync();
        assertNotNull(confirmBundleRef.get());
        assertNotNull(confirmBundleRef.get().trip);
        assertEquals(1, confirmBundleRef.get().nonArchivedVehicles.size());

        // SettingsController -> AppDataRepository: export ZIP + clear all data + restore ZIP round-trip
        SettingsController settingsController = new SettingsController();
        settingsController.setAutoTripTrackingEnabled(true);
        settingsController.setMaintenanceAlertsEnabled(false);
        assertTrue(settingsController.isAutoTripTrackingEnabled());
        assertFalse(settingsController.isMaintenanceAlertsEnabled());

        File backupZip = new File(tempFolder.getRoot(), "scd-full-backup.zip");
        AtomicReference<SettingsController.BackupExportSummary> exportRef = new AtomicReference<>();
        settingsController.exportAllDataBackupAsync(appContext, Uri.fromFile(backupZip), exportRef::set);
        flushAsync();
        assertNotNull(exportRef.get());
        assertTrue(exportRef.get().success);
        assertTrue(exportRef.get().recordCount >= 3);

        // Clear all local data via SettingsController -> AppDataRepository
        AtomicReference<Boolean> clearedRef = new AtomicReference<>(false);
        settingsController.clearAllLocalDataAsync(appContext, () -> clearedRef.set(true));
        flushAsync();
        assertTrue(clearedRef.get());
        assertFalse(settingsController.isAutoTripTrackingEnabled());
        AtomicReference<Vehicle> afterClearRef = new AtomicReference<>(active);
        vehicleController.getActiveVehicleAsync(afterClearRef::set);
        flushAsync();
        assertNull(afterClearRef.get());

        // Restore staged ZIP via SettingsController -> AppDataRepository
        AtomicReference<SettingsController.StagedBackupPreview> previewRef = new AtomicReference<>();
        settingsController.inspectAndStageBackupAsync(appContext, Uri.fromFile(backupZip), previewRef::set);
        flushAsync();
        assertNotNull(previewRef.get());
        assertTrue(previewRef.get().valid);
        assertEquals(1, previewRef.get().vehicleCount);

        AtomicReference<SettingsController.BackupRestoreSummary> restoreRef = new AtomicReference<>();
        settingsController.restoreStagedBackupAsync(appContext, previewRef.get(), restoreRef::set);
        flushAsync();
        assertNotNull(restoreRef.get());
        assertTrue(restoreRef.get().success);
        assertTrue(settingsController.isAutoTripTrackingEnabled());
        AtomicReference<Vehicle> afterRestoreRef = new AtomicReference<>();
        vehicleController.getActiveVehicleAsync(afterRestoreRef::set);
        flushAsync();
        assertNotNull(afterRestoreRef.get());

        try (ActivityController<SettingsActivity> settingsAc = Robolectric.buildActivity(SettingsActivity.class).setup()) {
            SettingsActivity settingsAct = settingsAc.get();
            CheckBox cbAuto = settingsAct.findViewById(R.id.cbAutoTracking);
            assertTrue(cbAuto.isChecked());
        }
    }

    @Test
    public void test10_designPatternsParticipantsOperateCorrectly() {
        // Strategy Pattern: interchangeable station lookup strategies
        StationLookupProvider localStrategy = new LocalStationDatasetProvider();
        StationLookupProvider overpassStrategy = new OverpassStationLookupProvider(appContext);
        assertNotNull(localStrategy.findNearestStation(31.5150, 74.3487, 300.0));
        assertNotNull(overpassStrategy);

        // Adapter Pattern: Android RecyclerView.Adapter adapts FuelRecord domain objects to list ViewHolders
        FuelRecord sampleRecord = new FuelRecord(
                1L, 1L, LocalDateTime.now(), BigDecimal.valueOf(3000),
                "PSO", "08 Dec 2026", 12000.0, 10.7, BigDecimal.valueOf(280.0),
                true, "Petrol", 13.5);
        FuelRecordAdapter adapter = new FuelRecordAdapter(Collections.singletonList(sampleRecord), r -> {});
        assertEquals(1, adapter.getItemCount());

        // Observer Pattern: LiveData<LiveTrackingState> notifies observers of active tracking updates
        List<TripTrackingService.LiveTrackingState> observedStates = new ArrayList<>();
        Observer<TripTrackingService.LiveTrackingState> observer = observedStates::add;
        TripTrackingService.getLiveState().observeForever(observer);
        try {
            assertFalse(observedStates.isEmpty());
        } finally {
            TripTrackingService.getLiveState().removeObserver(observer);
        }
    }
}
