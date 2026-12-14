package com.example.pitstoppro;

import com.example.pitstoppro.control.LocationSampleFilter;
import com.example.pitstoppro.control.StationDwellDetector;
import com.example.pitstoppro.data.database.PitStopTypeConverters;
import com.example.pitstoppro.data.repository.TripRepository;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.TripStatus;
import com.example.pitstoppro.service.LocalStationDatasetProvider;
import com.example.pitstoppro.service.StationLookupProvider;

import org.junit.Test;

import java.time.LocalDateTime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Unit tests for Milestone 5 GPS sample filtering, station dwell detection, and odometer_applied guard. */
public class TripTrackingLogicTest {

    @Test
    public void locationFilter_rejectsLowAccuracyJitterAndTeleportJumps() {
        LocationSampleFilter.Sample start =
                new LocationSampleFilter.Sample(33.7215, 73.0561, 10f, 30.0, 1_000_000L);
        assertTrue(LocationSampleFilter.evaluate(null, start).accepted);

        // Accuracy > 35m rejected
        LocationSampleFilter.Sample lowAcc =
                new LocationSampleFilter.Sample(33.7250, 73.0561, 45f, 30.0, 1_005_000L);
        LocationSampleFilter.FilterResult rAcc = LocationSampleFilter.evaluate(start, lowAcc);
        assertFalse(rAcc.accepted);
        assertEquals("accuracy_too_low", rAcc.rejectionReason);

        // Micro-jitter (< 5m) rejected
        LocationSampleFilter.Sample jitter =
                new LocationSampleFilter.Sample(33.721501, 73.056101, 8f, 0.0, 1_004_000L);
        LocationSampleFilter.FilterResult rJitter = LocationSampleFilter.evaluate(start, jitter);
        assertFalse(rJitter.accepted);
        assertEquals("jitter_below_threshold", rJitter.rejectionReason);

        // Teleport jump (> 220 km/h implied: ~11 km in 5 seconds) rejected
        LocationSampleFilter.Sample teleport =
                new LocationSampleFilter.Sample(33.8215, 73.0561, 8f, 50.0, 1_005_000L);
        LocationSampleFilter.FilterResult rTeleport = LocationSampleFilter.evaluate(start, teleport);
        assertFalse(rTeleport.accepted);
        assertEquals("teleport_jump", rTeleport.rejectionReason);

        // Valid ~1.11 km step in 90 seconds (~44 km/h) accepted
        LocationSampleFilter.Sample validStep =
                new LocationSampleFilter.Sample(33.7315, 73.0561, 12f, 44.0, 1_090_000L);
        LocationSampleFilter.FilterResult rValid = LocationSampleFilter.evaluate(start, validStep);
        assertTrue(rValid.accepted);
        assertTrue(rValid.deltaDistanceKm > 1.0 && rValid.deltaDistanceKm < 1.3);
    }

    @Test
    public void stationDwellDetector_triggersAfter90sAndRespectsCooldownAndSnooze() {
        LocalStationDatasetProvider provider = new LocalStationDatasetProvider();
        StationDwellDetector detector = new StationDwellDetector();

        double lat = 33.7215;
        double lng = 73.0561; // PSO F-7 Markaz in dataset
        long t0 = 10_000_000L;

        // Moving past >= 5 km/h does not trigger
        assertNull(detector.evaluate(lat, lng, 12.0, t0, provider));

        // Stopped at t0 -> dwell starts, not yet 90s
        assertNull(detector.evaluate(lat, lng, 1.0, t0 + 1_000L, provider));
        assertNull(detector.evaluate(lat, lng, 0.0, t0 + 60_000L, provider));

        // Still stopped at t0 + 92s -> triggers!
        StationLookupProvider.StationInfo hit = detector.evaluate(lat, lng, 0.5, t0 + 92_000L, provider);
        assertNotNull(hit);
        assertEquals("PSO F-7 Markaz", hit.name);

        // Immediately afterwards inside 30m cooldown -> suppressed!
        assertNull(detector.evaluate(lat, lng, 0.0, t0 + 190_000L, provider));

        // Snooze behavior check on another station
        detector.snoozeStation("local_isb_shell_blue", t0);
        assertNull(detector.evaluate(33.7112, 73.0638, 0.0, t0 + 100_000L, provider));
    }

    @Test
    public void tripOdometerAppliedFlag_preventsDoubleCountingState() {
        Trip t = new Trip(1L, 1L, LocalDateTime.now().minusMinutes(10), LocalDateTime.now(),
                5.4, TripStatus.COMPLETED, "GPS Auto", "Today", "Today", "10 min", "10:00", "Origin", 32.4, 1000.0, 1005.4, "GPS");
        assertFalse(t.isOdometerApplied());
        t.setOdometerApplied(true);
        assertTrue(t.isOdometerApplied());
    }

    @Test
    public void resolveFilterRangeMillis_handlesPresetsAndCustomRanges() {
        LocalDateTime ref = LocalDateTime.of(2026, 12, 6, 15, 30);

        long[] last3 = TripRepository.resolveFilterRangeMillis("Last 3 Days", ref);
        assertNotNull(last3);
        assertEquals(
                PitStopTypeConverters.fromLocalDateTime(LocalDateTime.of(2026, 12, 3, 0, 0)).longValue(),
                last3[0]
        );
        assertEquals(PitStopTypeConverters.fromLocalDateTime(ref).longValue(), last3[1]);

        long[] last30 = TripRepository.resolveFilterRangeMillis("Last 30 Days", ref);
        assertNotNull(last30);
        assertEquals(
                PitStopTypeConverters.fromLocalDateTime(LocalDateTime.of(2026, 11, 6, 0, 0)).longValue(),
                last30[0]
        );

        long[] custom = TripRepository.resolveFilterRangeMillis("Custom: 2026-11-15..2026-11-01", ref);
        assertNotNull(custom);
        assertEquals(
                PitStopTypeConverters.fromLocalDateTime(LocalDateTime.of(2026, 11, 1, 0, 0)).longValue(),
                custom[0]
        );
        assertEquals(
                PitStopTypeConverters.fromLocalDateTime(LocalDateTime.of(2026, 11, 16, 0, 0)).longValue() - 1L,
                custom[1]
        );
        assertNull(TripRepository.resolveFilterRangeMillis("All", ref));
    }
}
