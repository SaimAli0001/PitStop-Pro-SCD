package com.example.pitstoppro;

import com.example.pitstoppro.control.AutoDriveDetector;
import com.example.pitstoppro.control.LocationSampleFilter;
import com.example.pitstoppro.control.StationDwellDetector;
import com.example.pitstoppro.service.StationLookupProvider;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Exact boundary-value and equivalence-partition tests for {@link AutoDriveDetector}
 * and {@link StationDwellDetector}.
 */
public class DetectorBoundaryAndPartitionTest {

    private static AutoDriveDetector.SpeedObservation obs(double kmh, boolean hasSpeed,
                                                          float accM, boolean hasSpeedAcc,
                                                          double speedAccKmh, long tsMs,
                                                          boolean passedFilter) {
        return new AutoDriveDetector.SpeedObservation(
                kmh, hasSpeed, accM, hasSpeedAcc, speedAccKmh, tsMs, passedFilter);
    }

    private static StationLookupProvider fixedProvider(StationLookupProvider.StationInfo station) {
        return (lat, lng, radiusMeters) -> {
            if (station != null && station.distanceMeters <= radiusMeters) {
                return station;
            }
            return null;
        };
    }

    // -------------------------------------------------------------------------
    // AutoDriveDetector
    // -------------------------------------------------------------------------

    @Test
    public void mpsToKmh_negativeZeroPositiveAndNonFinite_returnsExpectedKmh() {
        assertEquals(0.0, AutoDriveDetector.mpsToKmh(-1f), 0.0001);
        assertEquals(0.0, AutoDriveDetector.mpsToKmh(0f), 0.0001);
        assertEquals(36.0, AutoDriveDetector.mpsToKmh(10f), 0.0001);
        assertEquals(0.0, AutoDriveDetector.mpsToKmh(Float.NaN), 0.0001);
        assertEquals(0.0, AutoDriveDetector.mpsToKmh(Float.POSITIVE_INFINITY), 0.0001);
        assertEquals(0.0, AutoDriveDetector.mpsToKmh(Float.NEGATIVE_INFINITY), 0.0001);
    }

    @Test
    public void evaluateCandidate_speedExactBoundariesAndMaxImpliedSpeed() {
        AutoDriveDetector d = new AutoDriveDetector();
        d.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 0L);

