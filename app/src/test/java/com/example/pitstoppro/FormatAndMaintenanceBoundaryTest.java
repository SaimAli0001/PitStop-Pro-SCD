package com.example.pitstoppro;

import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.utils.FormatUtils;

import org.junit.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

/**
 * Boundary-value and equivalence-partition tests for {@link FormatUtils}
 * and {@link MaintenanceItem} scheduling logic.
 */
public class FormatAndMaintenanceBoundaryTest {

    // -------------------------------------------------------------------------
    // FormatUtils
    // -------------------------------------------------------------------------

    @Test
    public void formatPkr_nullZeroPositiveAndNegativeBigDecimal_formatsConsistently() {
        assertEquals("PKR 0", FormatUtils.formatPkr((BigDecimal) null));
        assertEquals("PKR 0", FormatUtils.formatPkr(BigDecimal.ZERO));
        assertEquals("PKR 1,250", FormatUtils.formatPkr(new BigDecimal("1250.4")));
        assertEquals("PKR 1,251", FormatUtils.formatPkr(new BigDecimal("1250.5")));
        assertEquals("PKR -500", FormatUtils.formatPkr(new BigDecimal("-500.2")));
    }

    @Test
    public void formatPkr_doubleZeroPositiveNegativeAndRounding_formatsConsistently() {
        assertEquals("PKR 0", FormatUtils.formatPkr(0.0));
        assertEquals("PKR 0", FormatUtils.formatPkr(0.4));
        assertEquals("PKR 1", FormatUtils.formatPkr(0.5));
        assertEquals("PKR -1,251", FormatUtils.formatPkr(-1250.6));
        assertEquals("PKR 123,456", FormatUtils.formatPkr(123456.0));
    }

    @Test
    public void formatPkrCompact_thresholdBoundariesAndNegative_formatsConsistently() {
        // Exact boundary around 1000.0
        assertEquals("PKR 0", FormatUtils.formatPkrCompact(0.0));
        assertEquals("PKR 999", FormatUtils.formatPkrCompact(999.49));
        assertEquals("PKR 1,000", FormatUtils.formatPkrCompact(999.99));
        assertEquals("PKR 1.0k", FormatUtils.formatPkrCompact(1000.00));
        assertEquals("PKR 1.0k", FormatUtils.formatPkrCompact(1000.01));
        assertEquals("PKR 1.6k", FormatUtils.formatPkrCompact(1550.0));
        assertEquals("PKR -1,500", FormatUtils.formatPkrCompact(-1500.0));
    }

    @Test
    public void formatKmAndDecimalHelpers_roundingAndGrouping_formatExpectedStrings() {
        assertEquals("0 km", FormatUtils.formatKmInt(0.0));
        assertEquals("12,346 km", FormatUtils.formatKmInt(12345.6));
        assertEquals("1,234", FormatUtils.formatNumberInt(1234.4));
        assertEquals("12,345.6 km", FormatUtils.formatKmOneDecimal(12345.64));
        assertEquals("12,345.7", FormatUtils.formatDecimal1(12345.66));
        assertEquals("12.35", FormatUtils.formatDecimal2(12.346));
        assertEquals("0.00", FormatUtils.formatDecimal2(0.0));
    }

    // -------------------------------------------------------------------------
    // MaintenanceItem
    // -------------------------------------------------------------------------

    @Test
    public void kmSchedule_exactBoundariesBelowAtAboveDueSoonAndOverdue() {
        MaintenanceItem item = new MaintenanceItem(
                1L, 1L, "Engine Oil", "Engine Oil",
                5000.0, 500.0, 10000.0, "Baseline", 15000.0, MaintenanceStatus.NOT_CONFIGURED);

        // Remaining = 500.01 (> earlyAlertKm 500) -> ON_TRACK
        assertEquals(MaintenanceStatus.ON_TRACK, item.updateStatus(14499.99, 1_000_000L));
        // Remaining = 500.00 (== earlyAlertKm 500) -> DUE_SOON
        assertEquals(MaintenanceStatus.DUE_SOON, item.updateStatus(14500.00, 1_000_000L));
        // Remaining = 0.01 (> 0) -> DUE_SOON
        assertEquals(MaintenanceStatus.DUE_SOON, item.updateStatus(14999.99, 1_000_000L));
        // Remaining = 0.00 (== 0) -> OVERDUE
        assertEquals(MaintenanceStatus.OVERDUE, item.updateStatus(15000.00, 1_000_000L));
        // Remaining = -0.01 (< 0) -> OVERDUE
        assertEquals(MaintenanceStatus.OVERDUE, item.updateStatus(15000.01, 1_000_000L));
    }

