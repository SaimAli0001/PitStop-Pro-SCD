package com.example.pitstoppro;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Application;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;

import com.example.pitstoppro.boundary.SettingsActivity;

import com.example.pitstoppro.control.ExpenseController;
import com.example.pitstoppro.control.FuelController;
import com.example.pitstoppro.control.FuelEconomyCalculator;
import com.example.pitstoppro.control.OdometerRecalculationEngine;
import com.example.pitstoppro.control.VehicleContextBuilder;
import com.example.pitstoppro.data.backup.BackupExportManager;
import com.example.pitstoppro.data.backup.BackupImportManager;
import com.example.pitstoppro.data.backup.CsvRecordCodec;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.remote.AiDiagnoseRequestDto;
import com.example.pitstoppro.data.repository.AppDataRepository;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.TripRepository;
import com.example.pitstoppro.entity.Expense;
import com.example.pitstoppro.entity.FuelEconomySummary;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.GeneralExpense;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.exception.BackupPersistenceException;
import com.example.pitstoppro.exception.ValidationException;
import com.example.pitstoppro.service.AppLifecycleQuiesceCoordinator;
import com.example.pitstoppro.service.TripTrackingService;
import com.example.pitstoppro.utils.ImageLoadUtils;
import com.google.gson.JsonSyntaxException;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowContentResolver;
import org.robolectric.shadows.ShadowLooper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Verifies SCD Phase A requirements: method contracts, custom exceptions, Java Streams
 * transformations, CSV persistence round-trips, multi-threaded race prevention, and zero
 * empty catch blocks in production Java code.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class ScdPhaseAComplianceTest {

    private Application appContext;
    private PitStopDatabase db;
    private AppDataRepository appDataRepo;

    @Before
    public void setUp() throws Exception {
        AppLifecycleQuiesceCoordinator.resetForTesting();
        appContext = ApplicationProvider.getApplicationContext();
        RepositoryProvider.init(appContext);
        db = RepositoryProvider.get().getDatabase();
        appDataRepo = RepositoryProvider.get().getAppData();
        onDb(() -> {
            db.wipeAllUserData();
            RepositoryProvider.get().getSettings().clearAll();
            ImageLoadUtils.clearAllPermanentMedia(appContext);
            return null;
        });
    }

    @After
    public void tearDown() throws Exception {
        AppLifecycleQuiesceCoordinator.resetForTesting();
        onDb(() -> {
            ImageLoadUtils.clearAllPermanentMedia(appContext);
            RepositoryProvider.resetForTesting();
            return null;
        });
    }

    private <T> T onDb(Callable<T> task) throws Exception {
        return PitStopDatabase.DB_EXECUTOR.submit(task).get(10, TimeUnit.SECONDS);
    }

    // -------------------------------------------------------------------------
    // 1. Contracts & Custom Exceptions
    // -------------------------------------------------------------------------

    @Test
    public void fuelController_requireValidFuelEntry_enforcesContractsWithValidationException() {
        FuelController controller = new FuelController();
        FuelEconomySummary baseline = new FuelEconomySummary(14.0, 1, 280.0, 20.0, 0.0, true, 10_000.0);

        double litres = controller.requireValidFuelEntry(baseline, 5600.0, 280.0, 10_250.0, true);
        assertEquals(20.0, litres, 0.001);

        try {
            controller.requireValidFuelEntry(baseline, -100.0, 280.0, 10_250.0, true);
            fail("Expected ValidationException for negative amount");
        } catch (ValidationException ex) {
            assertEquals(ValidationException.ERROR_CODE, ex.getErrorCode());
            assertEquals("amountPkr", ex.getFieldName());
        }

        try {
            controller.requireValidFuelEntry(baseline, 5600.0, 280.0, 10_000.0, true);
            fail("Expected ValidationException for non-increasing full-tank odometer");
        } catch (ValidationException ex) {
            assertEquals("odometerKm", ex.getFieldName());
            assertTrue(ex.getMessage().contains("higher than the previous full-tank baseline"));
        }

        try {
            controller.requireValidFuelEntry(baseline, 5600.0, 280.0, -5.0, false);
            fail("Expected ValidationException for negative odometer");
        } catch (ValidationException ex) {
            assertEquals("odometerKm", ex.getFieldName());
        }

        assertNotNull(controller.validateAgainstSummary(baseline, 0.0, 280.0, 10_100.0, false));
    }

    @Test
    public void odometerEngine_recalculateOrThrow_enforcesPreconditionsAndPreservesCompatibility() {
        try {
            OdometerRecalculationEngine.recalculateOrThrow(-10.0, Collections.emptyList(), Collections.emptyList());
            fail("Expected ValidationException for negative baseline");
        } catch (ValidationException ex) {
            assertEquals("startingOdometerKm", ex.getFieldName());
        }

        try {
            OdometerRecalculationEngine.AppliedTripRecord badTrip =
                    new OdometerRecalculationEngine.AppliedTripRecord(7L, Double.NaN, 1000L, 0, 0);
            OdometerRecalculationEngine.recalculateOrThrow(1000.0, Collections.singletonList(badTrip), Collections.emptyList());
            fail("Expected ValidationException for NaN trip distance");
        } catch (ValidationException ex) {
            assertEquals("distanceKm", ex.getFieldName());
        }

        OdometerRecalculationEngine.RecalculationResult unsafeCompat =
                OdometerRecalculationEngine.recalculate(Double.NaN, Collections.emptyList(), Collections.emptyList());
        assertFalse(unsafeCompat.safe);
    }

    @Test
    public void backupExport_parseBackupJsonOrThrow_preservesCauseInBackupPersistenceException() {
        try {
            BackupExportManager.parseBackupJsonOrThrow("{ not-valid-json");
            fail("Expected BackupPersistenceException");
        } catch (BackupPersistenceException ex) {
            assertEquals(BackupPersistenceException.ERROR_CODE, ex.getErrorCode());
            assertEquals(BackupPersistenceException.Phase.STAGE_VALIDATION, ex.getPhase());
            assertFalse(ex.isDatabaseCommitted());
            assertTrue("Expected original JsonSyntaxException cause to be preserved",
                    ex.getCause() instanceof JsonSyntaxException);
        }
        assertFalse(BackupExportManager.validateBackupJson("{ not-valid-json"));
    }

    // -------------------------------------------------------------------------
    // 2. Java Streams Transformations
    // -------------------------------------------------------------------------

    @Test
    public void streamsTransformations_preserveNullSafetyOrderingAndSummaries() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 15, 10, 30);
        List<Expense> expenses = Arrays.asList(
                new GeneralExpense(1L, 1L, now, BigDecimal.valueOf(500), "Wash", "Today", "Other", null),
                null,
                new GeneralExpense(2L, 1L, now, BigDecimal.valueOf(1200), "Oil", "Today", "Maintenance", null),
                new GeneralExpense(3L, 1L, now, BigDecimal.valueOf(300), "Parking", "Today", "Other", null)
        );
        Map<String, Double> grouped = ExpenseController.aggregateTotalsByCategory(expenses);
        assertEquals(Arrays.asList("Other", "Maintenance"), new ArrayList<>(grouped.keySet()));
        assertEquals(800.0, grouped.get("Other"), 0.001);
        assertEquals(1200.0, grouped.get("Maintenance"), 0.001);

        Vehicle v = new Vehicle(1L, "Honda", "Civic", 2024, "ABC-1", "Petrol", "1800cc", "Sedan", 10_000.0, 10_000.0, null, true);
        MaintenanceItem m1 = new MaintenanceItem(1L, 1L, "Engine Oil", "Oil Change", 5000.0, 500.0, 9000.0, "Last Month", 14000.0, MaintenanceStatus.ON_TRACK);
        FuelRecord f1 = new FuelRecord(10L, 1L, now, BigDecimal.valueOf(5600), "PSO", "Today", 10000.0, 20.0, BigDecimal.valueOf(280), true, "Petrol", 0.0);
        FuelRecord f2 = new FuelRecord(10L, 1L, now, BigDecimal.valueOf(5600), "PSO", "Today", 10000.0, 20.0, BigDecimal.valueOf(280), true, "Petrol", 0.0); // dup
        FuelRecord f3 = new FuelRecord(11L, 1L, now.plusDays(1), BigDecimal.valueOf(5600), "Shell", "Next", 10300.0, 20.0, BigDecimal.valueOf(280), true, "Petrol", 0.0);
        List<FuelRecord> rawFuel = Arrays.asList(f3, null, f1, f2);
        FuelEconomySummary summary = FuelEconomyCalculator.recalculateForVehicle(rawFuel);
        assertEquals(1, summary.getCompletedCyclesCount());
        assertEquals(15.0, summary.getAverageEconomyKmL(), 0.001);
        // Input list order must remain untouched
        assertEquals(f3, rawFuel.get(0));

        AiDiagnoseRequestDto.VehicleContextDto dto = VehicleContextBuilder.build(
                v, summary, Arrays.asList(m1, null), Arrays.asList(f1, null));
        assertTrue(dto.maintenanceSummary.contains("Engine Oil: ON_TRACK (due 14000 km)"));
        assertTrue(dto.recentFuelSummary.contains("20.0L @ 10000 km (Full)"));
    }

    // -------------------------------------------------------------------------
    // 3. RFC-4180 CSV Persistence Round-Trip & Error Handling
    // -------------------------------------------------------------------------

    @Test
    public void csvCodec_fuelAndExpenseRoundTripsAndValidationErrors() throws Exception {
        LocalDateTime dt = LocalDateTime.of(2026, 12, 10, 14, 15, 0);
        List<FuelRecord> originalFuel = Collections.singletonList(
                new FuelRecord(101L, 7L, dt, new BigDecimal("5600.50"),
                        "PSO \"Main\", Road", "2026-12-10", 12500.5, 20.0,
                        new BigDecimal("280.025"), true, "Hi-Octane", 14.25));
        String fuelCsv = CsvRecordCodec.exportFuelRecordsToCsv(originalFuel);
        List<FuelRecord> parsedFuel = CsvRecordCodec.parseFuelRecordsCsv(fuelCsv);
        assertEquals(1, parsedFuel.size());
        assertEquals("PSO \"Main\", Road", parsedFuel.get(0).getStationName());
        assertEquals(12500.5, parsedFuel.get(0).getOdometerKm(), 0.001);
        assertTrue(parsedFuel.get(0).isFullTank());
        assertEquals(14.25, parsedFuel.get(0).getCycleEconomyKmL(), 0.001);

        // Room -> AppDataRepository CSV export integration
        Vehicle veh = onDb(() -> RepositoryProvider.get().getVehicles().registerVehicleSync(
                "Toyota", "Corolla", 2023, "Petrol", "CSV-1", "1600cc", "Sedan", 8000.0, null));
        onDb(() -> RepositoryProvider.get().getFuel().saveFuelEntrySync(
                veh.getVehicleId(), 2800.0, 280.0, 10.0, 8200.0, true, "Petrol", "Shell, F-7", "Today", null, null, null));
        String roomFuelCsv = onDb(() -> appDataRepo.exportVehicleFuelCsvSync(veh.getVehicleId()));
        assertEquals(1, CsvRecordCodec.parseFuelRecordsCsv(roomFuelCsv).size());

        String roomExpenseCsv = onDb(() -> appDataRepo.exportVehicleExpensesCsvSync(veh.getVehicleId()));
        List<Expense> parsedRoomExpenses = CsvRecordCodec.parseExpensesCsv(roomExpenseCsv);
        assertEquals(1, parsedRoomExpenses.size());
        assertEquals("Fuel", parsedRoomExpenses.get(0).getCategory());
        assertEquals("Today", parsedRoomExpenses.get(0).getDateLabel());

        try {
            CsvRecordCodec.parseFuelRecordsCsv("wrong,header\n1,2\n");
            fail("Expected ValidationException for invalid CSV header");
        } catch (ValidationException ex) {
            assertEquals("header", ex.getFieldName());
        }

        try {
            CsvRecordCodec.parseExpensesCsv(CsvRecordCodec.EXPENSE_HEADER + "\nbad,1,,Other,Wash,100,Today\n");
            fail("Expected ValidationException for invalid numeric ID");
        } catch (ValidationException ex) {
            assertEquals("expense_id", ex.getFieldName());
        }
    }

    @Test
    public void csvCodec_strictRfc4180EscapingAndDomainValidation() {
        // Valid CRLF, commas, escaped quotes, embedded newline, and empty optional fields
        String complexFuelCsv = CsvRecordCodec.FUEL_HEADER + "\r\n"
                + "201,9,2026-12-10T09:30:00,\"PSO \"\"Main\"\",\nRing Road\",,15000.0,12.5,280.0,3500.0,true,0.0\r\n"
                + "202,9,,Shell,Petrol,15300.0,10.0,285.0,2850.0,false,14.5\r\n";
        List<FuelRecord> parsed = CsvRecordCodec.parseFuelRecordsCsv(complexFuelCsv);
        assertEquals(2, parsed.size());
        assertEquals("PSO \"Main\",\nRing Road", parsed.get(0).getStationName());
        assertEquals("", parsed.get(0).getFuelGrade());
        assertNullDateCheck(parsed.get(1).getDate());

        // Reject quote inside unquoted field
        assertThrowsValidation("csv", () -> CsvRecordCodec.parseFuelRecordsCsv(
                CsvRecordCodec.FUEL_HEADER + "\n1,1,,PS\"O,Petrol,100,10,280,2800,true,0\n"));

        // Reject trailing characters after closing quote
        assertThrowsValidation("csv", () -> CsvRecordCodec.parseFuelRecordsCsv(
                CsvRecordCodec.FUEL_HEADER + "\n1,1,,\"PSO\"extra,Petrol,100,10,280,2800,true,0\n"));

        // Reject unterminated quote
        assertThrowsValidation("csv", () -> CsvRecordCodec.parseFuelRecordsCsv(
                CsvRecordCodec.FUEL_HEADER + "\n1,1,,\"PSO,Petrol,100,10,280,2800,true,0\n"));

        // Reject negative odometer
        assertThrowsValidation("odometer_km", () -> CsvRecordCodec.parseFuelRecordsCsv(
                CsvRecordCodec.FUEL_HEADER + "\n1,1,,PSO,Petrol,-1,10,280,2800,true,0\n"));

        // Reject non-positive litres
        assertThrowsValidation("litres", () -> CsvRecordCodec.parseFuelRecordsCsv(
                CsvRecordCodec.FUEL_HEADER + "\n1,1,,PSO,Petrol,100,0,280,2800,true,0\n"));

        // Reject non-positive price per litre
        assertThrowsValidation("price_per_litre_pkr", () -> CsvRecordCodec.parseFuelRecordsCsv(
                CsvRecordCodec.FUEL_HEADER + "\n1,1,,PSO,Petrol,100,10,0,2800,true,0\n"));

        // Reject negative amount
        assertThrowsValidation("amount_pkr", () -> CsvRecordCodec.parseFuelRecordsCsv(
                CsvRecordCodec.FUEL_HEADER + "\n1,1,,PSO,Petrol,100,10,280,-50,true,0\n"));

        // Reject NaN / Infinity
        assertThrowsValidation("odometer_km", () -> CsvRecordCodec.parseFuelRecordsCsv(
                CsvRecordCodec.FUEL_HEADER + "\n1,1,,PSO,Petrol,NaN,10,280,2800,true,0\n"));
        assertThrowsValidation("litres", () -> CsvRecordCodec.parseFuelRecordsCsv(
                CsvRecordCodec.FUEL_HEADER + "\n1,1,,PSO,Petrol,100,Infinity,280,2800,true,0\n"));

        // Reject negative expense amount
        assertThrowsValidation("amount_pkr", () -> CsvRecordCodec.parseExpensesCsv(
                CsvRecordCodec.EXPENSE_HEADER + "\n1,1,,Other,Toll,-10,Today\n"));
    }

    private static void assertNullDateCheck(LocalDateTime dt) {
        assertEquals(null, dt);
    }

    private static void assertThrowsValidation(String expectedField, Runnable action) {
        try {
            action.run();
            fail("Expected ValidationException for field '" + expectedField + "'");
        } catch (ValidationException ex) {
            assertEquals(expectedField, ex.getFieldName());
        }
    }

    @Test
    public void appDataRepository_streamingCsvExport_handlesEmptyPopulatedErrorsAndSettingsUi() throws Exception {
        Vehicle veh = onDb(() -> RepositoryProvider.get().getVehicles().registerVehicleSync(
                "Honda", "Civic", 2024, "Petrol", "STR-1", "1800cc", "Sedan", 5000.0, null));

        // Empty dataset exports valid header with emptyDataset == true
        ByteArrayOutputStream emptyFuelOut = new ByteArrayOutputStream();
        AppDataRepository.CsvExportOutcome emptyFuel = onDb(
                () -> appDataRepo.exportVehicleFuelCsvToStreamSync(veh.getVehicleId(), emptyFuelOut));
        assertTrue(emptyFuel.success);
        assertTrue(emptyFuel.emptyDataset);
        assertEquals(0, emptyFuel.rowCount);
        assertEquals(CsvRecordCodec.FUEL_HEADER + "\n",
                new String(emptyFuelOut.toByteArray(), StandardCharsets.UTF_8));

        ByteArrayOutputStream emptyExpOut = new ByteArrayOutputStream();
        AppDataRepository.CsvExportOutcome emptyExp = onDb(
                () -> appDataRepo.exportVehicleExpensesCsvToStreamSync(veh.getVehicleId(), emptyExpOut));
        assertTrue(emptyExp.success);
        assertTrue(emptyExp.emptyDataset);
        assertEquals(0, emptyExp.rowCount);

        // Populated dataset streams accurately
        onDb(() -> RepositoryProvider.get().getFuel().saveFuelEntrySync(
                veh.getVehicleId(), 5600.0, 280.0, 20.0, 5200.0, true, "Petrol", "PSO, Gulberg", "Today", null, null, null));
        ByteArrayOutputStream popFuelOut = new ByteArrayOutputStream();
        AppDataRepository.CsvExportOutcome popFuel = onDb(
                () -> appDataRepo.exportVehicleFuelCsvToStreamSync(veh.getVehicleId(), popFuelOut));
        assertTrue(popFuel.success);
        assertFalse(popFuel.emptyDataset);
        assertEquals(1, popFuel.rowCount);
        assertEquals(1, CsvRecordCodec.parseFuelRecordsCsv(
                new String(popFuelOut.toByteArray(), StandardCharsets.UTF_8)).size());

        // Failing OutputStream reports clean failure outcome instead of throwing
        OutputStream failingOut = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw new IOException("Disk full");
            }
        };
        AppDataRepository.CsvExportOutcome failOutcome = onDb(
                () -> appDataRepo.exportVehicleFuelCsvToStreamSync(veh.getVehicleId(), failingOut));
        assertFalse(failOutcome.success);
        assertTrue(failOutcome.errorMessage.contains("Failed to write"));

        // Verify SettingsActivity exposes both CSV export rows
        try (ActivityController<SettingsActivity> ac = Robolectric.buildActivity(SettingsActivity.class).setup()) {
            SettingsActivity settings = ac.get();
            assertNotNull(settings.findViewById(R.id.rowExportFuelCsv));
            assertNotNull(settings.findViewById(R.id.rowExportExpensesCsv));
        }
    }

    @Test
    public void appDataRepository_asyncCsvExport_handlesErrorsAndDropsStaleCallbacksAfterQuiesce() throws Exception {
        // 1. No active vehicle selected -> clean error callback
        AtomicReference<AppDataRepository.CsvExportOutcome> noVehRef = new AtomicReference<>();
        appDataRepo.exportActiveVehicleFuelCsvToUriAsync(Uri.parse("content://invalid/test.csv"), noVehRef::set);
        PitStopDatabase.DB_EXECUTOR.submit(() -> null).get(10, TimeUnit.SECONDS);
        ShadowLooper.idleMainLooper();
        assertNotNull(noVehRef.get());
        assertFalse(noVehRef.get().success);
        assertTrue(noVehRef.get().errorMessage.contains("No active vehicle"));

        // 2. Null Uri & failing OutputStream via ContentResolver -> clean error callbacks without killing DB_EXECUTOR
        AtomicReference<AppDataRepository.CsvExportOutcome> nullUriRef = new AtomicReference<>();
        appDataRepo.exportActiveVehicleFuelCsvToUriAsync(null, nullUriRef::set);
        ShadowLooper.idleMainLooper();
        assertNotNull(nullUriRef.get());
        assertFalse(nullUriRef.get().success);

        onDb(() -> RepositoryProvider.get().getVehicles().registerVehicleSync(
                "Toyota", "Corolla", 2024, "Petrol", "URI-1", "1600cc", "Sedan", 1000.0, null));
        Uri failingUri = Uri.parse("content://com.example.pitstoppro.test/failing.csv");
        ShadowContentResolver shadowCr = Shadow.extract(appContext.getContentResolver());
        shadowCr.registerOutputStream(failingUri, new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw new IOException("Simulated SAF write failure");
            }
        });
        AtomicReference<AppDataRepository.CsvExportOutcome> badUriRef = new AtomicReference<>();
        appDataRepo.exportActiveVehicleExpensesCsvToUriAsync(failingUri, badUriRef::set);
        PitStopDatabase.DB_EXECUTOR.submit(() -> null).get(10, TimeUnit.SECONDS);
        ShadowLooper.idleMainLooper();
        assertNotNull(badUriRef.get());
        assertFalse(badUriRef.get().success);
        assertTrue(badUriRef.get().errorMessage.contains("Failed to write"));

        // 3. Stale generation cancellation: callback must NEVER fire after a quiesce cycle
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

        AtomicBoolean staleCallbackInvoked = new AtomicBoolean(false);
        appDataRepo.exportActiveVehicleFuelCsvToUriAsync(
                Uri.parse("file:///nonexistent_dir_pitstop/stale.csv"),
                res -> staleCallbackInvoked.set(true));

        try (AppLifecycleQuiesceCoordinator.QuiesceToken ignored =
                     AppLifecycleQuiesceCoordinator.beginQuiesce(appContext, "csv_stale_test")) {
            assertTrue(AppLifecycleQuiesceCoordinator.isQuiescing());
        }
        releaseBlocker.countDown();
        PitStopDatabase.DB_EXECUTOR.submit(() -> null).get(10, TimeUnit.SECONDS);
        ShadowLooper.idleMainLooper();
        assertFalse("Stale CSV export callback must be dropped after quiesce", staleCallbackInvoked.get());
    }

    @Test
    public void fuelEconomyCalculator_rejectsNonFiniteValuesWithoutPoisoningValidCycles() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 1, 8, 0);
        FuelRecord validBase = new FuelRecord(1L, 1L, now, BigDecimal.valueOf(5600), "PSO", "D1", 10_000.0, 20.0, BigDecimal.valueOf(280), true, "Petrol", 0.0);
        FuelRecord nanLitres = new FuelRecord(2L, 1L, now.plusDays(1), BigDecimal.valueOf(2800), "Shell", "D2", 10_150.0, Double.NaN, BigDecimal.valueOf(280), false, "Petrol", 99.0);
        FuelRecord infOdo = new FuelRecord(3L, 1L, now.plusDays(2), BigDecimal.valueOf(2800), "Shell", "D3", Double.POSITIVE_INFINITY, 10.0, BigDecimal.valueOf(280), true, "Petrol", 88.0);
        FuelRecord validNext = new FuelRecord(4L, 1L, now.plusDays(3), BigDecimal.valueOf(5600), "Total", "D4", 10_300.0, 20.0, BigDecimal.valueOf(280), true, "Petrol", 0.0);

        FuelEconomySummary summary = FuelEconomyCalculator.recalculateForVehicle(
                Arrays.asList(validBase, nanLitres, infOdo, validNext));
        assertEquals(1, summary.getCompletedCyclesCount());
        assertEquals(15.0, summary.getAverageEconomyKmL(), 0.001);
        assertEquals(0.0, nanLitres.getCycleEconomyKmL(), 0.001);
        assertEquals(0.0, infOdo.getCycleEconomyKmL(), 0.001);
    }

    // -------------------------------------------------------------------------
    // 4. Multi-Threaded Concurrency & Race-Condition Prevention
    // -------------------------------------------------------------------------

    @Test
    public void concurrentBackupRestore_rejectsOverlappingCallerAndReleasesLocks() throws Exception {
        onDb(() -> RepositoryProvider.get().getVehicles().registerVehicleSync(
                "Honda", "City", 2024, "Petrol", "CON-1", "1500cc", "Sedan", 4000.0, null));
        byte[] zipBytes = onDb(() -> {
            BackupExportManager.BackupPayload payload = BackupExportManager.buildFullBackupPayloadSync(appContext);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            BackupExportManager.writePayloadToZipStream(payload, baos);
            return baos.toByteArray();
        });
        BackupImportManager.StagedBackup s1 = BackupImportManager.inspectAndStageZipFromStreamSync(
                appContext, new ByteArrayInputStream(zipBytes));
        BackupImportManager.StagedBackup s2 = BackupImportManager.inspectAndStageZipFromStreamSync(
                appContext, new ByteArrayInputStream(zipBytes));

        CountDownLatch insideFirstRestore = new CountDownLatch(1);
        CountDownLatch releaseFirstRestore = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<BackupImportManager.RestoreResult> f1 = pool.submit(() ->
                    BackupImportManager.restoreStagedBackupInternal(
                            appContext, s1, () -> {
                                insideFirstRestore.countDown();
                                try {
                                    releaseFirstRestore.await(10, TimeUnit.SECONDS);
                                } catch (InterruptedException ignored) {
                                    Thread.currentThread().interrupt();
                                }
                            }, null, null));

            assertTrue(insideFirstRestore.await(5, TimeUnit.SECONDS));
            BackupImportManager.RestoreResult overlapping =
                    BackupImportManager.restoreStagedBackupSync(appContext, s2);
            assertFalse(overlapping.success);
            assertTrue(overlapping.errorMessage.contains("already in progress"));

            releaseFirstRestore.countDown();
            BackupImportManager.RestoreResult firstResult = f1.get(10, TimeUnit.SECONDS);
            assertTrue("First restore should succeed: " + firstResult.errorMessage, firstResult.success);
        } finally {
            pool.shutdownNow();
            BackupImportManager.cleanupStagedBackup(s2);
        }

        assertFalse(BackupImportManager.isRestoreInProgress());
        assertFalse(AppLifecycleQuiesceCoordinator.isQuiescing());
    }

    @Test
    public void concurrentPersistSampleIfActive_rejectsPreQuiesceWritersAndAllowsPostQuiesce() throws Exception {
        Vehicle v = onDb(() -> RepositoryProvider.get().getVehicles().registerVehicleSync(
                "Suzuki", "Alto", 2024, "Petrol", "SMP-1", "660cc", "Hatchback", 1000.0, null));
        Trip trip = onDb(() -> RepositoryProvider.get().getTrips().startTripSync(
                v.getVehicleId(), TripRepository.SOURCE_AUTO_GPS, "Start"));

        long preGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        try (AppLifecycleQuiesceCoordinator.QuiesceToken ignored =
                     AppLifecycleQuiesceCoordinator.beginQuiesce(appContext, "concurrency_test")) {
            assertFalse(TripTrackingService.persistSampleIfActive(
                    preGen, trip.getTripId(), 31.5, 74.3, 30.0, 5.0f, System.currentTimeMillis(), true));
        }

        int threadCount = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        AtomicInteger staleWrites = new AtomicInteger(0);
        AtomicInteger freshWrites = new AtomicInteger(0);
        try {
            long postGen = AppLifecycleQuiesceCoordinator.currentGeneration();
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threadCount; i++) {
                final int idx = i;
                futures.add(pool.submit(() -> {
                    if (TripTrackingService.persistSampleIfActive(
                            preGen, trip.getTripId(), 31.5, 74.3, 35.0, 5.0f, 1000L + idx, true)) {
                        staleWrites.incrementAndGet();
                    }
                    if (TripTrackingService.persistSampleIfActive(
                            postGen, trip.getTripId(), 31.51, 74.31, 40.0, 5.0f, 2000L + idx, true)) {
                        freshWrites.incrementAndGet();
                    }
                }));
            }
            for (Future<?> f : futures) {
                f.get(10, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertEquals(0, staleWrites.get());
        assertEquals(threadCount, freshWrites.get());
        assertEquals(threadCount, onDb(() -> db.tripDao().getAllSamplesForTripSync(trip.getTripId()).size()).intValue());
    }

    // -------------------------------------------------------------------------
    // 5. Static Audit Guard: Zero Empty Catch Blocks in Production Java
    // -------------------------------------------------------------------------

    @Test
    public void productionSource_containsZeroEmptyCatchBlocks() throws IOException {
        File root = new File("src/main/java/com/example/pitstoppro");
        if (!root.isDirectory()) {
            root = new File("app/src/main/java/com/example/pitstoppro");
        }
        assertTrue("Production source root must exist", root.isDirectory());

        Pattern emptyCatch = Pattern.compile("catch\\s*\\([^)]*\\)\\s*\\{\\s*(?://[^\\r\\n]*\\s*|/\\*[\\s\\S]*?\\*/\\s*)*\\}");
        List<String> violations = new ArrayList<>();
        scanForEmptyCatches(root, emptyCatch, violations);
        assertTrue("Found empty catch blocks: " + violations, violations.isEmpty());
    }

    private static void scanForEmptyCatches(File dir, Pattern pattern, List<String> violations) throws IOException {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File f : children) {
            if (f.isDirectory()) {
                scanForEmptyCatches(f, pattern, violations);
            } else if (f.getName().endsWith(".java")) {
                String content = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
                Matcher m = pattern.matcher(content);
                while (m.find()) {
                    violations.add(f.getName() + ": " + m.group().replaceAll("\\s+", " ").trim());
                }
            }
        }
    }
}