        // Immediately below threshold (9.99) -> rejected
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                d.evaluateCandidate(obs(9.99, true, 10f, false, 0.0, 1_000L, true)));
        assertEquals(0, d.getConsecutiveValidCount());

        // Exactly at threshold (10.00) -> accepted
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                d.evaluateCandidate(obs(10.00, true, 10f, false, 0.0, 2_000L, true)));
        assertEquals(1, d.getConsecutiveValidCount());

        // Just above threshold (10.01) -> accepted
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                d.evaluateCandidate(obs(10.01, true, 10f, false, 0.0, 3_000L, true)));
        assertEquals(2, d.getConsecutiveValidCount());

        // Upper boundary MAX_IMPLIED_SPEED_KMH -> accepted and triggers (3rd reading, 2000ms span)
        assertEquals(AutoDriveDetector.DetectionDecision.TRIGGER_CANDIDATE,
                d.evaluateCandidate(obs(LocationSampleFilter.MAX_IMPLIED_SPEED_KMH, true, 10f, false, 0.0, 4_000L, true)));

        // Above MAX_IMPLIED_SPEED_KMH -> rejected and resets streak
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                d.evaluateCandidate(obs(LocationSampleFilter.MAX_IMPLIED_SPEED_KMH + 0.1, true, 10f, false, 0.0, 5_000L, true)));
        assertEquals(0, d.getConsecutiveValidCount());

        // Non-finite speeds rejected
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                d.evaluateCandidate(obs(Double.NaN, true, 10f, false, 0.0, 6_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                d.evaluateCandidate(obs(Double.POSITIVE_INFINITY, true, 10f, false, 0.0, 7_000L, true)));
    }

    @Test
    public void evaluateCandidate_fastAndStandardDurationExactBoundaries() {
        // Fast IN_VEHICLE path: 2 readings, 1199ms NONE vs 1200ms TRIGGER
        AutoDriveDetector fast = new AutoDriveDetector();
        fast.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 0L);
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                fast.evaluateCandidate(obs(25.0, true, 20.0f, true, 4.0, 1_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                fast.evaluateCandidate(obs(25.0, true, 20.0f, true, 4.0, 2_199L, true)));
        assertEquals(1_199L, fast.getCurrentSustainedDurationMs());

        fast.resetCandidateStreak();
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                fast.evaluateCandidate(obs(25.0, true, 20.0f, true, 4.0, 1_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.TRIGGER_CANDIDATE,
                fast.evaluateCandidate(obs(25.0, true, 20.0f, true, 4.0, 2_200L, true)));

        // Standard path (no speed accuracy): 3 readings, 1999ms NONE vs 2000ms TRIGGER
        AutoDriveDetector std = new AutoDriveDetector();
        std.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 0L);
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                std.evaluateCandidate(obs(25.0, true, 10f, false, 0.0, 1_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                std.evaluateCandidate(obs(25.0, true, 10f, false, 0.0, 2_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                std.evaluateCandidate(obs(25.0, true, 10f, false, 0.0, 2_999L, true)));

        std.resetCandidateStreak();
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                std.evaluateCandidate(obs(25.0, true, 10f, false, 0.0, 1_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                std.evaluateCandidate(obs(25.0, true, 10f, false, 0.0, 2_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.TRIGGER_CANDIDATE,
                std.evaluateCandidate(obs(25.0, true, 10f, false, 0.0, 3_000L, true)));
    }

    @Test
    public void evaluateCandidate_horizontalAndSpeedAccuracyExactBoundaries() {
        // UNKNOWN horizontal accuracy boundary: 25.0m accepted, 25.1m rejected
        AutoDriveDetector unk = new AutoDriveDetector();
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                unk.evaluateCandidate(obs(20.0, true, 25.0f, false, 0.0, 1_000L, true)));
        assertEquals(1, unk.getConsecutiveValidCount());
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                unk.evaluateCandidate(obs(20.0, true, 25.1f, false, 0.0, 2_000L, true)));
        assertEquals(0, unk.getConsecutiveValidCount());

        // Zero horizontal accuracy rejected
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                unk.evaluateCandidate(obs(20.0, true, 0f, false, 0.0, 3_000L, true)));
        assertEquals(0, unk.getConsecutiveValidCount());

        // IN_VEHICLE horizontal accuracy boundary: 35.0m accepted, 35.1m rejected
        AutoDriveDetector veh = new AutoDriveDetector();
        veh.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 0L);
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                veh.evaluateCandidate(obs(20.0, true, 35.0f, false, 0.0, 1_000L, true)));
        assertEquals(1, veh.getConsecutiveValidCount());
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                veh.evaluateCandidate(obs(20.0, true, 35.1f, false, 0.0, 2_000L, true)));
        assertEquals(0, veh.getConsecutiveValidCount());

        // Speed accuracy boundaries: negative, > 8.0, NaN, and (speed - speedAcc) < 5.0 vs == 5.0
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                veh.evaluateCandidate(obs(20.0, true, 10f, true, -0.1, 3_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                veh.evaluateCandidate(obs(20.0, true, 10f, true, 8.1, 4_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                veh.evaluateCandidate(obs(20.0, true, 10f, true, Double.NaN, 5_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                veh.evaluateCandidate(obs(10.0, true, 10f, true, 5.01, 6_000L, true)));
        assertEquals(0, veh.getConsecutiveValidCount());

        // Exact lower margin: speed(10.0) - speedAcc(5.0) == 5.0 -> accepted
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                veh.evaluateCandidate(obs(10.0, true, 10f, true, 5.0, 7_000L, true)));
        assertEquals(1, veh.getConsecutiveValidCount());

        // Fast streak disqualified when horizontal accuracy is 20.1f (> 20f) or speedAcc is 4.1 (> 4.0)
        veh.resetCandidateStreak();
        veh.evaluateCandidate(obs(25.0, true, 20.1f, true, 2.0, 10_000L, true));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                veh.evaluateCandidate(obs(25.0, true, 20.1f, true, 2.0, 11_500L, true)));

        veh.resetCandidateStreak();
        veh.evaluateCandidate(obs(25.0, true, 15.0f, true, 4.1, 20_000L, true));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                veh.evaluateCandidate(obs(25.0, true, 15.0f, true, 4.1, 21_500L, true)));
    }

    @Test
    public void evaluateCandidate_nullMissingSpeedFilterFailAndOutOfOrderTimestamp() {
        AutoDriveDetector d = new AutoDriveDetector();
        d.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 0L);

        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(null));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                d.evaluateCandidate(obs(30.0, false, 10f, false, 0.0, 1_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                d.evaluateCandidate(obs(30.0, true, 10f, false, 0.0, 2_000L, false)));

        // Out-of-order timestamp resets streak count to 1
        d.evaluateCandidate(obs(30.0, true, 10f, false, 0.0, 10_000L, true));
        assertEquals(1, d.getConsecutiveValidCount());
        d.evaluateCandidate(obs(30.0, true, 10f, false, 0.0, 9_500L, true));
        assertEquals(1, d.getConsecutiveValidCount());
        assertEquals(0L, d.getCurrentSustainedDurationMs());

        // Null activity resolves to UNKNOWN
        d.onActivityChanged(null, 12_000L);
        assertEquals(AutoDriveDetector.ActivityState.UNKNOWN, d.getCurrentActivity());
    }

    @Test
    public void expireStaleStillIfDriving_exactTimeSpeedAndAccuracyBoundaries() {
        AutoDriveDetector d = new AutoDriveDetector();
        // Non-STILL state -> false
        assertFalse(d.expireStaleStillIfDriving(30.0, true, 10f, 50_000L));

        d.onActivityChanged(AutoDriveDetector.ActivityState.STILL, 10_000L);
        // 19,999ms (< 20,000ms) -> false
        assertFalse(d.expireStaleStillIfDriving(20.0, true, 10f, 29_999L));
        // Speed 14.99 (< 15.0) -> false
        assertFalse(d.expireStaleStillIfDriving(14.99, true, 10f, 30_000L));
        // Accuracy 25.1 (> 25.0) -> false
        assertFalse(d.expireStaleStillIfDriving(15.0, true, 25.1f, 30_000L));
        // Missing speed -> false
        assertFalse(d.expireStaleStillIfDriving(20.0, false, 10f, 30_000L));
        // Exact valid boundary: 20,000ms, 15.0 km/h, 25.0m -> true and switches to UNKNOWN
        assertTrue(d.expireStaleStillIfDriving(15.0, true, 25.0f, 30_000L));
        assertEquals(AutoDriveDetector.ActivityState.UNKNOWN, d.getCurrentActivity());
        assertEquals(30_000L, d.getLastActivityChangedAtMs());
    }

    @Test
    public void shouldEndTrip_stationarySpeedAndDurationBoundariesForVehicleAndNonVehicle() {
        AutoDriveDetector d = new AutoDriveDetector();
        d.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 0L);

        assertFalse(d.shouldEndTrip(null));
        // Poor accuracy ignored
        assertFalse(d.shouldEndTrip(obs(0.0, true, 0f, false, 0.0, 1_000L, true)));
        assertFalse(d.shouldEndTrip(obs(0.0, true, 35.1f, false, 0.0, 1_000L, true)));

        // In-vehicle threshold: 180,000ms (179,999ms false vs 180,000ms true)
        assertFalse(d.shouldEndTrip(obs(2.49, true, 10f, false, 0.0, 1_000L, true)));
        assertFalse(d.shouldEndTrip(obs(0.0, false, 10f, false, 0.0, 180_999L, true)));
        assertTrue(d.shouldEndTrip(obs(0.0, true, 10f, false, 0.0, 181_000L, true)));

        // Speed >= 5.0 resets stationary timer
        assertFalse(d.shouldEndTrip(obs(5.0, true, 10f, false, 0.0, 200_000L, true)));
        assertFalse(d.shouldEndTrip(obs(0.0, true, 10f, false, 0.0, 201_000L, true)));

        // Non-vehicle threshold: 90,000ms (89,999ms false vs 90,000ms true)
        d.onActivityChanged(AutoDriveDetector.ActivityState.WALKING, 202_000L);
        assertFalse(d.shouldEndTrip(obs(0.0, true, 10f, false, 0.0, 290_999L, true)));
        assertTrue(d.shouldEndTrip(obs(0.0, true, 10f, false, 0.0, 291_000L, true)));
    }

    // -------------------------------------------------------------------------
    // StationDwellDetector
    // -------------------------------------------------------------------------

    @Test
    public void evaluateFix_speedPartitionsStationaryApproachingAndPassingBoundaries() {
        StationLookupProvider.StationInfo st = new StationLookupProvider.StationInfo(
                "pso-1", "PSO Model Town", "PSO", 31.48, 74.32, "Lahore", 30.0, "Main Blvd");
        StationLookupProvider provider = fixedProvider(st);

        StationDwellDetector d = new StationDwellDetector();
        // Passing (> 7.0 km/h) -> IDLE
        StationDwellDetector.EvaluationResult rPass = d.evaluateFix(31.48, 74.32, 7.01, 10f, 1_000L, provider);
        assertEquals(StationDwellDetector.WatchState.IDLE, rPass.state);
        assertEquals("passing_speed", rPass.rejectionReason);

        // Upper approaching boundary (7.00) -> APPROACHING
        StationDwellDetector.EvaluationResult rAppHigh = d.evaluateFix(31.48, 74.32, 7.00, 10f, 2_000L, provider);
        assertEquals(StationDwellDetector.WatchState.APPROACHING, rAppHigh.state);
        assertTrue(d.isStationWatchActive());

        // Lower approaching boundary (2.51) -> APPROACHING
        StationDwellDetector.EvaluationResult rAppLow = d.evaluateFix(31.48, 74.32, 2.51, 10f, 3_000L, provider);
        assertEquals(StationDwellDetector.WatchState.APPROACHING, rAppLow.state);

        // Upper stationary boundary (2.50) -> DWELLING
        StationDwellDetector.EvaluationResult rDwell = d.evaluateFix(31.48, 74.32, 2.50, 10f, 4_000L, provider);
        assertEquals(StationDwellDetector.WatchState.DWELLING, rDwell.state);
        assertEquals(1, rDwell.validDwellSamples);
        assertEquals("pso-1", d.getCurrentPlaceId());
        assertEquals("PSO Model Town", d.getCurrentPlaceName());
        assertEquals(4_000L, d.getDwellStartedAtMs());
    }

    @Test
    public void evaluateFix_accuracyAndInvalidSensorInputs() {
        StationLookupProvider.StationInfo st = new StationLookupProvider.StationInfo(
                "pso-2", "Shell Gulberg", "Shell", 31.50, 74.34, "Lahore", 25.0, "Gulberg");
        StationLookupProvider provider = fixedProvider(st);
        StationDwellDetector d = new StationDwellDetector();

        assertEquals("no_provider", d.evaluateFix(31.50, 74.34, 0.0, 10f, 1_000L, null).rejectionReason);
        assertEquals("poor_accuracy", d.evaluateFix(31.50, 74.34, 0.0, 0f, 2_000L, provider).rejectionReason);
        assertEquals("poor_accuracy", d.evaluateFix(31.50, 74.34, 0.0, 35.1f, 3_000L, provider).rejectionReason);
        assertEquals("invalid_fix", d.evaluateFix(Double.NaN, 74.34, 0.0, 10f, 4_000L, provider).rejectionReason);
        assertEquals("invalid_fix", d.evaluateFix(31.50, Double.POSITIVE_INFINITY, 0.0, 10f, 5_000L, provider).rejectionReason);
        assertEquals("invalid_fix", d.evaluateFix(31.50, 74.34, -0.1, 10f, 6_000L, provider).rejectionReason);

        // Exact max valid accuracy (35.0f) accepted
        StationDwellDetector.EvaluationResult ok = d.evaluateFix(31.50, 74.34, 0.0, 35.0f, 10_000L, provider);
        assertEquals(StationDwellDetector.WatchState.DWELLING, ok.state);

        // Out-of-order timestamp rejected
        assertEquals("out_of_order_fix", d.evaluateFix(31.50, 74.34, 0.0, 10f, 9_000L, provider).rejectionReason);

        // Teleport jump (~100 km in 1 second) rejected
        assertEquals("teleport_jump", d.evaluateFix(32.50, 74.34, 0.0, 10f, 11_000L, provider).rejectionReason);
    }

    @Test
    public void evaluateFix_exactDwellSamplesDurationProximityAndDriftReanchoring() {
        StationLookupProvider.StationInfo near = new StationLookupProvider.StationInfo(
                "pso-3", "Total DHA", "Total", 31.47, 74.40, "Lahore", 75.0, "DHA");
        StationLookupProvider.StationInfo far = new StationLookupProvider.StationInfo(
                "pso-4", "Far Station", "PSO", 31.47, 74.40, "Lahore", 75.1, "Far");

        StationDwellDetector d = new StationDwellDetector();
        // Outside proximity (75.1m > 75.0m) -> IDLE
        assertEquals("outside_proximity",
                d.evaluateFix(31.47, 74.40, 0.0, 10f, 1_000L, fixedProvider(far)).rejectionReason);

        // Exactly at proximity (75.0m) starts dwell
        StationLookupProvider nearProvider = fixedProvider(near);
        assertNull(d.evaluateFix(31.47, 74.40, 0.0, 10f, 10_000L, nearProvider).triggeredStation);
        // Sample 2 at 2,500ms, sample 3 at 4,999ms (< 5,000ms) -> still dwelling
        StationDwellDetector.EvaluationResult s2 = d.evaluateFix(31.47, 74.40, 0.0, 10f, 12_500L, nearProvider);
        assertNull(s2.triggeredStation);
        assertEquals(2, s2.validDwellSamples);
        StationDwellDetector.EvaluationResult s3 = d.evaluateFix(31.47, 74.40, 0.0, 10f, 14_999L, nearProvider);
        assertNull(s3.triggeredStation);
        assertEquals(3, s3.validDwellSamples);

        // Drift > 20m re-anchors dwell back to sample 1 (~30m north)
        StationDwellDetector.EvaluationResult reanchor = d.evaluateFix(31.47030, 74.40, 0.0, 10f, 16_000L, nearProvider);
        assertEquals("reanchored_movement", reanchor.rejectionReason);
        assertEquals(1, reanchor.validDwellSamples);

        // Sample 2 at +2,500ms, sample 3 at +5,000ms triggers via evaluate() wrapper
        assertNull(d.evaluate(31.47030, 74.40, 0.0, 18_500L, nearProvider));
        StationLookupProvider.StationInfo triggered = d.evaluate(31.47030, 74.40, 0.0, 21_000L, nearProvider);
        assertNotNull(triggered);
        assertEquals("pso-3", triggered.placeId);
        assertEquals(StationDwellDetector.WatchState.PROMPTED_COOLDOWN, d.getWatchState());

        // Snooze and decline clear current watch state and keep suppression active
        d.snoozeStation("pso-3", 22_000L);
        assertFalse(d.isStationWatchActive());
        assertEquals("station_cooldown_active",
                d.evaluateFix(31.47030, 74.40, 0.0, 10f, 23_000L, nearProvider).rejectionReason);
        d.markDeclined("pso-3", 24_000L);
        assertEquals(StationDwellDetector.WatchState.PROMPTED_COOLDOWN,
                d.evaluateFix(31.47030, 74.40, 0.0, 10f, 24_000L + StationDwellDetector.SNOOZE_MILLIS + 1000L, nearProvider).state);
    }
}
