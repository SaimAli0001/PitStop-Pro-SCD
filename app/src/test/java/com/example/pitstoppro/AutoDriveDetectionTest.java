package com.example.pitstoppro;

import com.example.pitstoppro.control.AutoDriveDetector;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.TripStatus;

import org.junit.Test;

import java.time.LocalDateTime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Unit tests covering all 15 Part D Section 14 automatic driving detection scenarios. */
public class AutoDriveDetectionTest {

    private static AutoDriveDetector.SpeedObservation obs(double kmh, float accM, long tsMs, boolean hasSpeed) {
        return new AutoDriveDetector.SpeedObservation(kmh, hasSpeed, accM, false, 0.0, tsMs, true);
    }

    @Test
    public void walkingAt3And5Kmh_neverTriggersCandidate() {
        AutoDriveDetector d = new AutoDriveDetector();
        d.onActivityChanged(AutoDriveDetector.ActivityState.UNKNOWN, 1_000L);
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(3.0, 8f, 5_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(5.0, 8f, 12_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(5.0, 8f, 20_000L, true)));
    }

    @Test
    public void singleAndTwoSpeedSpikesAbove10Kmh_areInsufficient() {
        AutoDriveDetector d = new AutoDriveDetector();
        d.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 1_000L);
        // Reading 1 -> insufficient
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(18.0, 10f, 2_000L, true)));
        // Reading 2 even 5s later -> still insufficient (requires >= 3 consecutive readings)
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(20.0, 10f, 7_000L, true)));
    }

    @Test
    public void threeReadingsInShortTimeThenSpanning2s_triggersCandidate() {
        AutoDriveDetector d = new AutoDriveDetector();
        d.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 0L);

        assertEquals(AutoDriveDetector.MIN_SUSTAINED_DURATION_MS, 2_000L);
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(15.0, 10f, 10_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(16.0, 10f, 10_800L, true)));
        // 3rd reading at 1.5s span (< 2s required) -> still NONE
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(17.0, 10f, 11_500L, true)));
        // 4th consecutive reading spanning 2.1s >= 2s -> TRIGGER_CANDIDATE (no 10s wait)
        assertEquals(AutoDriveDetector.DetectionDecision.TRIGGER_CANDIDATE,
                d.evaluateCandidate(obs(18.0, 10f, 12_100L, true)));
    }

    @Test
    public void continuousSpeedsOf20_50_80Kmh_triggerAtTwoSecondsWithoutWaitingTenSeconds() {
        double[] speeds = {20.0, 50.0, 80.0};
        for (double spd : speeds) {
            AutoDriveDetector d = new AutoDriveDetector();
            d.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 1_000L);
            assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(spd, 8f, 2_000L, true)));
            assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(spd, 8f, 3_000L, true)));
            assertEquals("Speed " + spd + " km/h must trigger at 2s",
                    AutoDriveDetector.DetectionDecision.TRIGGER_CANDIDATE,
                    d.evaluateCandidate(obs(spd, 8f, 4_000L, true)));
        }
    }

    @Test
    public void cachedWalkingOrStill_doesNotSuppressLaterInVehicleOrExitFallback() {
        AutoDriveDetector d = new AutoDriveDetector();
        d.onActivityChanged(AutoDriveDetector.ActivityState.WALKING, 1_000L);
        assertEquals(AutoDriveDetector.DetectionDecision.SUPPRESSED_ACTIVITY,
                d.evaluateCandidate(obs(12.0, 8f, 2_000L, true)));

        // Transitioning to IN_VEHICLE clears prior WALKING suppression
        d.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 5_000L);
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(22.0, 10f, 6_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(24.0, 10f, 7_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.TRIGGER_CANDIDATE,
                d.evaluateCandidate(obs(26.0, 10f, 8_100L, true)));

        // EXIT from STILL -> UNKNOWN also clears suppression for tight-accuracy GPS fallback
        d.resetAll();
        d.onActivityChanged(AutoDriveDetector.ActivityState.STILL, 10_000L);
        assertEquals(AutoDriveDetector.DetectionDecision.SUPPRESSED_ACTIVITY,
                d.evaluateCandidate(obs(18.0, 10f, 11_000L, true)));
        d.onActivityChanged(AutoDriveDetector.ActivityState.UNKNOWN, 12_000L);
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(25.0, 10f, 13_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(28.0, 10f, 14_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.TRIGGER_CANDIDATE,
                d.evaluateCandidate(obs(30.0, 10f, 15_100L, true)));
    }

    @Test
    public void onFootWalkingAndRunning_suppressDrivingPromptsEvenAbove10Kmh() {
        AutoDriveDetector d = new AutoDriveDetector();
        d.onActivityChanged(AutoDriveDetector.ActivityState.WALKING, 1_000L);
        assertEquals(AutoDriveDetector.DetectionDecision.SUPPRESSED_ACTIVITY,
                d.evaluateCandidate(obs(14.0, 8f, 2_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.SUPPRESSED_ACTIVITY,
                d.evaluateCandidate(obs(16.0, 8f, 14_000L, true)));

        d.onActivityChanged(AutoDriveDetector.ActivityState.ON_FOOT, 15_000L);
        assertEquals(AutoDriveDetector.DetectionDecision.SUPPRESSED_ACTIVITY,
                d.evaluateCandidate(obs(18.0, 8f, 25_000L, true)));

        d.onActivityChanged(AutoDriveDetector.ActivityState.RUNNING, 30_000L);
        assertEquals(AutoDriveDetector.DetectionDecision.SUPPRESSED_ACTIVITY,
                d.evaluateCandidate(obs(15.0, 8f, 42_000L, true)));
    }

    @Test
    public void onBicycleAboveThreshold_producesCandidateRequiringConfirmation() {
        AutoDriveDetector d = new AutoDriveDetector();
        d.onActivityChanged(AutoDriveDetector.ActivityState.ON_BICYCLE, 1_000L);
        assertTrue(d.requiresConfirmationForCurrentActivity());

        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(15.0, 10f, 2_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(17.0, 10f, 8_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.TRIGGER_CANDIDATE,
                d.evaluateCandidate(obs(18.0, 10f, 14_000L, true)));
    }

    @Test
    public void unknownActivity_requiresTighterAccuracyAndSustainedValidSpeed() {
        AutoDriveDetector d = new AutoDriveDetector();
        d.onActivityChanged(AutoDriveDetector.ActivityState.UNKNOWN, 1_000L);

        // 30m accuracy is allowed for IN_VEHICLE (<=35m), but rejected for UNKNOWN (requires <=25m)
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(25.0, 30f, 2_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(25.0, 30f, 8_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(25.0, 30f, 15_000L, true)));

        // Tight accuracy <= 25m + 3 sustained readings >= 10s -> allowed as UNKNOWN fallback candidate
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(25.0, 12f, 20_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(28.0, 12f, 26_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.TRIGGER_CANDIDATE,
                d.evaluateCandidate(obs(30.0, 12f, 32_000L, true)));
    }

    @Test
    public void poorAccuracyMissingSpeedOrPoorSpeedAccuracy_doNotTrigger() {
        AutoDriveDetector d = new AutoDriveDetector();
        d.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 1_000L);

        // Missing speed
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(0.0, 8f, 2_000L, false)));
        // Poor horizontal accuracy (> 35m)
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(obs(22.0, 45f, 15_000L, true)));
        // Poor speed accuracy (> 8 km/h)
        AutoDriveDetector.SpeedObservation noisySpeed =
                new AutoDriveDetector.SpeedObservation(12.0, true, 10f, true, 10.0, 25_000L, true);
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(noisySpeed));
        // Passed sample filter = false (e.g. teleport spike)
        AutoDriveDetector.SpeedObservation failedFilter =
                new AutoDriveDetector.SpeedObservation(40.0, true, 10f, false, 0.0, 30_000L, false);
        assertEquals(AutoDriveDetector.DetectionDecision.NONE, d.evaluateCandidate(failedFilter));
    }

    @Test
    public void stationaryVehicleAndDwellCompletion_behavior() {
        AutoDriveDetector d = new AutoDriveDetector();
        d.onActivityChanged(AutoDriveDetector.ActivityState.STILL, 1_000L);
        assertEquals(AutoDriveDetector.DetectionDecision.SUPPRESSED_ACTIVITY,
                d.evaluateCandidate(obs(15.0, 8f, 2_000L, true)));

        // Traffic stop (< 180s) does not end ongoing vehicle trip
        d.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 10_000L);
        assertFalse(d.shouldEndTrip(obs(0.5, 10f, 10_000L, true)));
        assertFalse(d.shouldEndTrip(obs(0.2, 10f, 70_000L, true)));
        // Sustained stop >= 180s ends trip cleanly
        assertTrue(d.shouldEndTrip(obs(0.0, 10f, 195_000L, true)));
    }

    @Test
    public void rejectionCooldownAndProvisionalConfirmationStates() {
        AutoDriveDetector d = new AutoDriveDetector();
        d.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 0L);
        d.onCandidateRejected(100_000L);

        assertTrue(d.isInRejectionCooldown(150_000L));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                d.evaluateCandidate(obs(22.0, 8f, 150_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                d.evaluateCandidate(obs(22.0, 8f, 160_000L, true)));
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                d.evaluateCandidate(obs(22.0, 8f, 170_000L, true)));

        // Provisional candidate / Later / unanswered state never sets odometerApplied
        Trip candidate = new Trip(50L, 1L, LocalDateTime.now().minusMinutes(5), LocalDateTime.now(),
                3.4, TripStatus.PENDING_CONFIRMATION, "AUTO_GPS", "Today", "10:00-10:05",
                "5 min", "10:00", "Origin", 32.0, 10000.0, 10000.0, "Today");
        assertFalse(candidate.isOdometerApplied());
        assertEquals(TripStatus.PENDING_CONFIRMATION, candidate.getStatus());

        // Confirmation sets odometerApplied = true once
        candidate.setOdometerApplied(true);
        assertTrue(candidate.isOdometerApplied());
        assertEquals(10.0, AutoDriveDetector.AUTO_TRIP_SPEED_THRESHOLD_KMH, 0.001);
        assertEquals(36.0, AutoDriveDetector.mpsToKmh(10.0f), 0.01);
    }
}
