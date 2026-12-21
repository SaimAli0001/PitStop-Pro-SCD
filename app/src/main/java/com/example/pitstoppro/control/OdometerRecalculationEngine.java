package com.example.pitstoppro.control;

import com.example.pitstoppro.exception.ValidationException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure-Java chronological odometer recalculation engine used when deleting recorded trips.
 * Preserves manual odometer corrections as absolute mileage resets at their recorded timestamps
 * and recalculates before/after odometer bounds across remaining accepted trips.
 */
public final class OdometerRecalculationEngine {
    /** Immutable snapshot of a completed trip whose distance was applied to the vehicle odometer. */
    public static final class AppliedTripRecord {
        public final long tripId;
        public final double distanceKm;
        public final long eventTimeMs;
        public final double beforeOdometerKm;
        public final double afterOdometerKm;

        /**
         * Creates an applied trip record snapshot.
         *
         * @param tripId           trip identifier
         * @param distanceKm       applied trip distance in km
         * @param eventTimeMs      timeline timestamp in epoch milliseconds
         * @param beforeOdometerKm previously recorded starting odometer in km
         * @param afterOdometerKm  previously recorded ending odometer in km
         */
        public AppliedTripRecord(long tripId, double distanceKm, long eventTimeMs,
                                 double beforeOdometerKm, double afterOdometerKm) {
            this.tripId = tripId;
            this.distanceKm = distanceKm;
            this.eventTimeMs = eventTimeMs;
            this.beforeOdometerKm = beforeOdometerKm;
            this.afterOdometerKm = afterOdometerKm;
        }
    }

    /** Immutable snapshot of a manual odometer adjustment used when replaying timeline events. */
    public static final class AdjustmentRecord {
        public final long adjustmentId;
        public final double newOdometerKm;
        public final String reason;
        public final long recordedAtMs;

        /**
         * Creates a manual odometer adjustment snapshot.
         *
         * @param adjustmentId  adjustment record identifier
         * @param newOdometerKm explicit odometer value set by the adjustment in km
         * @param reason        recorded reason description
         * @param recordedAtMs  adjustment timestamp in epoch milliseconds
         */
        public AdjustmentRecord(long adjustmentId, double newOdometerKm, String reason, long recordedAtMs) {
            this.adjustmentId = adjustmentId;
            this.newOdometerKm = newOdometerKm;
            this.reason = reason;
            this.recordedAtMs = recordedAtMs;
        }
    }

    /** Recomputed {@code before}/{@code after} odometer bounds for a single affected trip. */
    public static final class UpdatedTripBounds {
        public final long tripId;
        public final double beforeOdometerKm;
        public final double afterOdometerKm;

        /**
         * Creates updated before/after odometer bounds for a trip.
         *
         * @param tripId           trip identifier
         * @param beforeOdometerKm recomputed odometer reading before the trip in km
         * @param afterOdometerKm  recomputed odometer reading after the trip in km
         */
        public UpdatedTripBounds(long tripId, double beforeOdometerKm, double afterOdometerKm) {
            this.tripId = tripId;
            this.beforeOdometerKm = beforeOdometerKm;
            this.afterOdometerKm = afterOdometerKm;
        }
    }

    /** Result of odometer timeline recalculation containing the new baseline and changed trip bounds. */
    public static final class RecalculationResult {
        public final boolean safe;
        public final double newCurrentOdometerKm;
        public final List<UpdatedTripBounds> updatedTrips;
        public final String errorMessage;

        private RecalculationResult(boolean safe, double newCurrentOdometerKm,
                                    List<UpdatedTripBounds> updatedTrips, String errorMessage) {
            this.safe = safe;
            this.newCurrentOdometerKm = newCurrentOdometerKm;
            this.updatedTrips = Collections.unmodifiableList(updatedTrips);
            this.errorMessage = errorMessage;
        }

        /**
         * Creates a successful recalculation result.
         *
         * @param newOdo recomputed current vehicle odometer in km
         * @param trips  trips whose odometer bounds changed by more than 0.001 km
         * @return safe {@link RecalculationResult}
         */
        public static RecalculationResult success(double newOdo, List<UpdatedTripBounds> trips) {
            return new RecalculationResult(true, newOdo, trips, null);
        }

        /**
         * Creates an unsafe recalculation result carrying the validation failure reason.
         *
         * @param reason explanation of why recalculation failed
         * @return unsafe {@link RecalculationResult}
         */
        public static RecalculationResult unsafe(String reason) {
            return new RecalculationResult(false, 0.0, Collections.emptyList(), reason);
        }
    }

    private static final class TimelineEvent implements Comparable<TimelineEvent> {
        final long timeMs;
        final int kindOrder; // 0 = trip, 1 = manual adjustment (manual correction stays authoritative on ties)
        final long rowId;
        final AppliedTripRecord trip;
        final AdjustmentRecord adjustment;

        TimelineEvent(AppliedTripRecord trip) {
            this.timeMs = trip.eventTimeMs;
            this.kindOrder = 0;
            this.rowId = trip.tripId;
            this.trip = trip;
            this.adjustment = null;
        }

