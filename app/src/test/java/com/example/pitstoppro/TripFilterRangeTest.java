package com.example.pitstoppro;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.pitstoppro.data.database.PitStopTypeConverters;
import com.example.pitstoppro.data.repository.TripRepository;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Pure-JVM unit tests for {@link TripRepository#resolveFilterRangeMillis(String, LocalDateTime)}.
 */
public class TripFilterRangeTest {
    private static final LocalDateTime FIXED_NOW = LocalDateTime.of(2026, 11, 20, 14, 35, 22);
    private static final long FIXED_END_MS = PitStopTypeConverters.fromLocalDateTime(FIXED_NOW);

    @Test
    public void today_returnsStartOfDayThroughReferenceNow() {
        long[] range = TripRepository.resolveFilterRangeMillis("Today", FIXED_NOW);
        assertRange(range, FIXED_NOW.toLocalDate().atStartOfDay(), FIXED_END_MS);
    }

    @Test
    public void last3Days_returnsExactInclusiveBounds() {
        long[] range = TripRepository.resolveFilterRangeMillis("Last 3 Days", FIXED_NOW);
        assertRange(range, LocalDate.of(2026, 11, 17).atStartOfDay(), FIXED_END_MS);
    }

    @Test
    public void thisWeekAndLast7Days_returnIdenticalBounds() {
        long[] thisWeek = TripRepository.resolveFilterRangeMillis("This Week", FIXED_NOW);
        long[] last7Days = TripRepository.resolveFilterRangeMillis("Last 7 Days", FIXED_NOW);
        LocalDateTime expectedStart = LocalDate.of(2026, 11, 13).atStartOfDay();

        assertRange(thisWeek, expectedStart, FIXED_END_MS);
        assertRange(last7Days, expectedStart, FIXED_END_MS);
        assertArrayEquals(thisWeek, last7Days);
    }

    @Test
    public void thisMonth_returnsFirstDayOfMonthThroughReferenceNow() {
        long[] range = TripRepository.resolveFilterRangeMillis("This Month", FIXED_NOW);
        assertRange(range, LocalDate.of(2026, 11, 1).atStartOfDay(), FIXED_END_MS);
    }

    @Test
    public void last30Days_returnsExactInclusiveBounds() {
        long[] range = TripRepository.resolveFilterRangeMillis("Last 30 Days", FIXED_NOW);
        assertRange(range, LocalDate.of(2026, 10, 21).atStartOfDay(), FIXED_END_MS);
    }

    @Test
    public void last90Days_returnsExactInclusiveBounds() {
        long[] range = TripRepository.resolveFilterRangeMillis("Last 90 Days", FIXED_NOW);
        assertRange(range, LocalDate.of(2026, 8, 22).atStartOfDay(), FIXED_END_MS);
    }

    @Test
    public void presetsAndCustom_ignoreCaseAndTrimWhitespace() {
        long[] today = TripRepository.resolveFilterRangeMillis("  today  ", FIXED_NOW);
        assertRange(today, FIXED_NOW.toLocalDate().atStartOfDay(), FIXED_END_MS);

        long[] last7 = TripRepository.resolveFilterRangeMillis("lAsT 7 dAyS", FIXED_NOW);
        assertRange(last7, LocalDate.of(2026, 11, 13).atStartOfDay(), FIXED_END_MS);

        long[] custom = TripRepository.resolveFilterRangeMillis(
                "  CUSTOM: 2026-11-01 .. 2026-11-05  ", FIXED_NOW);
        long expectedStart = PitStopTypeConverters.fromLocalDateTime(LocalDate.of(2026, 11, 1).atStartOfDay());
        long expectedEnd = PitStopTypeConverters.fromLocalDateTime(LocalDate.of(2026, 11, 6).atStartOfDay()) - 1L;
        assertRangeEquals(custom, expectedStart, expectedEnd);
    }

    @Test
    public void customRange_multiDayAndSingleDayAreInclusiveToLastMillisecond() {
        long[] multiDay = TripRepository.resolveFilterRangeMillis(
                "Custom: 2026-11-01..2026-11-05", FIXED_NOW);
        long multiStart = PitStopTypeConverters.fromLocalDateTime(LocalDate.of(2026, 11, 1).atStartOfDay());
        long multiEnd = PitStopTypeConverters.fromLocalDateTime(LocalDate.of(2026, 11, 6).atStartOfDay()) - 1L;
        assertRangeEquals(multiDay, multiStart, multiEnd);

        long[] singleDay = TripRepository.resolveFilterRangeMillis(
                "Custom: 2026-11-10..2026-11-10", FIXED_NOW);
        long dayStart = PitStopTypeConverters.fromLocalDateTime(LocalDate.of(2026, 11, 10).atStartOfDay());
        long dayEnd = PitStopTypeConverters.fromLocalDateTime(LocalDate.of(2026, 11, 11).atStartOfDay()) - 1L;
        assertRangeEquals(singleDay, dayStart, dayEnd);
        assertEquals(86_400_000L - 1L, singleDay[1] - singleDay[0]);
    }

    @Test
    public void customRange_reversedBoundsAreSwappedToMatchForwardRange() {
        long[] forward = TripRepository.resolveFilterRangeMillis(
                "Custom: 2026-11-01..2026-11-15", FIXED_NOW);
        long[] reversed = TripRepository.resolveFilterRangeMillis(
                "Custom: 2026-11-15..2026-11-01", FIXED_NOW);

        assertNotNull(forward);
        assertNotNull(reversed);
        assertArrayEquals(forward, reversed);
    }

    @Test
    public void customRange_malformedInputsReturnNullWithoutThrowing() {
        String[] malformedSpecs = {
                "Custom: 2026-13-01..2026-13-05",
                "Custom: not-a-date..2026-11-05",
                "Custom: 2026-11-01",
                "Custom:",
                "Custom:   ",
                "Custom: 2026-11-01..2026-11-05..2026-11-10",
                "Custom: ..2026-11-05"
        };
        for (String spec : malformedSpecs) {
            assertNull("Expected null for malformed range: " + spec,
                    TripRepository.resolveFilterRangeMillis(spec, FIXED_NOW));
        }
    }

    @Test
    public void nullBlankAllAndUnknownFilters_returnNull() {
        String[] unfiltered = {
                null,
                "",
                "   ",
                "All",
                "  aLl  ",
                "Last 14 Days",
                "Unknown Preset"
        };
        for (String filter : unfiltered) {
            assertNull("Expected null for filter: " + filter,
                    TripRepository.resolveFilterRangeMillis(filter, FIXED_NOW));
        }
    }

    @Test
    public void nullReferenceNow_defaultsToCurrentSystemTime() {
        long beforeMs = PitStopTypeConverters.fromLocalDateTime(LocalDateTime.now()) - 1000L;
        long[] range = TripRepository.resolveFilterRangeMillis("Today", null);
        long afterMs = PitStopTypeConverters.fromLocalDateTime(LocalDateTime.now()) + 1000L;

        assertNotNull(range);
        assertEquals(2, range.length);
        assertTrue("startMs should not exceed endMs", range[0] <= range[1]);
        assertTrue("endMs should be bounded by call time window",
                range[1] >= beforeMs && range[1] <= afterMs);
    }

    private static void assertRange(long[] range, LocalDateTime expectedStart, long expectedEndMs) {
        long expectedStartMs = PitStopTypeConverters.fromLocalDateTime(expectedStart);
        assertRangeEquals(range, expectedStartMs, expectedEndMs);
    }

    private static void assertRangeEquals(long[] range, long expectedStartMs, long expectedEndMs) {
        assertNotNull(range);
        assertEquals(2, range.length);
        assertEquals(expectedStartMs, range[0]);
        assertEquals(expectedEndMs, range[1]);
    }
}