    @Test
    public void dateSchedule_exactBoundariesAndDefaultEarlyAlertDays() {
        long dayMs = 86_400_000L;
        long baseTime = LocalDate.of(2026, 12, 1)
                .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();

        MaintenanceItem item = new MaintenanceItem(
                2L, 1L, "Insurance", "Insurance",
                0.0, 0.0, 10000.0, "Baseline", 10000.0, MaintenanceStatus.NOT_CONFIGURED);
        item.setLastServiceAt(baseTime);
        item.setIntervalDays(30);
        // earlyAlertDays == null -> defaults to 7 days
        item.setEarlyAlertDays(null);

        long dueAt = item.getDueAtDate();
        assertNotNull(dueAt);

        // floor(8 days / 1 day) = 8 > 7 -> ON_TRACK
        assertEquals(MaintenanceStatus.ON_TRACK, item.updateStatus(10000.0, dueAt - (8L * dayMs)));
        // floor(7 days / 1 day) = 7 <= 7 -> DUE_SOON
        assertEquals(MaintenanceStatus.DUE_SOON, item.updateStatus(10000.0, dueAt - (7L * dayMs)));
        // 1ms before due -> remainingMs = 1 > 0, remainingDays = 0 <= 7 -> DUE_SOON
        assertEquals(MaintenanceStatus.DUE_SOON, item.updateStatus(10000.0, dueAt - 1L));
        // exact dueAt -> remainingMs = 0 <= 0 -> OVERDUE
        assertEquals(MaintenanceStatus.OVERDUE, item.updateStatus(10000.0, dueAt));
        // 1ms after due -> OVERDUE
        assertEquals(MaintenanceStatus.OVERDUE, item.updateStatus(10000.0, dueAt + 1L));

        // Negative earlyAlertDays clamped to 0 (only < 1 day remaining triggers DUE_SOON)
        item.setEarlyAlertDays(-5);
        assertEquals(MaintenanceStatus.ON_TRACK, item.updateStatus(10000.0, dueAt - (2L * dayMs)));
        assertEquals(MaintenanceStatus.DUE_SOON, item.updateStatus(10000.0, dueAt - 1000L));
    }

    @Test
    public void intervals_missingZeroNegativeAndValidTransitions_updateDueTargetsCorrectly() {
        MaintenanceItem item = new MaintenanceItem(
                3L, 1L, "Coolant", "Coolant",
                0.0, 0.0, 20000.0, "Baseline", 20000.0, MaintenanceStatus.ON_TRACK);
        assertEquals(MaintenanceStatus.NOT_CONFIGURED, item.updateStatus(25000.0, 1_000_000L));

        // Negative intervalKm treated as unconfigured
        item.setIntervalKm(-500.0);
        assertEquals(MaintenanceStatus.NOT_CONFIGURED, item.updateStatus(25000.0, 1_000_000L));

        // Setting valid intervalKm updates dueAtOdometerKm relative to lastServiceOdometerKm
        item.setIntervalKm(10000.0);
        item.setEarlyAlertKm(1000.0);
        assertEquals(30000.0, item.getDueAtOdometerKm(), 0.001);
        assertEquals(MaintenanceStatus.ON_TRACK, item.updateStatus(25000.0, 1_000_000L));

        // Setting intervalDays with lastServiceAt sets dueAtDate; 0/null clears it
        long baseTime = Instant.parse("2026-12-01T00:00:00Z").toEpochMilli();
        item.setLastServiceAt(baseTime);
        item.setIntervalDays(90);
        assertNotNull(item.getDueAtDate());
        item.setIntervalDays(0);
        assertNull(item.getDueAtDate());
        item.setIntervalDays(30);
        assertNotNull(item.getDueAtDate());
        item.setIntervalDays(null);
        assertNull(item.getDueAtDate());

        // markServiced updates km & optional date schedule cleanly
        item.setIntervalDays(60);
        item.markServiced(30500.0, baseTime);
        assertEquals(30500.0, item.getLastServiceOdometerKm(), 0.001);
        assertEquals(40500.0, item.getDueAtOdometerKm(), 0.001);
        assertNotNull(item.getDueAtDate());
        assertEquals(MaintenanceStatus.ON_TRACK, item.getStatus());
    }

    @Test
    public void usedPercentAndDrivenSinceLastService_boundariesClampedBetweenZeroAndHundred() {
        MaintenanceItem zeroInterval = new MaintenanceItem(
                4L, 1L, "Check", "Check",
                0.0, 0.0, 10000.0, "Baseline", 10000.0, MaintenanceStatus.NOT_CONFIGURED);
        assertEquals(0, zeroInterval.getUsedPercent(15000.0));

        MaintenanceItem item = new MaintenanceItem(
                5L, 1L, "Air Filter", "Air Filter",
                10000.0, 1000.0, 10000.0, "Baseline", 20000.0, MaintenanceStatus.ON_TRACK);
        assertEquals(0.0, item.getDrivenSinceLastService(9500.0), 0.001);
        assertEquals(0, item.getUsedPercent(9500.0));
        assertEquals(0, item.getUsedPercent(10000.0));
        assertEquals(50, item.getUsedPercent(15000.0));
        assertEquals(100, item.getUsedPercent(20000.0));
        assertEquals(100, item.getUsedPercent(25000.0));
        assertEquals(5000.0, item.getDrivenSinceLastService(15000.0), 0.001);
    }
}
