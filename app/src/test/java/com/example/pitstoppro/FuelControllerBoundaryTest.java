package com.example.pitstoppro;

import com.example.pitstoppro.control.FuelController;
import com.example.pitstoppro.data.MockDataProvider;
import com.example.pitstoppro.data.remote.FuelPriceProductType;
import com.example.pitstoppro.data.remote.FuelPriceQuote;
import com.example.pitstoppro.entity.FuelEconomySummary;
import com.example.pitstoppro.entity.FuelPriceInfo;
import com.example.pitstoppro.exception.ValidationException;

import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Boundary-value and equivalence-partition tests for {@link FuelController},
 * including non-finite numeric input guards and full-tank baseline rules.
 */
public class FuelControllerBoundaryTest {
    private FuelController controller;

    @Before
    public void setUp() {
        MockDataProvider.getInstance().resetAllData();
        controller = new FuelController();
    }

    @Test
    public void calculateLitres_zeroNegativeAndPositiveBoundaries_returnsExpectedRoundedValue() {
        assertEquals(0.0, controller.calculateLitres(0.0, 250.0), 0.0001);
        assertEquals(0.0, controller.calculateLitres(-0.01, 250.0), 0.0001);
        assertEquals(0.0, controller.calculateLitres(-500.0, 250.0), 0.0001);
        assertEquals(0.0, controller.calculateLitres(500.0, 0.0), 0.0001);
        assertEquals(0.0, controller.calculateLitres(500.0, -0.01), 0.0001);
        assertEquals(0.0, controller.calculateLitres(500.0, -250.0), 0.0001);

        assertEquals(0.01, controller.calculateLitres(2.50, 250.0), 0.0001);
        assertEquals(20.0, controller.calculateLitres(5000.0, 250.0), 0.0001);
        // Rounding HALF_UP at 2 decimals: 100 / 3 = 33.333... -> 33.33; 200 / 3 = 66.666... -> 66.67
        assertEquals(33.33, controller.calculateLitres(100.0, 3.0), 0.0001);
        assertEquals(66.67, controller.calculateLitres(200.0, 3.0), 0.0001);
    }

    @Test
    public void calculateLitres_nanAndInfinityInputs_returnZeroWithoutThrowing() {
        assertEquals(0.0, controller.calculateLitres(Double.NaN, 250.0), 0.0001);
        assertEquals(0.0, controller.calculateLitres(250.0, Double.NaN), 0.0001);
        assertEquals(0.0, controller.calculateLitres(Double.POSITIVE_INFINITY, 250.0), 0.0001);
        assertEquals(0.0, controller.calculateLitres(250.0, Double.POSITIVE_INFINITY), 0.0001);
        assertEquals(0.0, controller.calculateLitres(Double.NEGATIVE_INFINITY, 250.0), 0.0001);
        assertEquals(0.0, controller.calculateLitres(250.0, Double.NEGATIVE_INFINITY), 0.0001);
    }

    @Test
    public void requireValidFuelEntry_zeroNegativeNanAndInfinity_throwsValidationException() {
        // Invalid amountPkr partition
        assertThrows(ValidationException.class,
                () -> controller.requireValidFuelEntry(null, 0.0, 250.0, 1000.0, true));
        assertThrows(ValidationException.class,
                () -> controller.requireValidFuelEntry(null, -10.0, 250.0, 1000.0, true));
        assertThrows(ValidationException.class,
                () -> controller.requireValidFuelEntry(null, Double.NaN, 250.0, 1000.0, true));
        assertThrows(ValidationException.class,
                () -> controller.requireValidFuelEntry(null, Double.POSITIVE_INFINITY, 250.0, 1000.0, true));

        // Invalid pricePerLitre partition
        assertThrows(ValidationException.class,
                () -> controller.requireValidFuelEntry(null, 500.0, 0.0, 1000.0, true));
        assertThrows(ValidationException.class,
                () -> controller.requireValidFuelEntry(null, 500.0, -5.0, 1000.0, true));
        assertThrows(ValidationException.class,
                () -> controller.requireValidFuelEntry(null, 500.0, Double.NaN, 1000.0, true));
        assertThrows(ValidationException.class,
                () -> controller.requireValidFuelEntry(null, 500.0, Double.NEGATIVE_INFINITY, 1000.0, true));

        // Calculated litres underflow rounding to 0.00
        assertThrows(ValidationException.class,
                () -> controller.requireValidFuelEntry(null, 0.001, 1000.0, 1000.0, false));

        // Invalid odometer partition
        assertThrows(ValidationException.class,
                () -> controller.requireValidFuelEntry(null, 5000.0, 250.0, -0.01, false));
        assertThrows(ValidationException.class,
                () -> controller.requireValidFuelEntry(null, 5000.0, 250.0, Double.NaN, false));
        assertThrows(ValidationException.class,
                () -> controller.requireValidFuelEntry(null, 5000.0, 250.0, Double.POSITIVE_INFINITY, false));
    }

