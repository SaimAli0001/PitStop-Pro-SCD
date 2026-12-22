package com.example.pitstoppro;

import com.example.pitstoppro.control.OdometerRecalculationEngine;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.TripStatus;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Unit tests covering all Part D Section 15 trip deletion & odometer recalculation scenarios. */
public class TripDeletionAndOdometerTest {

    @Test
    public void deleteFirstCompletedTrip_recalculatesSubsequentTripBoundsAndVehicleOdo() {
        // Baseline = 10,000 km; remaining Trip #2 (12 km) and Trip #3 (8 km) after Trip #1 (15 km) deleted
        List<OdometerRecalculationEngine.AppliedTripRecord> remainingTrips = Arrays.asList(
                new OdometerRecalculationEngine.AppliedTripRecord(2L, 12.0, 2_000L, 10015.0, 10027.0),
                new OdometerRecalculationEngine.AppliedTripRecord(3L, 8.0, 3_000L, 10027.0, 10035.0)
        );

        OdometerRecalculationEngine.RecalculationResult res =
                OdometerRecalculationEngine.recalculate(10000.0, remainingTrips, Collections.emptyList());

        assertTrue(res.safe);
        assertEquals(10020.0, res.newCurrentOdometerKm, 0.001);
        assertEquals(2, res.updatedTrips.size());
        assertEquals(10000.0, res.updatedTrips.get(0).beforeOdometerKm, 0.001);
        assertEquals(10012.0, res.updatedTrips.get(0).afterOdometerKm, 0.001);
        assertEquals(10012.0, res.updatedTrips.get(1).beforeOdometerKm, 0.001);
        assertEquals(10020.0, res.updatedTrips.get(1).afterOdometerKm, 0.001);
    }

    @Test
    public void manualOdometerCorrectionAfterDeletedTrip_remainsAuthoritativeAnchor() {
        // Trip #1 (20 km at t=1000) deleted; Manual correction to 15,000 km at t=2000; Trip #2 (5 km) at t=3000
        List<OdometerRecalculationEngine.AppliedTripRecord> remainingTrips = Collections.singletonList(
                new OdometerRecalculationEngine.AppliedTripRecord(2L, 5.0, 3_000L, 15000.0, 15005.0)
        );
        List<OdometerRecalculationEngine.AdjustmentRecord> adjustments = Collections.singletonList(
                new OdometerRecalculationEngine.AdjustmentRecord(10L, 15000.0, "Manual profile correction", 2_000L)
        );

        OdometerRecalculationEngine.RecalculationResult res =
                OdometerRecalculationEngine.recalculate(10000.0, remainingTrips, adjustments);

        assertTrue(res.safe);
        assertEquals(15005.0, res.newCurrentOdometerKm, 0.001);
        assertTrue(res.updatedTrips.isEmpty());
    }

    @Test
    public void manualOdometerCorrectionAfterAllRemainingTrips_isPreservedUnchanged() {
        // Trip #1 (10 km) at t=1000 remains; Trip #2 (25 km) at t=2000 deleted; Manual correction to 12,500 at t=3000
        List<OdometerRecalculationEngine.AppliedTripRecord> remainingTrips = Collections.singletonList(
                new OdometerRecalculationEngine.AppliedTripRecord(1L, 10.0, 1_000L, 10000.0, 10010.0)
        );
        List<OdometerRecalculationEngine.AdjustmentRecord> adjustments = Collections.singletonList(
                new OdometerRecalculationEngine.AdjustmentRecord(11L, 12500.0, "Edited in vehicle form", 3_000L)
        );

        OdometerRecalculationEngine.RecalculationResult res =
                OdometerRecalculationEngine.recalculate(10000.0, remainingTrips, adjustments);

        assertTrue(res.safe);
        assertEquals(12500.0, res.newCurrentOdometerKm, 0.001);
    }

    @Test
    public void tripDerivedDistanceCorrectionAdjustments_areIgnoredDuringRecalculation() {
        // Trip-specific adjustment string "Trip #1 distance correction" must not pin odometer after Trip #1 is deleted
        List<OdometerRecalculationEngine.AdjustmentRecord> adjustments = Collections.singletonList(
                new OdometerRecalculationEngine.AdjustmentRecord(12L, 10040.0, "Trip #1 distance correction", 2_000L)
        );

        OdometerRecalculationEngine.RecalculationResult res =
                OdometerRecalculationEngine.recalculate(10000.0, Collections.emptyList(), adjustments);

        assertTrue(res.safe);
        assertEquals(10000.0, res.newCurrentOdometerKm, 0.001);
    }

    @Test
    public void pendingAndDiscardedTrips_neverAffectBaselineAndInvalidStateFailsExplicitly() {
        Trip pending = new Trip(99L, 1L, LocalDateTime.now().minusMinutes(8), LocalDateTime.now(),
                4.2, TripStatus.PENDING_CONFIRMATION, "AUTO_GPS", "Today", "11:00", "8 min", "11:00",
                "Origin", 30.0, 10000.0, 10000.0, "Today");
        assertFalse(pending.isOdometerApplied());

        OdometerRecalculationEngine.RecalculationResult badBaseline =
                OdometerRecalculationEngine.recalculate(-50.0, Collections.emptyList(), Collections.emptyList());
        assertFalse(badBaseline.safe);

        OdometerRecalculationEngine.RecalculationResult badTrip =
                OdometerRecalculationEngine.recalculate(1000.0, Collections.singletonList(
                        new OdometerRecalculationEngine.AppliedTripRecord(5L, -3.0, 1000L, 1000.0, 997.0)
                ), Collections.emptyList());
        assertFalse(badTrip.safe);
    }
}
