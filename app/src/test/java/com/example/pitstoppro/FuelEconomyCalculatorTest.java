package com.example.pitstoppro;

import com.example.pitstoppro.control.FuelController;
import com.example.pitstoppro.control.FuelEconomyCalculator;
import com.example.pitstoppro.control.VehicleController;
import com.example.pitstoppro.data.MockDataProvider;
import com.example.pitstoppro.entity.FuelEconomySummary;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.Vehicle;

import org.junit.Before;
import org.junit.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Unit tests covering partial-fill accumulation and full-tank-to-full-tank fuel economy rules. */
public class FuelEconomyCalculatorTest {
    private MockDataProvider data;
    private VehicleController vehicleController;
    private FuelController fuelController;

    @Before
    public void setUp() {
        data = MockDataProvider.getInstance();
        data.resetAllData();
        vehicleController = new VehicleController();
        fuelController = new FuelController();
    }

    @Test
    public void test1_partialFillsAccumulateIntoNextFullTankCycle() {
        Vehicle v = vehicleController.registerVehicle(
                "Honda", "Civic", 2023, "Petrol", "LEA-111", "1500cc", "Sedan", 47900, null);
        LocalDateTime t0 = LocalDateTime.of(2026, 12, 1, 10, 0);

        addExactFuelRecord(v.getVehicleId(), 48000, 35.0, true, t0);
        addExactFuelRecord(v.getVehicleId(), 48100, 10.0, false, t0.plusDays(1));
        addExactFuelRecord(v.getVehicleId(), 48200, 15.0, false, t0.plusDays(2));
        FuelRecord closingFull = addExactFuelRecord(v.getVehicleId(), 48300, 20.0, true, t0.plusDays(3));

        FuelEconomySummary summary = fuelController.getFuelEconomySummary(v.getVehicleId());
        assertTrue(summary.hasCompletedCycle());
        assertEquals(1, summary.getCompletedCyclesCount());
        assertEquals(6.67, closingFull.getCycleEconomyKmL(), 0.01);
        assertEquals(6.67, summary.getAverageEconomyKmL(), 0.01);
        assertEquals(0.0, summary.getPendingPartialLitres(), 0.0001);
        assertEquals(summary.getAverageEconomyKmL(), v.getFuelEconomyKmL(), 0.0001);
    }

    @Test
    public void test2_consecutiveFullTanksWithoutPartials() {
        Vehicle v = vehicleController.registerVehicle(
                "Toyota", "Corolla", 2022, "Petrol", "ABC-222", "1800cc", "Sedan", 49900, null);
        LocalDateTime t0 = LocalDateTime.of(2026, 12, 1, 9, 0);

        addExactFuelRecord(v.getVehicleId(), 50000, 40.0, true, t0);
        FuelRecord second = addExactFuelRecord(v.getVehicleId(), 50400, 32.0, true, t0.plusDays(2));

        FuelEconomySummary summary = fuelController.getFuelEconomySummary(v.getVehicleId());
        assertEquals(12.50, second.getCycleEconomyKmL(), 0.001);
        assertEquals(12.50, summary.getAverageEconomyKmL(), 0.001);
        assertEquals(1, summary.getCompletedCyclesCount());
    }

    @Test
    public void test3_onlyOneFullTankRecordExists_remainsPending() {
        Vehicle v = vehicleController.registerVehicle(
                "Suzuki", "Alto", 2023, "Petrol", "KHI-333", "660cc", "Hatchback", 10000, null);
        LocalDateTime t0 = LocalDateTime.of(2026, 12, 1, 8, 0);

        FuelRecord baseline = addExactFuelRecord(v.getVehicleId(), 10200, 22.0, true, t0);
        FuelEconomySummary summary = fuelController.getFuelEconomySummary(v.getVehicleId());

        assertFalse(summary.hasCompletedCycle());
        assertEquals(0, summary.getCompletedCyclesCount());
        assertEquals(0.0, summary.getAverageEconomyKmL(), 0.0001);
        assertTrue(baseline.isBaselineFullTank());
        assertEquals(0.0, baseline.getCycleEconomyKmL(), 0.0001);
    }

    @Test
    public void test4_partialFillAfterBaseline_retainsLitresWithoutComputingEconomy() {
        Vehicle v = vehicleController.registerVehicle(
                "Kia", "Sportage", 2024, "Petrol", "ISB-444", "2000cc", "SUV", 12000, null);
        LocalDateTime t0 = LocalDateTime.of(2026, 12, 1, 8, 0);

        addExactFuelRecord(v.getVehicleId(), 12000, 45.0, true, t0);
        FuelRecord partial1 = addExactFuelRecord(v.getVehicleId(), 12150, 12.0, false, t0.plusDays(1));
        FuelRecord partial2 = addExactFuelRecord(v.getVehicleId(), 12260, 8.0, false, t0.plusDays(2));

        FuelEconomySummary summary = fuelController.getFuelEconomySummary(v.getVehicleId());
        assertFalse(summary.hasCompletedCycle());
        assertEquals(20.0, summary.getPendingPartialLitres(), 0.001);
        assertEquals(0.0, partial1.getCycleEconomyKmL(), 0.0001);
        assertEquals(0.0, partial2.getCycleEconomyKmL(), 0.0001);
    }

