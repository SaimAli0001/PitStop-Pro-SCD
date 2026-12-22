package com.example.pitstoppro.control;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Bounded, pure-Java provisional GPS sample buffer used while automatic driving detection
 * validates sustained vehicle movement. Captures valid samples immediately from the start
 * of suspected IN_VEHICLE movement so zero initial trip distance is lost during validation.
 */
public final class ProvisionalTripBuffer {
    public static final int MAX_BUFFERED_SAMPLES = 60;
    public static final long MAX_BUFFER_AGE_MS = 120_000L;

    /** Immutable GPS sample retained in the provisional buffer along with its accepted delta distance. */
    public static final class BufferedSample {
        public final double latitude;
        public final double longitude;
        public final double speedKmh;
        public final float accuracyMeters;
        public final long timestampMs;
        public final double deltaDistanceKm;

        /**
         * Creates a buffered GPS sample.
         *
         * @param latitude        latitude in decimal degrees
         * @param longitude       longitude in decimal degrees
         * @param speedKmh        measured speed in km/h
         * @param accuracyMeters  horizontal accuracy radius in meters
         * @param timestampMs     sample timestamp in epoch milliseconds
         * @param deltaDistanceKm accepted incremental distance from the previous sample in km
         */
        public BufferedSample(double latitude, double longitude, double speedKmh,
                              float accuracyMeters, long timestampMs, double deltaDistanceKm) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.speedKmh = speedKmh;
            this.accuracyMeters = accuracyMeters;
            this.timestampMs = timestampMs;
            this.deltaDistanceKm = deltaDistanceKm;
        }

