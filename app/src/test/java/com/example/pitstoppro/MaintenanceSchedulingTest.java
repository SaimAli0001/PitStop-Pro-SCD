package com.example.pitstoppro;

import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MaintenanceStatus;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Unit tests for maintenance scheduling and status transitions. */
public class MaintenanceSchedulingTest {

    @Test
    public void kmOnlySchedule_transitionsAcrossAllStates() {
        MaintenanceItem item = new MaintenanceItem(
                1L, 1L, "Engine Oil", "Engine Oil",
                5000.0, 500.0, 10000.0, "Baseline", 15000.0, MaintenanceStatus.NOT_CONFIGURED
        );

        assertEquals(MaintenanceStatus.ON_TRACK, item.updateStatus(12000.0, 1_000_000L));
        assertEquals(MaintenanceStatus.DUE_SOON, item.updateStatus(14500.0, 1_000_000L));
        assertEquals(MaintenanceStatus.DUE_SOON, item.updateStatus(14800.0, 1_000_000L));
        assertEquals(MaintenanceStatus.OVERDUE, item.updateStatus(15000.0, 1_000_000L));
        assertEquals(MaintenanceStatus.OVERDUE, item.updateStatus(15300.0, 1_000_000L));
    }

    @Test
    public void dateOnlySchedule_transitionsAcrossStates() {
        long baseTime = 1_700_000_000_000L;

        MaintenanceItem item = new MaintenanceItem(
                2L, 1L, "Insurance", "Insurance",
                0.0, 0.0, 10000.0, "Baseline", 10000.0, MaintenanceStatus.NOT_CONFIGURED
        );

        item.setLastServiceAt(baseTime);
        item.setIntervalDays(30);
        item.setEarlyAlertDays(7);

        long dueAt = item.getDueAtDate();
        long twentyDaysBefore = dueAt - (20L * 86_400_000L);
        long fiveDaysBefore = dueAt - (5L * 86_400_000L);
        long oneDayAfter = dueAt + (1L * 86_400_000L);

        assertEquals(MaintenanceStatus.ON_TRACK, item.updateStatus(10000.0, twentyDaysBefore));
        assertEquals(MaintenanceStatus.DUE_SOON, item.updateStatus(10000.0, fiveDaysBefore));
        assertEquals(MaintenanceStatus.OVERDUE, item.updateStatus(10000.0, oneDayAfter));
    }

    @Test
    public void combinedKmAndDateSchedule_picksWorstStatusAndResetsOnService() {
        long baseTime = 1_700_000_000_000L;

        MaintenanceItem item = new MaintenanceItem(
                3L, 1L, "Oil Filter", "Oil Filter",
                5000.0, 500.0, 20000.0, "Baseline", 25000.0, MaintenanceStatus.NOT_CONFIGURED
        );

        item.setLastServiceAt(baseTime);
        item.setIntervalDays(180);
        item.setEarlyAlertDays(10);

        assertEquals(MaintenanceStatus.OVERDUE,
                item.updateStatus(25200.0, baseTime + 86_400_000L));

        item.markServiced(25200.0, baseTime + 2 * 86_400_000L);

        assertEquals(30200.0, item.getDueAtOdometerKm(), 0.01);
        assertEquals(MaintenanceStatus.ON_TRACK, item.getStatus());
    }

    @Test
    public void unconfiguredSchedule_remainsNotConfigured() {
        MaintenanceItem item = new MaintenanceItem(
                4L, 1L, "Inspect", "Inspect",
                0.0, 0.0, 1000.0, "Baseline", 1000.0, MaintenanceStatus.NOT_CONFIGURED
        );

        assertEquals(MaintenanceStatus.NOT_CONFIGURED,
                item.updateStatus(1500.0, System.currentTimeMillis()));
    }
}