        TimelineEvent(AdjustmentRecord adj) {
            this.timeMs = adj.recordedAtMs;
            this.kindOrder = 1;
            this.rowId = adj.adjustmentId;
            this.trip = null;
            this.adjustment = adj;
        }

        @Override
        public int compareTo(TimelineEvent o) {
            int cmp = Long.compare(this.timeMs, o.timeMs);
            if (cmp != 0) return cmp;
            cmp = Integer.compare(this.kindOrder, o.kindOrder);
            if (cmp != 0) return cmp;
            return Long.compare(this.rowId, o.rowId);
        }
    }

    private OdometerRecalculationEngine() {}

    /**
     * Checks whether an adjustment reason represents an automated trip-distance correction
     * that should be ignored during chronological baseline replay.
     *
     * @param reason recorded adjustment reason string
     * @return {@code true} if the reason starts with {@code "Trip #"} and ends with {@code "distance correction"}
     */
    public static boolean isTripDistanceCorrectionAdjustment(String reason) {
        return reason != null && reason.startsWith("Trip #") && reason.endsWith("distance correction");
    }

    /**
     * Chronologically recalculates odometer bounds across remaining trips and manual adjustments.
     *
     * <p><strong>Contract:</strong></p>
     * <ul>
     *   <li><strong>Preconditions:</strong> {@code startingOdometerKm} is finite and &ge; 0;
     *       every non-null trip distance and non-trip adjustment odometer is finite and &ge; 0.</li>
     *   <li><strong>Postconditions:</strong> Result is {@code safe == true}, {@code newCurrentOdometerKm}
     *       is finite and &ge; 0, and {@code updatedTrips} contains only rows whose bounds changed by &gt; 0.001 km.</li>
     *   <li><strong>Invariants:</strong> On identical timestamps, trips are applied before manual adjustments
     *       so explicit user corrections remain authoritative.</li>
     * </ul>
     *
     * @throws ValidationException if starting odometer, any trip distance, or any adjustment reading is invalid.
     */
    public static RecalculationResult recalculateOrThrow(double startingOdometerKm,
                                                           List<AppliedTripRecord> remainingAppliedTrips,
                                                           List<AdjustmentRecord> adjustments) {
        if (!Double.isFinite(startingOdometerKm) || startingOdometerKm < 0.0) {
            throw new ValidationException("startingOdometerKm", "Vehicle starting odometer baseline is invalid.");
        }

        List<TimelineEvent> timeline = new ArrayList<>();
        if (remainingAppliedTrips != null) {
            for (AppliedTripRecord t : remainingAppliedTrips) {
                if (t == null) continue;
                if (!Double.isFinite(t.distanceKm) || t.distanceKm < 0.0) {
                    throw new ValidationException("distanceKm", "Trip #" + t.tripId + " has invalid distance.");
                }
                timeline.add(new TimelineEvent(t));
            }
        }
        if (adjustments != null) {
            for (AdjustmentRecord adj : adjustments) {
                if (adj == null || isTripDistanceCorrectionAdjustment(adj.reason)) {
                    continue;
                }
                if (!Double.isFinite(adj.newOdometerKm) || adj.newOdometerKm < 0.0) {
                    throw new ValidationException("newOdometerKm",
                            "Manual odometer adjustment #" + adj.adjustmentId + " is invalid.");
                }
                timeline.add(new TimelineEvent(adj));
            }
        }

        Collections.sort(timeline);

        double runningOdo = startingOdometerKm;
        List<UpdatedTripBounds> updates = new ArrayList<>();
        for (TimelineEvent ev : timeline) {
            if (ev.trip != null) {
                double before = runningOdo;
                double after = before + ev.trip.distanceKm;
                runningOdo = after;
                if (Math.abs(before - ev.trip.beforeOdometerKm) > 0.001
                        || Math.abs(after - ev.trip.afterOdometerKm) > 0.001) {
                    updates.add(new UpdatedTripBounds(ev.trip.tripId, before, after));
                }
            } else if (ev.adjustment != null) {
                runningOdo = ev.adjustment.newOdometerKm;
            }
        }

        if (!Double.isFinite(runningOdo) || runningOdo < 0.0) {
            throw new ValidationException("newCurrentOdometerKm", "Recalculated odometer value is invalid.");
        }
        return RecalculationResult.success(runningOdo, updates);
    }

    /**
     * Chronologically recalculates odometer bounds without throwing, returning an unsafe result
     * if validation fails in {@link #recalculateOrThrow(double, List, List)}.
     *
     * @param startingOdometerKm    vehicle baseline odometer reading in km
     * @param remainingAppliedTrips trips remaining after deletion
     * @param adjustments           recorded manual odometer adjustments
     * @return recalculation result indicating safety, updated current odometer, and modified trip bounds
     */
    public static RecalculationResult recalculate(double startingOdometerKm,
                                                    List<AppliedTripRecord> remainingAppliedTrips,
                                                    List<AdjustmentRecord> adjustments) {
        try {
            return recalculateOrThrow(startingOdometerKm, remainingAppliedTrips, adjustments);
        } catch (ValidationException ex) {
            return RecalculationResult.unsafe(ex.getMessage());
        }
    }
}
