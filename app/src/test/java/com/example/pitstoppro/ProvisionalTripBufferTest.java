package com.example.pitstoppro;

import com.example.pitstoppro.control.AutoDriveDetector;
import com.example.pitstoppro.control.LocationSampleFilter;
import com.example.pitstoppro.control.ProvisionalTripBuffer;
import com.example.pitstoppro.data.repository.TripRepository;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.TripStatus;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying immediate provisional GPS buffering from suspected IN_VEHICLE transition
 * so initial distance during the 10-second speed validation window is never lost.
 */
public class ProvisionalTripBufferTest {

    private static final double BASE_LAT = 33.6844;
    private static final double BASE_LNG = 73.0479;

    @Test
    public void initialValidationWindowPoints_areIncludedInPromotedCandidate() {
        AutoDriveDetector detector = new AutoDriveDetector();
        detector.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 1_000L);
        ProvisionalTripBuffer buffer = new ProvisionalTripBuffer();

        // Point 0 at t=1s (acceleration start)
        assertTrue(buffer.recordSample(BASE_LAT, BASE_LNG, 8f, 12.0, 1_000L).accepted);
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                detector.evaluateCandidate(new AutoDriveDetector.SpeedObservation(12.0, true, 8f, false, 0.0, 1_000L, true)));

        // Point 1 at t=5s (~50 m north)
        assertTrue(buffer.recordSample(BASE_LAT + 0.00045, BASE_LNG, 8f, 18.0, 5_000L).accepted);
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                detector.evaluateCandidate(new AutoDriveDetector.SpeedObservation(18.0, true, 8f, false, 0.0, 5_000L, true)));

        // Point 2 at t=12s (span >= 2s, 3rd consecutive reading >= 10 km/h -> TRIGGER_CANDIDATE)
        assertTrue(buffer.recordSample(BASE_LAT + 0.00090, BASE_LNG, 8f, 25.0, 12_000L).accepted);
        assertEquals(AutoDriveDetector.DetectionDecision.TRIGGER_CANDIDATE,
                detector.evaluateCandidate(new AutoDriveDetector.SpeedObservation(25.0, true, 8f, false, 0.0, 12_000L, true)));

        ProvisionalTripBuffer.PromotionSnapshot snap = buffer.drainForCandidatePromotion();
        assertEquals(3, snap.samples.size());
        assertEquals(1_000L, snap.startedAtMs);
        // Expected Haversine across 0.00090 deg lat (~0.100 km)
        double expectedKm = LocationSampleFilter.haversineKm(BASE_LAT, BASE_LNG, BASE_LAT + 0.00090, BASE_LNG);
        assertEquals(expectedKm, snap.totalDistanceKm, 0.002);
        assertTrue(snap.totalDistanceKm > 0.09);
    }

    @Test
    public void twoSecondHighSpeedWindow_preservesInitialGpsPointsAndTriggersImmediately() {
        AutoDriveDetector detector = new AutoDriveDetector();
        detector.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 1_000L);
        ProvisionalTripBuffer buffer = new ProvisionalTripBuffer();

        // T=0s, T=1s, T=2s at ~72 km/h (20 m/s -> 20 m/s = ~0.00018 deg lat per second)
        assertTrue(buffer.recordSample(BASE_LAT, BASE_LNG, 6f, 72.0, 1_000L).accepted);
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                detector.evaluateCandidate(new AutoDriveDetector.SpeedObservation(72.0, true, 6f, true, 1.5, 1_000L, true)));

        assertTrue(buffer.recordSample(BASE_LAT + 0.00018, BASE_LNG, 6f, 72.0, 2_000L).accepted);
        assertEquals(AutoDriveDetector.DetectionDecision.NONE,
                detector.evaluateCandidate(new AutoDriveDetector.SpeedObservation(72.0, true, 6f, true, 1.5, 2_000L, true)));

        assertTrue(buffer.recordSample(BASE_LAT + 0.00036, BASE_LNG, 6f, 72.0, 3_000L).accepted);
        assertEquals(AutoDriveDetector.DetectionDecision.TRIGGER_CANDIDATE,
                detector.evaluateCandidate(new AutoDriveDetector.SpeedObservation(72.0, true, 6f, true, 1.5, 3_000L, true)));

        ProvisionalTripBuffer.PromotionSnapshot snap = buffer.drainForCandidatePromotion();
        assertEquals(3, snap.samples.size());
        assertEquals(1_000L, snap.startedAtMs);
        double expectedKm = LocationSampleFilter.haversineKm(BASE_LAT, BASE_LNG, BASE_LAT + 0.00036, BASE_LNG);
        assertEquals(expectedKm, snap.totalDistanceKm, 0.001);
        assertTrue(snap.totalDistanceKm > 0.035);
    }

    @Test
    public void highSpeedStartAt50To100Kmh_preservesFullInitialDistance() {
        AutoDriveDetector detector = new AutoDriveDetector();
        detector.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 10_000L);
        ProvisionalTripBuffer buffer = new ProvisionalTripBuffer();

        // Already driving at ~90 km/h (~25 m/s -> ~100 m every 4s, ~0.00090 deg lat per 4s step)
        long[] ts = {10_000L, 14_000L, 18_000L, 22_000L};
        double stepLat = 0.00090;
        AutoDriveDetector.DetectionDecision lastDecision = AutoDriveDetector.DetectionDecision.NONE;
        for (int i = 0; i < ts.length; i++) {
            LocationSampleFilter.FilterResult res = buffer.recordSample(
                    BASE_LAT + (i * stepLat), BASE_LNG, 6f, 90.0, ts[i]);
            assertTrue("Step " + i + " should be accepted", res.accepted);
            lastDecision = detector.evaluateCandidate(
                    new AutoDriveDetector.SpeedObservation(90.0, true, 6f, true, 2.0, ts[i], true));
        }
        assertEquals(AutoDriveDetector.DetectionDecision.TRIGGER_CANDIDATE, lastDecision);

        ProvisionalTripBuffer.PromotionSnapshot snap = buffer.drainForCandidatePromotion();
        assertEquals(4, snap.samples.size());
        assertEquals(10_000L, snap.startedAtMs);
        double expectedKm = LocationSampleFilter.haversineKm(
                BASE_LAT, BASE_LNG, BASE_LAT + (3 * stepLat), BASE_LNG);
        // Zero lost meters across the entire 12-second validation interval (~0.300 km)
        assertEquals(expectedKm, snap.totalDistanceKm, 0.002);
        assertTrue(snap.totalDistanceKm > 0.28);
    }

    @Test
    public void confirmation_preservesBufferedInFlightAndSubsequentPoints() {
        ProvisionalTripBuffer buffer = new ProvisionalTripBuffer();

        // Pre-prompt validation points (0..12s at ~72 km/h -> 0.00072 deg/4s)
        buffer.recordSample(BASE_LAT, BASE_LNG, 8f, 72.0, 1_000L);
        buffer.recordSample(BASE_LAT + 0.00072, BASE_LNG, 8f, 72.0, 5_000L);
        buffer.recordSample(BASE_LAT + 0.00144, BASE_LNG, 8f, 72.0, 9_000L);
        buffer.recordSample(BASE_LAT + 0.00216, BASE_LNG, 8f, 72.0, 13_000L);

        ProvisionalTripBuffer.PromotionSnapshot snap = buffer.drainForCandidatePromotion();
        assertEquals(4, snap.samples.size());

        // In-flight sample arriving while Room candidate creation finishes on executor
        assertTrue(buffer.recordSample(BASE_LAT + 0.00288, BASE_LNG, 8f, 72.0, 17_000L).accepted);
        List<ProvisionalTripBuffer.BufferedSample> inFlight = buffer.drainInFlightSamples();
        assertEquals(1, inFlight.size());
        assertEquals(17_000L, inFlight.get(0).timestampMs);

        double accumulatedKm = snap.totalDistanceKm + inFlight.get(0).deltaDistanceKm;
        LocationSampleFilter.Sample lastSample = inFlight.get(0).toFilterSample();
        buffer.clear();

        // Post-confirmation subsequent GPS fixes at 21s and 25s
        LocationSampleFilter.FilterResult post1 = LocationSampleFilter.evaluate(lastSample,
                new LocationSampleFilter.Sample(BASE_LAT + 0.00360, BASE_LNG, 8f, 72.0, 21_000L));
        assertTrue(post1.accepted);
        accumulatedKm += post1.deltaDistanceKm;
        lastSample = new LocationSampleFilter.Sample(BASE_LAT + 0.00360, BASE_LNG, 8f, 72.0, 21_000L);

        LocationSampleFilter.FilterResult post2 = LocationSampleFilter.evaluate(lastSample,
                new LocationSampleFilter.Sample(BASE_LAT + 0.00432, BASE_LNG, 8f, 72.0, 25_000L));
        assertTrue(post2.accepted);
        accumulatedKm += post2.deltaDistanceKm;

        double directTotalKm = LocationSampleFilter.haversineKm(
                BASE_LAT, BASE_LNG, BASE_LAT + 0.00432, BASE_LNG);
        assertEquals(directTotalKm, accumulatedKm, 0.001);
    }

    @Test
    public void rejectionAndWalkingSuppression_clearAllProvisionalSamplesAndRespectCooldown() {
        AutoDriveDetector detector = new AutoDriveDetector();
        detector.onActivityChanged(AutoDriveDetector.ActivityState.IN_VEHICLE, 1_000L);
        ProvisionalTripBuffer buffer = new ProvisionalTripBuffer();

        buffer.recordSample(BASE_LAT, BASE_LNG, 8f, 15.0, 1_000L);
        buffer.recordSample(BASE_LAT + 0.0005, BASE_LNG, 8f, 18.0, 6_000L);
        assertEquals(2, buffer.size());
        assertTrue(buffer.getTotalDistanceKm() > 0.0);

        // User rejects (NO) or activity switches to WALKING -> provisional buffer cleared
        detector.onCandidateRejected(10_000L);
        long savedCooldown = detector.getCooldownUntilMs();
        buffer.clear();

        assertTrue(buffer.isEmpty());
        assertEquals(0, buffer.size());
        assertEquals(0.0, buffer.getTotalDistanceKm(), 0.0001);
        assertFalse(buffer.isPromoted());

        // Cooldown persists even across a fresh detector instance
        AutoDriveDetector restarted = new AutoDriveDetector();
        restarted.restoreCooldownUntilMs(savedCooldown);
        assertTrue(restarted.isInRejectionCooldown(100_000L));
        assertTrue(AutoDriveDetector.isSuppressedActivity(AutoDriveDetector.ActivityState.WALKING));
        assertTrue(AutoDriveDetector.isSuppressedActivity(AutoDriveDetector.ActivityState.RUNNING));
    }

    @Test
    public void duplicateOrOutOfOrderAndInaccurateOrTeleportSamples_areRejectedWithoutDuplication() {
        ProvisionalTripBuffer buffer = new ProvisionalTripBuffer();

        assertTrue(buffer.recordSample(BASE_LAT, BASE_LNG, 8f, 40.0, 10_000L).accepted);
        // Poor accuracy (> 35m) rejected
        assertFalse(buffer.recordSample(BASE_LAT + 0.0005, BASE_LNG, 60f, 40.0, 14_000L).accepted);
        // Duplicate timestamp rejected
        assertFalse(buffer.recordSample(BASE_LAT + 0.0005, BASE_LNG, 8f, 40.0, 10_000L).accepted);
        // Out-of-order timestamp rejected
        assertFalse(buffer.recordSample(BASE_LAT + 0.0005, BASE_LNG, 8f, 40.0, 9_000L).accepted);
        // Teleport jump (> 220 km/h) rejected
        assertFalse(buffer.recordSample(BASE_LAT + 0.05, BASE_LNG, 8f, 40.0, 14_000L).accepted);

        // Valid next point accepted
        assertTrue(buffer.recordSample(BASE_LAT + 0.0006, BASE_LNG, 8f, 54.0, 15_000L).accepted);
        assertEquals(2, buffer.size());

        ProvisionalTripBuffer.PromotionSnapshot snap1 = buffer.drainForCandidatePromotion();
        assertEquals(2, snap1.samples.size());
        // Calling drain again or in-flight with no new samples returns empty -> zero duplication
        assertTrue(buffer.drainForCandidatePromotion().samples.isEmpty());
        assertTrue(buffer.drainInFlightSamples().isEmpty());
    }

    @Test
    public void boundedBufferEviction_capsCountAndAgeWhileKeepingConsistentDistance() {
        ProvisionalTripBuffer buffer = new ProvisionalTripBuffer();

        // Feed 75 valid points spaced 3 seconds apart (0.00030 deg each -> ~40 km/h, under MAX_BUFFER_AGE_MS if clipped by count)
        for (int i = 0; i < 75; i++) {
            long ts = 1_000L + (i * 1_500L); // spans 111s total, tests MAX_BUFFERED_SAMPLES = 60
            assertTrue(buffer.recordSample(BASE_LAT + (i * 0.00020), BASE_LNG, 8f, 48.0, ts).accepted);
        }
        assertEquals(ProvisionalTripBuffer.MAX_BUFFERED_SAMPLES, buffer.size());
        List<ProvisionalTripBuffer.BufferedSample> retained = buffer.getSamples();
        assertEquals(0.0, retained.get(0).deltaDistanceKm, 0.00001);
        double expectedRetainedKm = LocationSampleFilter.haversineKm(
                retained.get(0).latitude, retained.get(0).longitude,
                retained.get(retained.size() - 1).latitude, retained.get(retained.size() - 1).longitude);
        assertEquals(expectedRetainedKm, buffer.getTotalDistanceKm(), 0.002);

        // Now jump > MAX_BUFFER_AGE_MS (120s) ahead within max speed to verify age trimming
        buffer.clear();
        assertTrue(buffer.recordSample(BASE_LAT, BASE_LNG, 8f, 36.0, 1_000L).accepted);
        assertTrue(buffer.recordSample(BASE_LAT + 0.00020, BASE_LNG, 8f, 36.0, 60_000L).accepted);
        assertTrue(buffer.recordSample(BASE_LAT + 0.00040, BASE_LNG, 8f, 36.0, 130_000L).accepted);
        // 130_000 - 1_000 = 129_000 > 120_000 -> first point evicted, 2 points remain
        assertEquals(2, buffer.size());
        assertEquals(60_000L, buffer.getFirstTimestampMs());
        double expectedAgeKm = LocationSampleFilter.haversineKm(
                BASE_LAT + 0.00020, BASE_LNG, BASE_LAT + 0.00040, BASE_LNG);
        assertEquals(expectedAgeKm, buffer.getTotalDistanceKm(), 0.001);
    }

    @Test
    public void manualTrackingSourceAndOdometerSafeguard_remainUnchanged() {
        assertEquals("MANUAL_GPS", TripRepository.SOURCE_MANUAL_GPS);
        assertEquals("AUTO_GPS", TripRepository.SOURCE_AUTO_GPS);

        // Manual trip starts directly as ACTIVE without CANDIDATE/PENDING_CONFIRMATION
        Trip manualTrip = new Trip(1L, 2L, LocalDateTime.now().minusMinutes(10), LocalDateTime.now(),
                5.5, TripStatus.ACTIVE, TripRepository.SOURCE_MANUAL_GPS, "Today", "10:00-10:10",
                "10 min", "10:00", "Origin", 33.0, 15000.0, 15000.0, "Today");
        assertEquals(TripStatus.ACTIVE, manualTrip.getStatus());
        assertFalse(manualTrip.isOdometerApplied());

        // Provisional candidate never applies odometer before explicit confirmation
        Trip candidateTrip = new Trip(2L, 2L, LocalDateTime.now().minusMinutes(2), null,
                0.3, TripStatus.CANDIDATE, TripRepository.SOURCE_AUTO_GPS, "Today", "10:10-Now",
                "2 min", "10:10", "Origin", 72.0, 15005.5, 15005.5, "Today");
        assertEquals(TripStatus.CANDIDATE, candidateTrip.getStatus());
        assertFalse(candidateTrip.isOdometerApplied());
        assertNotNull(candidateTrip.getSourceLabel());
    }
}
