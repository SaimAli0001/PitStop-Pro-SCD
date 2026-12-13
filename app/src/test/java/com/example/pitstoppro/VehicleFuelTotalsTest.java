package com.example.pitstoppro;

import com.example.pitstoppro.data.repository.VehicleRepository;
import com.example.pitstoppro.entity.FuelRecord;

import org.junit.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;

/** Unit tests verifying monthly vs. all-time fuel spending & litre separation in VehicleRepository. */
public class VehicleFuelTotalsTest {

    @Test
    public void computeFuelTotals_separatesCurrentMonthFromPriorMonthsAndYears() {
        LocalDateTime referenceNow = LocalDateTime.of(2026, 12, 6, 10, 0);

        FuelRecord thisMonth1 = new FuelRecord(
                1L, 1L, LocalDateTime.of(2026, 12, 1, 9, 0),
                new BigDecimal("5000.00"), "PSO", "Dec 1", 10100.0, 20.0,
                new BigDecimal("250.00"), true, "Petrol", 12.0
        );
        FuelRecord thisMonth2 = new FuelRecord(
                2L, 1L, LocalDateTime.of(2026, 12, 5, 18, 30),
                new BigDecimal("2500.00"), "Shell", "Dec 5", 10220.0, 10.0,
                new BigDecimal("250.00"), true, "Petrol", 12.0
        );
        FuelRecord lastMonth = new FuelRecord(
                3L, 1L, LocalDateTime.of(2026, 11, 20, 14, 0),
                new BigDecimal("6000.00"), "PSO", "Nov 20", 9800.0, 24.0,
                new BigDecimal("250.00"), true, "Petrol", 11.5
        );
        FuelRecord sameMonthLastYear = new FuelRecord(
                4L, 1L, LocalDateTime.of(2025, 12, 10, 12, 0),
                new BigDecimal("4000.00"), "Total", "Dec 2025", 5000.0, 16.0,
                new BigDecimal("250.00"), true, "Petrol", 11.0
        );

        VehicleRepository.FuelTotals totals = VehicleRepository.computeFuelTotals(
                Arrays.asList(thisMonth1, thisMonth2, lastMonth, sameMonthLastYear),
                referenceNow
        );

        assertEquals(70.0, totals.totalLitres, 0.001);
        assertEquals(17500.0, totals.totalSpendPkr, 0.01);
        assertEquals(30.0, totals.monthlyLitres, 0.001);
        assertEquals(7500.0, totals.monthlySpendPkr, 0.01);
    }

    @Test
    public void computeFuelTotals_emptyListReturnsZeros() {
        VehicleRepository.FuelTotals empty = VehicleRepository.computeFuelTotals(
                Collections.emptyList(), LocalDateTime.of(2026, 12, 6, 10, 0)
        );
        assertEquals(0.0, empty.totalLitres, 0.001);
        assertEquals(0.0, empty.totalSpendPkr, 0.01);
        assertEquals(0.0, empty.monthlyLitres, 0.001);
        assertEquals(0.0, empty.monthlySpendPkr, 0.01);
    }
}