        /**
         * Converts this buffered entry back to a {@link LocationSampleFilter.Sample}.
         *
         * @return equivalent filter sample
         */
        public LocationSampleFilter.Sample toFilterSample() {
            return new LocationSampleFilter.Sample(latitude, longitude, accuracyMeters, speedKmh, timestampMs);
        }
    }

    /** Immutable snapshot drained from the buffer when promoting suspected movement to a candidate trip. */
    public static final class PromotionSnapshot {
        public final List<BufferedSample> samples;
        public final double totalDistanceKm;
        public final long startedAtMs;
        public final double speedSumKmh;
        public final int speedSampleCount;
        public final LocationSampleFilter.Sample lastAcceptedSample;

        /**
         * Creates a promotion snapshot of buffered samples transferred into a candidate trip.
         *
         * @param samples            unmodifiable copy of transferred samples
         * @param totalDistanceKm    total incremental distance across {@code samples} in km
         * @param startedAtMs        timestamp of the first transferred sample, or {@code -1} if empty
         * @param speedSumKmh        sum of speeds across {@code samples} in km/h
         * @param speedSampleCount   number of samples included in {@code speedSumKmh}
         * @param lastAcceptedSample last accepted sample for continuous filtering after promotion
         */
        public PromotionSnapshot(List<BufferedSample> samples, double totalDistanceKm,
                                 long startedAtMs, double speedSumKmh, int speedSampleCount,
                                 LocationSampleFilter.Sample lastAcceptedSample) {
            this.samples = Collections.unmodifiableList(new ArrayList<>(samples));
            this.totalDistanceKm = totalDistanceKm;
            this.startedAtMs = startedAtMs;
            this.speedSumKmh = speedSumKmh;
            this.speedSampleCount = speedSampleCount;
            this.lastAcceptedSample = lastAcceptedSample;
        }
    }

    private final List<BufferedSample> samples = new ArrayList<>();
    private LocationSampleFilter.Sample lastAcceptedSample = null;
    private long lastAcceptedTimestampMs = -1L;
    private long lastTransferredTimestampMs = -1L;
    private double totalDistanceKm = 0.0;
    private boolean promoted = false;

    /**
     * Evaluates and buffers a GPS sample if it is strictly newer than the last accepted timestamp
     * and passes {@link LocationSampleFilter}. Trims old entries while unpromoted.
     *
     * @param lat         latitude in decimal degrees
     * @param lng         longitude in decimal degrees
     * @param accuracyM   horizontal accuracy radius in meters
     * @param speedKmh    reported speed in km/h
     * @param timestampMs sample timestamp in epoch milliseconds
     * @return filter decision indicating acceptance and delta distance or rejection reason
     */
    public synchronized LocationSampleFilter.FilterResult recordSample(
            double lat, double lng, float accuracyM, double speedKmh, long timestampMs) {
        if (lastAcceptedTimestampMs > 0 && timestampMs <= lastAcceptedTimestampMs) {
            return LocationSampleFilter.FilterResult.reject("duplicate_or_out_of_order");
        }
        LocationSampleFilter.Sample candidate = new LocationSampleFilter.Sample(
                lat, lng, accuracyM, speedKmh, timestampMs);
        LocationSampleFilter.FilterResult eval = LocationSampleFilter.evaluate(lastAcceptedSample, candidate);
        if (!eval.accepted) {
            return eval;
        }

        samples.add(new BufferedSample(lat, lng, speedKmh, accuracyM, timestampMs, eval.deltaDistanceKm));
        lastAcceptedSample = candidate;
        lastAcceptedTimestampMs = timestampMs;
        totalDistanceKm += eval.deltaDistanceKm;

        if (!promoted) {
            trimIfNeeded(timestampMs);
        }
        return eval;
    }

    private void trimIfNeeded(long nowMs) {
        boolean evicted = false;
        while (samples.size() > MAX_BUFFERED_SAMPLES
                || (samples.size() > 1 && (nowMs - samples.get(0).timestampMs) > MAX_BUFFER_AGE_MS)) {
            samples.remove(0);
            evicted = true;
        }
        if (evicted) {
            if (!samples.isEmpty()) {
                BufferedSample head = samples.get(0);
                samples.set(0, new BufferedSample(
                        head.latitude, head.longitude, head.speedKmh,
                        head.accuracyMeters, head.timestampMs, 0.0));
            }
            double recomputed = 0.0;
            for (BufferedSample s : samples) {
                recomputed += s.deltaDistanceKm;
            }
            totalDistanceKm = recomputed;
        }
    }

    /**
     * Marks the buffer as promoted and returns all samples not yet transferred into a candidate trip.
     *
     * @return {@link PromotionSnapshot} containing newly drained samples and summary totals
     */
    public synchronized PromotionSnapshot drainForCandidatePromotion() {
        promoted = true;
        List<BufferedSample> transferred = new ArrayList<>();
        double dist = 0.0;
        double speedSum = 0.0;
        for (BufferedSample s : samples) {
            if (s.timestampMs > lastTransferredTimestampMs) {
                transferred.add(s);
                dist += s.deltaDistanceKm;
                speedSum += s.speedKmh;
            }
        }
        long startedAtMs = transferred.isEmpty() ? -1L : transferred.get(0).timestampMs;
        if (!transferred.isEmpty()) {
            lastTransferredTimestampMs = transferred.get(transferred.size() - 1).timestampMs;
        }
        return new PromotionSnapshot(
                transferred, dist, startedAtMs, speedSum, transferred.size(), lastAcceptedSample);
    }

    /**
     * Drains any samples recorded after the last transfer timestamp without resetting buffer state.
     *
     * @return unmodifiable list of newly buffered samples
     */
    public synchronized List<BufferedSample> drainInFlightSamples() {
        List<BufferedSample> inFlight = new ArrayList<>();
        for (BufferedSample s : samples) {
            if (s.timestampMs > lastTransferredTimestampMs) {
                inFlight.add(s);
            }
        }
        if (!inFlight.isEmpty()) {
            lastTransferredTimestampMs = inFlight.get(inFlight.size() - 1).timestampMs;
        }
        return Collections.unmodifiableList(inFlight);
    }

    /** Clears all buffered samples, timestamps, distance totals, and promotion state. */
    public synchronized void clear() {
        samples.clear();
        lastAcceptedSample = null;
        lastAcceptedTimestampMs = -1L;
        lastTransferredTimestampMs = -1L;
        totalDistanceKm = 0.0;
        promoted = false;
    }

    /** @return number of samples currently retained in the buffer */
    public synchronized int size() {
        return samples.size();
    }

    /** @return {@code true} if no samples are currently buffered */
    public synchronized boolean isEmpty() {
        return samples.isEmpty();
    }

    /** @return accumulated distance across currently buffered samples in km */
    public synchronized double getTotalDistanceKm() {
        return totalDistanceKm;
    }

    /** @return unmodifiable snapshot list of currently buffered samples */
    public synchronized List<BufferedSample> getSamples() {
        return Collections.unmodifiableList(new ArrayList<>(samples));
    }

    /** @return most recently accepted filter sample, or {@code null} if empty */
    public synchronized LocationSampleFilter.Sample getLastAcceptedSample() {
        return lastAcceptedSample;
    }

    /** @return timestamp in epoch milliseconds of the oldest buffered sample, or {@code -1} if empty */
    public synchronized long getFirstTimestampMs() {
        return samples.isEmpty() ? -1L : samples.get(0).timestampMs;
    }

    /** @return {@code true} once {@link #drainForCandidatePromotion()} has been called since the last clear */
    public synchronized boolean isPromoted() {
        return promoted;
    }
}
