package com.example.pitstoppro;

import com.example.pitstoppro.control.StationCachePolicy;
import com.example.pitstoppro.control.StationDwellDetector;
import com.example.pitstoppro.service.LocalStationDatasetProvider;
import com.example.pitstoppro.service.NotificationHelper;
import com.example.pitstoppro.service.StationLookupProvider;
import com.example.pitstoppro.service.StationPromptActionReceiver;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests covering real-time 5-second petrol station dwell state transitions, pass-by & jump
 * rejection, Places Nearby Search caching policy, notification actions, and cooldown/snooze rules.
 */
public class PetrolStationDetectionTest {

    private static final double STATION_LAT = 33.7215;
    private static final double STATION_LNG = 73.0561; // PSO F-7 Markaz

    @Test
    public void passingStationAndSlowApproachWithoutStop_doNotTriggerPrompt() {
        LocalStationDatasetProvider provider = new LocalStationDatasetProvider();
        StationDwellDetector detector = new StationDwellDetector();
        long t0 = 1_000_000L;

        // Driving past at normal road speed (40 km/h) -> IDLE
        StationDwellDetector.EvaluationResult pass = detector.evaluateFix(
                STATION_LAT, STATION_LNG, 40.0, 8f, t0, provider);
        assertEquals(StationDwellDetector.WatchState.IDLE, pass.state);
        assertNull(pass.triggeredStation);

        // Approaching slowly at 6 km/h (<= 7.0 km/h) -> APPROACHING, not yet stopped -> no prompt
        StationDwellDetector.EvaluationResult approach = detector.evaluateFix(
                STATION_LAT, STATION_LNG, 6.0, 8f, t0 + 2_000L, provider);
        assertEquals(StationDwellDetector.WatchState.APPROACHING, approach.state);
        assertNull(approach.triggeredStation);
        assertTrue(detector.isStationWatchActive());
    }

    @Test
    public void genuineFiveSecondStopWithThreeValidSamples_triggersAndSuppressesDuplicates() {
        LocalStationDatasetProvider provider = new LocalStationDatasetProvider();
        StationDwellDetector detector = new StationDwellDetector();
        long t0 = 2_000_000L;

        // Approach then stop
        detector.evaluateFix(STATION_LAT, STATION_LNG, 5.5, 8f, t0, provider);

        // Sample 1 at <= 2.5 km/h
        StationDwellDetector.EvaluationResult r1 = detector.evaluateFix(
                STATION_LAT, STATION_LNG, 1.5, 8f, t0 + 2_000L, provider);
        assertEquals(StationDwellDetector.WatchState.DWELLING, r1.state);
        assertNull(r1.triggeredStation);

        // Sample 2 at t0+5s (only 2 stationary samples -> still waits for >= 3)
        StationDwellDetector.EvaluationResult r2 = detector.evaluateFix(
                STATION_LAT, STATION_LNG, 0.5, 8f, t0 + 5_000L, provider);
        assertEquals(StationDwellDetector.WatchState.DWELLING, r2.state);
        assertNull(r2.triggeredStation);

        // Sample 3 spanning >= 5s -> triggers "Petrol station detected"
        StationDwellDetector.EvaluationResult r3 = detector.evaluateFix(
                STATION_LAT, STATION_LNG, 0.0, 8f, t0 + 7_100L, provider);
        assertEquals(StationDwellDetector.WatchState.PROMPTED_COOLDOWN, r3.state);
        assertNotNull(r3.triggeredStation);
        assertEquals("PSO F-7 Markaz", r3.triggeredStation.name);

        // Staying parked at the pump does NOT fire duplicate notifications
        StationDwellDetector.EvaluationResult parked = detector.evaluateFix(
                STATION_LAT, STATION_LNG, 0.0, 8f, t0 + 15_000L, provider);
        assertEquals(StationDwellDetector.WatchState.PROMPTED_COOLDOWN, parked.state);
        assertNull(parked.triggeredStation);
    }

    @Test
    public void departingBeforeFiveSecondsAndPoorAccuracy_discardCandidateWithoutPrompt() {
        LocalStationDatasetProvider provider = new LocalStationDatasetProvider();
        StationDwellDetector detector = new StationDwellDetector();
        long t0 = 3_000_000L;

        // Poor accuracy (50m > 35m) ignored cleanly
        StationDwellDetector.EvaluationResult poor = detector.evaluateFix(
                STATION_LAT, STATION_LNG, 0.0, 50f, t0, provider);
        assertEquals("poor_accuracy", poor.rejectionReason);
        assertNull(poor.triggeredStation);

        // Stop briefly for 3 seconds then leave at 20 km/h
        detector.evaluateFix(STATION_LAT, STATION_LNG, 0.5, 8f, t0 + 1_000L, provider);
        detector.evaluateFix(STATION_LAT, STATION_LNG, 0.5, 8f, t0 + 3_500L, provider);
        StationDwellDetector.EvaluationResult departed = detector.evaluateFix(
                STATION_LAT + 0.0005, STATION_LNG, 20.0, 8f, t0 + 4_500L, provider);
        assertEquals(StationDwellDetector.WatchState.IDLE, departed.state);
        assertNull(departed.triggeredStation);

        // Far outside 75m proximity (> 1 km away) -> IDLE
        StationDwellDetector.EvaluationResult far = detector.evaluateFix(
                STATION_LAT + 0.02, STATION_LNG, 0.0, 8f, t0 + 20_000L, provider);
        assertEquals(StationDwellDetector.WatchState.IDLE, far.state);
        assertNull(far.triggeredStation);
    }

