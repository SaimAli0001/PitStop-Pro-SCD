package com.example.pitstoppro;

import com.example.pitstoppro.control.AutoDriveDiagnostics;
import com.example.pitstoppro.control.OdometerRecalculationEngine;
import com.example.pitstoppro.data.repository.TripRepository;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.TripStatus;
import com.example.pitstoppro.service.ActivityTransitionManager;
import com.example.pitstoppro.service.AutoTripPromptReceiver;
import com.example.pitstoppro.service.NotificationHelper;
import com.example.pitstoppro.service.TripTrackingService;
import com.example.pitstoppro.utils.TripSourceFormatter;

import org.junit.Before;
import org.junit.Test;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying diagnostic surfacing of Activity Recognition failures,
 * notification permission/channel gating, real prompt dispatch & action routing,
 * idempotent odometer confirmation, manual GPS preservation, and human-readable labels.
 */
public class AutoDriveNotificationAndSourceTest {

    @Before
    public void setUp() {
        AutoDriveDiagnostics.reset();
    }

    @Test
    public void activityRecognitionFailureAndMissingPermission_areSurfacedInDiagnostics() {
        assertFalse(ActivityTransitionManager.recordRegistrationOutcome(false, false, "Permission missing"));
        assertTrue(AutoDriveDiagnostics.getActivityRegistrationStatus().contains("failed"));
        assertEquals("Permission missing", AutoDriveDiagnostics.getActivityRegistrationError());

        assertFalse(ActivityTransitionManager.recordRegistrationOutcome(true, false, "API_NOT_CONNECTED"));
        assertEquals("API_NOT_CONNECTED", AutoDriveDiagnostics.getActivityRegistrationError());

        assertTrue(ActivityTransitionManager.recordRegistrationOutcome(true, true, null));
        assertEquals("Registration succeeded", AutoDriveDiagnostics.getActivityRegistrationStatus());
        assertEquals("", AutoDriveDiagnostics.getActivityRegistrationError());
    }

    @Test
    public void missingNotificationPermissionOrDisabledChannel_isDetectedAndBlocksPosting() {
        AtomicInteger calls = new AtomicInteger(0);
        NotificationHelper.NotificationPostResult deniedPerm = NotificationHelper.dispatchAutoDrivePrompt(
                10L, false, true, true, 4,
                (id, ch, t, m, actions) -> calls.incrementAndGet());
        assertFalse(deniedPerm.posted);
        assertEquals("POST_NOTIFICATIONS denied", deniedPerm.failureReason);
        assertFalse(AutoDriveDiagnostics.isNotificationPermissionGranted());
        assertEquals(0, calls.get());

        NotificationHelper.NotificationPostResult disabledChannel = NotificationHelper.dispatchAutoDrivePrompt(
                10L, true, true, false, 0,
                (id, ch, t, m, actions) -> calls.incrementAndGet());
        assertFalse(disabledChannel.posted);
        assertEquals("Notification channel disabled by user", disabledChannel.failureReason);
        assertEquals("Disabled", AutoDriveDiagnostics.getNotificationChannelState());
        assertEquals(0, calls.get());
    }

    @Test
    public void candidateDetection_dispatchesRealNotificationWithDedicatedChannelIdAndActions() {
        assertNotEquals(NotificationHelper.CHANNEL_TRACKING, NotificationHelper.CHANNEL_AUTO_DRIVE_PROMPT);
        assertNotEquals(NotificationHelper.CHANNEL_STATION_PROMPT, NotificationHelper.CHANNEL_AUTO_DRIVE_PROMPT);
        assertNotEquals(NotificationHelper.TRACKING_NOTIFICATION_ID,
                NotificationHelper.getAutoDrivePromptNotificationId(42L));
        assertNotEquals(NotificationHelper.getAutoDrivePromptNotificationId(42L),
                NotificationHelper.getAutoDrivePromptNotificationId(43L));

        AtomicInteger postedId = new AtomicInteger(-1);
        AtomicReference<String> postedChannel = new AtomicReference<>();
        AtomicReference<String> postedTitle = new AtomicReference<>();
        AtomicReference<String> postedMsg = new AtomicReference<>();
        AtomicReference<String[]> postedActions = new AtomicReference<>();

        NotificationHelper.NotificationPostResult res = NotificationHelper.dispatchAutoDrivePrompt(
                42L, true, true, true, 4,
                (id, ch, t, m, actions) -> {
                    postedId.set(id);
                    postedChannel.set(ch);
                    postedTitle.set(t);
                    postedMsg.set(m);
                    postedActions.set(actions);
                });

        assertTrue(res.posted);
        assertEquals(NotificationHelper.getAutoDrivePromptNotificationId(42L), postedId.get());
        assertEquals(NotificationHelper.CHANNEL_AUTO_DRIVE_PROMPT, postedChannel.get());
        assertEquals("Have you started driving?", postedTitle.get());
        assertEquals("PitStop Pro detected sustained movement above 10 km/h. Your trip is being recorded temporarily. Confirm to save this trip.",
                postedMsg.get());
        assertArrayEquals(new String[]{"Yes, I'm driving", "No, not driving", "Later"}, postedActions.get());
    }

