package com.example.pitstoppro.control;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure-Java chronological odometer recalculation engine used when deleting recorded trips.
 * Preserves manual odometer corrections as absolute mileage resets at their recorded timestamps
 * and recalculates before/after odometer bounds across remaining accepted trips.
 */
public final class OdometerRecalculationEngine {
    public static final class AppliedTripRecord {
        public final long tripId;
        public final double distanceKm;
        public final long eventTimeMs;
        public final double beforeOdometerKm;
        public final double afterOdometerKm;

        public AppliedTripRecord(long tripId, double distanceKm, long eventTimeMs,
                                 double beforeOdometerKm, double afterOdometerKm) {
            this.tripId = tripId;
            this.distanceKm = distanceKm;
            this.eventTimeMs = eventTimeMs;
            this.beforeOdometerKm = beforeOdometerKm;
            this.afterOdometerKm = afterOdometerKm;
        }
    }

    public static final class AdjustmentRecord {
        public final long adjustmentId;
        public final double newOdometerKm;
        public final String reason;
        public final long recordedAtMs;

        public AdjustmentRecord(long adjustmentId, double newOdometerKm, String reason, long recordedAtMs) {
            this.adjustmentId = adjustmentId;
            this.newOdometerKm = newOdometerKm;
            this.reason = reason;
            this.recordedAtMs = recordedAtMs;
        }
    }

    public static final class UpdatedTripBounds {
        public final long tripId;
        public final double beforeOdometerKm;
        public final double afterOdometerKm;

        public UpdatedTripBounds(long tripId, double beforeOdometerKm, double afterOdometerKm) {
            this.tripId = tripId;
            this.beforeOdometerKm = beforeOdometerKm;
            this.afterOdometerKm = afterOdometerKm;
        }
    }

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

        public static RecalculationResult success(double newOdo, List<UpdatedTripBounds> trips) {
            return new RecalculationResult(true, newOdo, trips, null);
        }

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

    public static boolean isTripDistanceCorrectionAdjustment(String reason) {
        return reason != null && reason.startsWith("Trip #") && reason.endsWith("distance correction");
    }

    public static RecalculationResult recalculate(double startingOdometerKm,
                                                    List<AppliedTripRecord> remainingAppliedTrips,
                                                    List<AdjustmentRecord> adjustments) {
        if (!Double.isFinite(startingOdometerKm) || startingOdometerKm < 0.0) {
            return RecalculationResult.unsafe("Vehicle starting odometer baseline is invalid.");
        }

        List<TimelineEvent> timeline = new ArrayList<>();
        if (remainingAppliedTrips != null) {
            for (AppliedTripRecord t : remainingAppliedTrips) {
                if (t == null) continue;
                if (!Double.isFinite(t.distanceKm) || t.distanceKm < 0.0) {
                    return RecalculationResult.unsafe("Trip #" + t.tripId + " has invalid distance.");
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
                    return RecalculationResult.unsafe("Manual odometer adjustment #" + adj.adjustmentId + " is invalid.");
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

        return RecalculationResult.success(runningOdo, updates);
    }
}