    @Test
    public void stationNotificationFormatAndActions_yesNoLaterRouteWithoutAutoFuelRecord() {
        StationLookupProvider.StationInfo station = new StationLookupProvider.StationInfo(
                "places_gas_123", "Shell F-6", "Shell", STATION_LAT, STATION_LNG, "Islamabad", 18.0);

        AtomicReference<String> titleRef = new AtomicReference<>();
        AtomicReference<String> msgRef = new AtomicReference<>();
        AtomicReference<String[]> actionsRef = new AtomicReference<>();

        NotificationHelper.NotificationPostResult postRes = NotificationHelper.dispatchStationPrompt(
                station, true, true, true, 4,
                (id, ch, title, msg, actions) -> {
                    titleRef.set(title);
                    msgRef.set(msg);
                    actionsRef.set(actions);
                });

        assertTrue(postRes.posted);
        assertEquals(NotificationHelper.CHANNEL_STATION_PROMPT, postRes.channelId);
        assertEquals("Petrol station detected", titleRef.get());
        assertEquals("You have stopped near Shell F-6. Did you refuel?", msgRef.get());
        assertArrayEquals(new String[]{"Yes, refuelled", "No, didn't refuel", "Later"}, actionsRef.get());

        // Action routing for Yes, No, Later
        AtomicBoolean openedForm = new AtomicBoolean(false);
        AtomicLong passedVehicle = new AtomicLong(-1L);
        AtomicInteger declinedCount = new AtomicInteger(0);
        AtomicInteger snoozedCount = new AtomicInteger(0);

        StationPromptActionReceiver.ActionHandler handler = new StationPromptActionReceiver.ActionHandler() {
            @Override
            public void onYesRefuelled(String placeId, String stationName, long vehicleId) {
                openedForm.set("places_gas_123".equals(placeId) && "Shell F-6".equals(stationName));
                passedVehicle.set(vehicleId);
            }

            @Override
            public void onNoDeclined(String placeId) {
                declinedCount.incrementAndGet();
            }

            @Override
            public void onLaterSnoozed(String placeId) {
                snoozedCount.incrementAndGet();
            }
        };

        assertTrue(StationPromptActionReceiver.routeAction(
                StationPromptActionReceiver.ACTION_YES_REFUELLED, "places_gas_123", "Shell F-6", 7L, handler));
        assertTrue(openedForm.get());
        assertEquals(7L, passedVehicle.get());

        assertTrue(StationPromptActionReceiver.routeAction(
                StationPromptActionReceiver.ACTION_NO_DECLINED, "places_gas_123", "Shell F-6", 7L, handler));
        assertEquals(1, declinedCount.get());

        assertTrue(StationPromptActionReceiver.routeAction(
                StationPromptActionReceiver.ACTION_LATER_SNOOZE, "places_gas_123", "Shell F-6", 7L, handler));
        assertEquals(1, snoozedCount.get());
        assertEquals(5L * 60_000L, StationDwellDetector.SNOOZE_MILLIS);
    }

    @Test
    public void stationCachePolicy_throttlesPerSecondCallsAndRefreshesOnMovementOrExpiry() {
        StationCachePolicy policy = new StationCachePolicy();
        long t0 = 10_000_000L;

        assertEquals(3_000.0, StationCachePolicy.DEFAULT_SEARCH_RADIUS_M, 0.1);
        assertEquals(1_000.0, StationCachePolicy.REFRESH_DISTANCE_M, 0.1);
        assertEquals(6L * 60L * 60_000L, StationCachePolicy.CACHE_TTL_MS);
        assertEquals(2L * 60_000L, StationCachePolicy.MIN_QUERY_INTERVAL_MS);

        // First call refreshes
        assertTrue(policy.shouldRefresh(STATION_LAT, STATION_LNG, t0, false));
        policy.markSuccess(STATION_LAT, STATION_LNG, t0);

        // Immediate call 30s later (even moved > 1 km) is blocked by 2-min minimum interval
        assertFalse(policy.shouldRefresh(STATION_LAT + 0.012, STATION_LNG, t0 + 30_000L, true));

        // 3 min later at < 1 km displacement -> reused from cache (not refreshed)
        assertFalse(policy.shouldRefresh(STATION_LAT + 0.002, STATION_LNG, t0 + 180_000L, true));

        // 3 min later after moving > 1 km (~1.3 km north) -> refreshes!
        assertTrue(policy.shouldRefresh(STATION_LAT + 0.012, STATION_LNG, t0 + 180_000L, true));
        policy.markSuccess(STATION_LAT + 0.012, STATION_LNG, t0 + 180_000L);

        // Cache expiry (>= 6 hours) -> refreshes even without displacement
        assertTrue(policy.shouldRefresh(
                STATION_LAT + 0.012, STATION_LNG,
                t0 + 180_000L + StationCachePolicy.CACHE_TTL_MS + 1_000L, true));

        // Failure triggers exponential backoff >= 2 min
        policy.markFailure(t0 + 500_000L);
        assertEquals(1, policy.getConsecutiveFailures());
        assertFalse(policy.shouldRefresh(STATION_LAT, STATION_LNG, t0 + 560_000L, true));
    }
}