    @Test
    public void test5_twoVehiclesHaveIndependentFuelHistoriesAndWeightedAverage() {
        Vehicle v1 = vehicleController.registerVehicle(
                "Honda", "City", 2023, "Petrol", "LHR-501", "1500cc", "Sedan", 20000, null);
        Vehicle v2 = vehicleController.registerVehicle(
                "Hyundai", "Tucson", 2024, "Petrol", "LHR-502", "2000cc", "SUV", 5000, null);
        LocalDateTime t0 = LocalDateTime.of(2026, 12, 1, 8, 0);

        // Vehicle 1: Cycle 1 = 300km / (10+15+20=45L) = 6.67 km/L; Cycle 2 = 200km / 15L = 13.33 km/L
        // Weighted overall = (300 + 200) / (45 + 15) = 500 / 60 = 8.33 km/L
        addExactFuelRecord(v1.getVehicleId(), 20000, 30.0, true, t0);
        addExactFuelRecord(v1.getVehicleId(), 20100, 10.0, false, t0.plusDays(1));
        addExactFuelRecord(v1.getVehicleId(), 20200, 15.0, false, t0.plusDays(2));
        addExactFuelRecord(v1.getVehicleId(), 20300, 20.0, true, t0.plusDays(3));
        addExactFuelRecord(v1.getVehicleId(), 20500, 15.0, true, t0.plusDays(4));

        // Vehicle 2: Cycle = 400km / 32L = 12.50 km/L, plus trailing pending partial 10L (excluded from avg)
        addExactFuelRecord(v2.getVehicleId(), 50000, 40.0, true, t0);
        addExactFuelRecord(v2.getVehicleId(), 50400, 32.0, true, t0.plusDays(2));
        addExactFuelRecord(v2.getVehicleId(), 50500, 10.0, false, t0.plusDays(3));

        FuelEconomySummary s1 = fuelController.getFuelEconomySummary(v1.getVehicleId());
        FuelEconomySummary s2 = fuelController.getFuelEconomySummary(v2.getVehicleId());

        assertEquals(2, s1.getCompletedCyclesCount());
        assertEquals(500.0 / 60.0, s1.getAverageEconomyKmL(), 0.001);
        assertEquals(0.0, s1.getPendingPartialLitres(), 0.0001);

        assertEquals(1, s2.getCompletedCyclesCount());
        assertEquals(12.50, s2.getAverageEconomyKmL(), 0.001);
        assertEquals(10.0, s2.getPendingPartialLitres(), 0.001);
    }

    @Test
    public void preBaselinePartialOdometerValidationAndRecordRemovalRecalculation() {
        Vehicle v = vehicleController.registerVehicle(
                "Honda", "BR-V", 2023, "Petrol", "KHI-600", "1500cc", "SUV", 9000, null);
        LocalDateTime t0 = LocalDateTime.of(2026, 12, 1, 8, 0);

        // Partial fill recorded BEFORE any full-tank baseline must NOT bleed into first cycle
        addExactFuelRecord(v.getVehicleId(), 9000, 14.0, false, t0);
        addExactFuelRecord(v.getVehicleId(), 9200, 30.0, true, t0.plusDays(1));
        FuelRecord partialAfter = addExactFuelRecord(v.getVehicleId(), 9300, 10.0, false, t0.plusDays(2));
        addExactFuelRecord(v.getVehicleId(), 9500, 20.0, true, t0.plusDays(3));

        FuelEconomySummary summary = fuelController.getFuelEconomySummary(v.getVehicleId());
        // Distance = 9500 - 9200 = 300 km; Litres = 10 + 20 = 30 L => 10.00 km/L
        assertEquals(10.0, summary.getAverageEconomyKmL(), 0.001);

        // Removing the partial fill triggers recalculation: 300 / 20 = 15.00 km/L
        assertTrue(fuelController.removeFuelRecord(partialAfter.getExpenseId()));
        FuelEconomySummary afterRemoval = fuelController.getFuelEconomySummary(v.getVehicleId());
        assertEquals(15.0, afterRemoval.getAverageEconomyKmL(), 0.001);

        // Odometer lower than baseline full tank (9500) must fail validation
        String errLower = fuelController.validateFuelEntry(v.getVehicleId(), 5000, 250, 9400, true);
        assertNotNull(errLower);
        assertNull(fuelController.saveFuelEntry(v.getVehicleId(), 5000, 250, 9400, true, "Petrol", "PSO", "05 Dec"));

        // Duplicate instance passed twice to calculator must not double-count litres
        List<FuelRecord> records = fuelController.getFuelHistory(v.getVehicleId());
        records.add(records.get(0));
        FuelEconomySummary deduped = FuelEconomyCalculator.recalculateForVehicle(records);
        assertEquals(15.0, deduped.getAverageEconomyKmL(), 0.001);
    }

    private FuelRecord addExactFuelRecord(long vehicleId, double odometerKm, double litres,
                                          boolean isFullTank, LocalDateTime date) {
        double pricePerLitre = 250.0;
        double amount = litres * pricePerLitre;
        FuelRecord record = new FuelRecord(
                data.allocateId(),
                vehicleId,
                date,
                BigDecimal.valueOf(amount),
                "PSO Station",
                "0" + date.getDayOfMonth() + " Dec",
                odometerKm,
                litres,
                BigDecimal.valueOf(pricePerLitre),
                isFullTank,
                "Petrol (Super)",
                0.0);
        data.addFuelRecord(record);
        return record;
    }
}