    @Test
    public void requireValidFuelEntry_fullTankBaselineExactBoundaries_enforcesOdometerRules() {
        // Without baseline, odometer == 0.0 is valid while -0.01 is rejected.
        assertEquals(20.0, controller.requireValidFuelEntry(null, 5000.0, 250.0, 0.0, true), 0.0001);

        FuelEconomySummary baseline = new FuelEconomySummary(
                12.5, 1, 0.0, 0.0, 0.0, true, 50000.0);

        // Partial fill against baseline 50000.0: 49999.99 invalid, 50000.0 valid, 50000.01 valid.
        assertThrows(ValidationException.class,
                () -> controller.requireValidFuelEntry(baseline, 5000.0, 250.0, 49999.99, false));
        assertEquals(20.0,
                controller.requireValidFuelEntry(baseline, 5000.0, 250.0, 50000.0, false), 0.0001);
        assertEquals(20.0,
                controller.requireValidFuelEntry(baseline, 5000.0, 250.0, 50000.01, false), 0.0001);

        // Full tank against baseline 50000.0: 49999.99 invalid, 50000.0 invalid, 50000.01 valid.
        assertThrows(ValidationException.class,
                () -> controller.requireValidFuelEntry(baseline, 5000.0, 250.0, 49999.99, true));
        assertThrows(ValidationException.class,
                () -> controller.requireValidFuelEntry(baseline, 5000.0, 250.0, 50000.0, true));
        assertEquals(20.0,
                controller.requireValidFuelEntry(baseline, 5000.0, 250.0, 50000.01, true), 0.0001);
    }

    @Test
    public void validateAgainstSummaryAndFuelPriceHelpers_returnExpectedContracts() {
        FuelEconomySummary baseline = new FuelEconomySummary(
                11.0, 1, 0.0, 0.0, 0.0, true, 20000.0);

        assertNull(controller.validateAgainstSummary(baseline, 5000.0, 250.0, 20100.0, true));
        String err = controller.validateAgainstSummary(baseline, 5000.0, 250.0, 20000.0, true);
        assertNotNull(err);
        assertTrue(err.contains("20000"));

        assertTrue(controller.isSupportedFuelType("Petrol"));
        assertTrue(controller.isSupportedFuelType("Diesel"));
        assertFalse(controller.isSupportedFuelType("Electric"));
        assertEquals("Petrol", controller.getFuelProductDisplayLabel("Petrol"));
        assertEquals("https://eklitre.pk/data/", controller.getFuelPriceAttributionUrl());

        assertNull(FuelController.toFuelPriceInfo(null));
        FuelPriceQuote quote = new FuelPriceQuote(
                FuelPriceProductType.PETROL, 260.5, "2026-12-01", "ek litre",
                1000L, "verified", false, false, false, null);
        FuelPriceInfo info = FuelController.toFuelPriceInfo(quote);
        assertNotNull(info);
        assertTrue(info.supported);
        assertTrue(info.hasValidPrice());
        assertEquals(260.5, info.pricePerLitrePkr, 0.001);
    }
}
