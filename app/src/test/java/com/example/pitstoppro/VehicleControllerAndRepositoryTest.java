package com.example.pitstoppro;

import android.app.Application;

import androidx.test.core.app.ApplicationProvider;

import com.example.pitstoppro.control.VehicleAssociationPolicy;
import com.example.pitstoppro.control.VehicleController;
import com.example.pitstoppro.data.MockDataProvider;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.entity.ArchivedVehicleSummary;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.service.AppLifecycleQuiesceCoordinator;
import com.example.pitstoppro.utils.ImageLoadUtils;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Behavioral, equivalence-partition, and boundary-value tests for {@link VehicleController},
 * {@link Vehicle}, and {@link com.example.pitstoppro.data.repository.VehicleRepository}.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class VehicleControllerAndRepositoryTest {

    private Application appContext;
    private PitStopDatabase db;
    private VehicleController controller;

    @Before
    public void setUp() throws Exception {
        AppLifecycleQuiesceCoordinator.resetForTesting();
        appContext = ApplicationProvider.getApplicationContext();
        RepositoryProvider.init(appContext);
        db = RepositoryProvider.get().getDatabase();
        controller = new VehicleController();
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
        if (RepositoryProvider.isInitialized()) {
            onDb(() -> {
                ImageLoadUtils.clearAllPermanentMedia(appContext);
                RepositoryProvider.resetForTesting();
                return null;
            });
        } else {
            RepositoryProvider.resetForTesting();
        }
    }

    private <T> T onDb(Callable<T> task) throws Exception {
        return PitStopDatabase.DB_EXECUTOR.submit(task).get(10, TimeUnit.SECONDS);
    }

    private void flushDbAndMain() throws Exception {
        PitStopDatabase.DB_EXECUTOR.submit(() -> null).get(10, TimeUnit.SECONDS);
        ShadowLooper.idleMainLooper();
    }

    @Test
    public void validateVehicleInput_partitionsAndExactYearOdometerBoundaries() {
        // Required-field & format invalid partitions
        assertNotNull(controller.validateVehicleInput(null, "Civic", "2024", "Petrol", "1000"));
        assertNotNull(controller.validateVehicleInput("  ", "Civic", "2024", "Petrol", "1000"));
        assertNotNull(controller.validateVehicleInput("Honda", "", "2024", "Petrol", "1000"));
        assertNotNull(controller.validateVehicleInput("Honda", "Civic", "", "Petrol", "1000"));
        assertNotNull(controller.validateVehicleInput("Honda", "Civic", "abcd", "Petrol", "1000"));
        assertNotNull(controller.validateVehicleInput("Honda", "Civic", "2024", "Select fuel type", "1000"));
        assertNotNull(controller.validateVehicleInput("Honda", "Civic", "2024", "", "1000"));
        assertNotNull(controller.validateVehicleInput("Honda", "Civic", "2024", "Petrol", ""));
        assertNotNull(controller.validateVehicleInput("Honda", "Civic", "2024", "Petrol", "xyz"));

        // Year exact boundaries: 1949 invalid, 1950 valid, 2030 valid, 2031 invalid
        assertNotNull(controller.validateVehicleInput("Honda", "Civic", "1949", "Petrol", "0"));
        assertNull(controller.validateVehicleInput("Honda", "Civic", "1950", "Petrol", "0"));
        assertNull(controller.validateVehicleInput("Honda", "Civic", "2030", "Petrol", "0"));
        assertNotNull(controller.validateVehicleInput("Honda", "Civic", "2031", "Petrol", "0"));

        // Odometer exact boundaries: -0.01 invalid, 0 valid, NaN/Infinity invalid
        assertNotNull(controller.validateVehicleInput("Honda", "Civic", "2024", "Petrol", "-0.01"));
        assertNull(controller.validateVehicleInput("Honda", "Civic", "2024", "Petrol", "0"));
        assertNotNull(controller.validateVehicleInput("Honda", "Civic", "2024", "Petrol", "NaN"));
        assertNotNull(controller.validateVehicleInput("Honda", "Civic", "2024", "Petrol", "Infinity"));
        assertNotNull(controller.validateVehicleInput("Honda", "Civic", "2024", "Petrol", "-Infinity"));
    }

    @Test
    public void odometerUpdates_negativeAndNonFiniteValues_areRejectedAcrossEntityControllerAndRepository() throws Exception {
        Vehicle domain = new Vehicle(1L, "Honda", "Civic", 2024, "LEA-1", "Petrol",
                "1500cc", "Sedan", 10000.0, 10000.0, null, true);

        assertFalse(domain.updateOdometer(-1.0));
        assertFalse(domain.updateOdometer(Double.NaN));
        assertFalse(domain.updateOdometer(Double.POSITIVE_INFINITY));
        assertFalse(domain.updateOdometer(Double.NEGATIVE_INFINITY));
        assertEquals(10000.0, domain.getCurrentOdometerKm(), 0.001);
        assertTrue(domain.updateOdometer(0.0));
        assertEquals(0.0, domain.getCurrentOdometerKm(), 0.001);

        Vehicle persisted = onDb(() -> controller.registerVehicle(
                "Toyota", "Corolla", 2023, "Petrol", "ISB-20", "1800cc", "Sedan", 15000.0, null));
        assertNotNull(persisted);

        assertFalse(onDb(() -> controller.correctOdometer(null, 100.0)));
        assertFalse(onDb(() -> controller.correctOdometer(persisted, -5.0)));
        assertFalse(onDb(() -> controller.correctOdometer(persisted, Double.NaN)));
        assertFalse(onDb(() -> controller.correctOdometer(persisted, Double.POSITIVE_INFINITY)));

        assertFalse(onDb(() -> RepositoryProvider.get().getVehicles()
                .correctOdometerSync(persisted.getVehicleId(), Double.NaN, "bad")));
        assertFalse(onDb(() -> RepositoryProvider.get().getVehicles()
                .correctOdometerSync(persisted.getVehicleId(), Double.NEGATIVE_INFINITY, "bad")));

        Vehicle reloaded = onDb(() -> controller.getVehicleById(persisted.getVehicleId()));
        assertEquals(15000.0, reloaded.getCurrentOdometerKm(), 0.001);
    }

    @Test
    public void updateVehicleSync_rejectsNegativeAndNonFiniteOdometersAndPreservesValidUpdates() throws Exception {
        Vehicle persisted = onDb(() -> controller.registerVehicle(
                "Toyota", "Corolla", 2023, "Petrol", "ISB-20", "1800cc", "Sedan", 15000.0, null));
        long id = persisted.getVehicleId();

        double[] invalidOdometers = {
                Double.NaN,
                Double.POSITIVE_INFINITY,
                Double.NEGATIVE_INFINITY,
                -1.0
        };
        for (double badOdo : invalidOdometers) {
            boolean updated = onDb(() -> RepositoryProvider.get().getVehicles()
                    .updateVehicleSync(id, "Toyota", "Corolla", 2023, "Petrol", "ISB-20", "1800cc", "Sedan", badOdo, null));
            assertFalse("updateVehicleSync must reject odometer: " + badOdo, updated);
            Vehicle check = onDb(() -> controller.getVehicleById(id));
            assertEquals(15000.0, check.getCurrentOdometerKm(), 0.001);
        }

        boolean validUpdated = onDb(() -> RepositoryProvider.get().getVehicles()
                .updateVehicleSync(id, "Toyota", "Corolla", 2023, "Petrol", "ISB-20", "1800cc", "Sedan", 18500.0, null));
        assertTrue(validUpdated);
        Vehicle afterValid = onDb(() -> controller.getVehicleById(id));
        assertEquals(18500.0, afterValid.getCurrentOdometerKm(), 0.001);
    }

    @Test
    public void vehicleLifecycle_registerEditSelectCorrectOdometerArchiveRestoreAndPermanentDelete() throws Exception {
        // Register two vehicles asynchronously
        AtomicReference<Vehicle> v1Ref = new AtomicReference<>();
        controller.registerVehicleAsync("Honda", "City", 2023, "Petrol", "LHR-101",
                "1500cc", "Sedan", 12000.0, null, v1Ref::set);
        flushDbAndMain();
        Vehicle v1 = v1Ref.get();
        assertNotNull(v1);

        AtomicReference<Vehicle> v2Ref = new AtomicReference<>();
        controller.registerVehicleAsync("Suzuki", "Swift", 2024, "Petrol", "LHR-202",
                "1200cc", "Hatchback", 5000.0, null, v2Ref::set);
        flushDbAndMain();
        Vehicle v2 = v2Ref.get();
        assertNotNull(v2);

        // Select active vehicle async & query garage bundle
        AtomicBoolean selected = new AtomicBoolean(false);
        controller.selectActiveVehicleAsync(v2.getVehicleId(), () -> selected.set(true));
        flushDbAndMain();
        assertTrue(selected.get());

        AtomicReference<VehicleController.GarageBundle> garageRef = new AtomicReference<>();
        controller.getGarageVehiclesAsync(garageRef::set);
        flushDbAndMain();
        assertEquals(2, garageRef.get().vehicles.size());
        assertEquals(0, garageRef.get().archivedCount);

        // Edit vehicle & verify updated fields
        AtomicReference<Vehicle> editRef = new AtomicReference<>();
        controller.getVehicleForEditAsync(v1.getVehicleId(), editRef::set);
        flushDbAndMain();
        assertEquals("City", editRef.get().getModel());

        AtomicReference<Boolean> updatedRef = new AtomicReference<>();
        controller.updateVehicleAsync(v1.getVehicleId(), "Honda", "City Aspire", 2024,
                "Petrol", "LHR-101", "1500cc", "Sedan", 12500.0, null, updatedRef::set);
        flushDbAndMain();
        assertTrue(updatedRef.get());

        // Correct odometer async
        AtomicReference<Boolean> odoRef = new AtomicReference<>();
        controller.correctOdometerAsync(v1.getVehicleId(), 13000.0, odoRef::set);
        flushDbAndMain();
        assertTrue(odoRef.get());

        // Profile bundle & active vehicle async
        AtomicReference<VehicleController.VehicleProfileBundle> profRef = new AtomicReference<>();
        controller.getProfileBundleAsync(v1.getVehicleId(), profRef::set);
        flushDbAndMain();
        assertEquals(13000.0, profRef.get().vehicle.getCurrentOdometerKm(), 0.001);

        AtomicReference<Vehicle> activeRef = new AtomicReference<>();
        controller.getActiveVehicleAsync(activeRef::set);
        flushDbAndMain();
        assertEquals(v2.getVehicleId(), activeRef.get().getVehicleId());

        // Explicit resolution & fuel vehicle context
        AtomicReference<VehicleAssociationPolicy.VehicleResolutionResult> resInvalid = new AtomicReference<>();
        controller.resolveVehicleExplicitlyAsync(0L, resInvalid::set);
        flushDbAndMain();
        assertFalse(resInvalid.get().isValid());

        AtomicReference<VehicleAssociationPolicy.VehicleResolutionResult> resMissing = new AtomicReference<>();
        controller.resolveVehicleExplicitlyAsync(9999L, resMissing::set);
        flushDbAndMain();
        assertFalse(resMissing.get().isValid());

        AtomicReference<VehicleController.FuelVehicleContext> fuelCtxRef = new AtomicReference<>();
        controller.loadFuelVehicleContextAsync(v1.getVehicleId(), true, fuelCtxRef::set);
        flushDbAndMain();
        assertTrue(fuelCtxRef.get().explicitResolution.isValid());
        assertEquals(2, fuelCtxRef.get().nonArchivedVehicles.size());

        // Archive v1 -> check archived summaries -> restore -> re-archive -> permanently delete
        AtomicReference<Boolean> archiveRef = new AtomicReference<>();
        controller.removeVehicleFromGarageAsync(v1.getVehicleId(), archiveRef::set);
        flushDbAndMain();
        assertTrue(archiveRef.get());

        AtomicReference<VehicleAssociationPolicy.VehicleResolutionResult> resArchived = new AtomicReference<>();
        controller.resolveVehicleExplicitlyAsync(v1.getVehicleId(), resArchived::set);
        flushDbAndMain();
        assertFalse(resArchived.get().isValid());

        AtomicReference<List<ArchivedVehicleSummary>> archivedRef = new AtomicReference<>();
        controller.getArchivedSummariesAsync(archivedRef::set);
        flushDbAndMain();
        assertEquals(1, archivedRef.get().size());
        assertEquals(v1.getVehicleId(), archivedRef.get().get(0).vehicle.getVehicleId());
        assertEquals(1, onDb(() -> controller.getArchivedVehicles().size()).intValue());

        AtomicReference<Boolean> restoreRef = new AtomicReference<>();
        controller.restoreVehicleAsync(v1.getVehicleId(), restoreRef::set);
        flushDbAndMain();
        assertTrue(restoreRef.get());

        assertTrue(onDb(() -> controller.removeVehicleFromGarage(v1.getVehicleId())));
        AtomicReference<Boolean> deleteRef = new AtomicReference<>();
        controller.permanentlyDeleteArchivedVehicleAsync(v1.getVehicleId(), deleteRef::set);
        flushDbAndMain();
        assertTrue(deleteRef.get());
        assertNull(onDb(() -> controller.getVehicleById(v1.getVehicleId())));
    }

    @Test
    public void vehicleController_fallbackModeWithoutRoom_handlesCrudAndResolution() throws Exception {
        onDb(() -> {
            RepositoryProvider.resetForTesting();
            return null;
        });
        MockDataProvider.getInstance().resetAllData();

        AtomicReference<Vehicle> reg = new AtomicReference<>();
        controller.registerVehicleAsync("Kia", "Picanto", 2022, "Petrol", "KHI-1",
                "1000cc", "Hatchback", 8000.0, null, reg::set);
        assertNotNull(reg.get());
        long id = reg.get().getVehicleId();

        AtomicReference<VehicleController.GarageBundle> garage = new AtomicReference<>();
        controller.getGarageVehiclesAsync(garage::set);
        assertFalse(garage.get().vehicles.isEmpty());

        AtomicReference<Boolean> updated = new AtomicReference<>();
        controller.updateVehicleAsync(id, "Kia", "Picanto AT", 2022, "Petrol",
                "KHI-1", "1000cc", "Hatchback", 8500.0, null, updated::set);
        assertTrue(updated.get());
        assertFalse(controller.updateVehicle(null));
        assertTrue(controller.updateVehicle(reg.get()));

        AtomicReference<Boolean> corrected = new AtomicReference<>();
        controller.correctOdometerAsync(id, 9000.0, corrected::set);
        assertTrue(corrected.get());

        AtomicReference<VehicleAssociationPolicy.VehicleResolutionResult> okRes = new AtomicReference<>();
        controller.resolveVehicleExplicitlyAsync(id, okRes::set);
        assertTrue(okRes.get().isValid());

        AtomicReference<VehicleAssociationPolicy.VehicleResolutionResult> badRes = new AtomicReference<>();
        controller.resolveVehicleExplicitlyAsync(0L, badRes::set);
        assertFalse(badRes.get().isValid());

        AtomicReference<VehicleController.FuelVehicleContext> ctx = new AtomicReference<>();
        controller.loadFuelVehicleContextAsync(id, false, ctx::set);
        assertTrue(ctx.get().explicitResolution.isValid());

        AtomicReference<Boolean> restoreFallback = new AtomicReference<>();
        controller.restoreVehicleAsync(id, restoreFallback::set);
        assertFalse(restoreFallback.get());

        AtomicReference<Boolean> deleteFallback = new AtomicReference<>();
        controller.permanentlyDeleteArchivedVehicleAsync(id, deleteFallback::set);
        assertFalse(deleteFallback.get());

        AtomicReference<Boolean> archived = new AtomicReference<>();
        controller.removeVehicleFromGarageAsync(id, archived::set);
        assertTrue(archived.get());
        assertFalse(controller.getArchivedVehicles().isEmpty());
    }
}