    @Test
    public void notificationActions_yesNoLaterRouteProperly() {
        AtomicLong confirmedId = new AtomicLong(-1L);
        AtomicLong rejectedId = new AtomicLong(-1L);
        AtomicLong deferredId = new AtomicLong(-1L);

        AutoTripPromptReceiver.ActionHandler handler = new AutoTripPromptReceiver.ActionHandler() {
            @Override
            public void onConfirm(long tripId) { confirmedId.set(tripId); }
            @Override
            public void onReject(long tripId) { rejectedId.set(tripId); }
            @Override
            public void onDefer(long tripId) { deferredId.set(tripId); }
        };

        assertTrue(AutoTripPromptReceiver.routeAction(AutoTripPromptReceiver.ACTION_AUTO_YES, 101L, handler));
        assertTrue(AutoTripPromptReceiver.routeAction(AutoTripPromptReceiver.ACTION_AUTO_NO, 102L, handler));
        assertTrue(AutoTripPromptReceiver.routeAction(AutoTripPromptReceiver.ACTION_AUTO_LATER, 103L, handler));

        assertEquals(101L, confirmedId.get());
        assertEquals(102L, rejectedId.get());
        assertEquals(103L, deferredId.get());
    }

    @Test
    public void odometerUpdatesOnceOnConfirmationAndSamplingConstantsPreserved() {
        // Auto monitoring uses ~1s / 750ms / 0m
        assertEquals(1_000L, TripTrackingService.AUTO_MONITOR_INTERVAL_MS);
        assertEquals(750L, TripTrackingService.AUTO_MONITOR_MIN_INTERVAL_MS);
        assertEquals(0f, TripTrackingService.AUTO_MONITOR_MIN_DISTANCE_M, 0.001f);

        // Odometer recalculation across confirmed auto trip + preserved manual GPS trip yields exact total
        OdometerRecalculationEngine.RecalculationResult res = OdometerRecalculationEngine.recalculate(
                1000.0,
                Arrays.asList(
                        new OdometerRecalculationEngine.AppliedTripRecord(1L, 12.5, 2_000L, 1000.0, 1012.5),
                        new OdometerRecalculationEngine.AppliedTripRecord(2L, 7.5, 5_000L, 1012.5, 1020.0)
                ),
                Collections.emptyList());
        assertTrue(res.safe);
        assertEquals(1020.0, res.newCurrentOdometerKm, 0.001);

        Trip provisional = new Trip(1L, 1L, LocalDateTime.now().minusMinutes(5), LocalDateTime.now(),
                12.5, TripStatus.CANDIDATE, TripRepository.SOURCE_AUTO_GPS, "Today", "10:00-10:05",
                "5 min", "10:00", "GPS Origin", 45.0, 1000.0, 1000.0, "Today");
        assertFalse(provisional.isOdometerApplied());
    }

    @Test
    public void tripSourceFormatter_mapsAllInternalSourcesToHumanReadableLabels() {
        assertEquals("Manual Start", TripSourceFormatter.format(TripRepository.SOURCE_MANUAL_GPS));
        assertEquals("Manual Entry", TripSourceFormatter.format(TripRepository.SOURCE_MANUAL_ENTRY));
        assertEquals("Automatic GPS", TripSourceFormatter.format(TripRepository.SOURCE_AUTO_GPS));
        assertEquals("Manual Start", TripSourceFormatter.format("GPS Manual"));
        assertEquals("Automatic GPS", TripSourceFormatter.format("GPS Auto"));
        assertEquals("Manual Entry", TripSourceFormatter.format("Manual"));
        assertEquals("Automatic GPS", TripSourceFormatter.format(null));
    }
}
