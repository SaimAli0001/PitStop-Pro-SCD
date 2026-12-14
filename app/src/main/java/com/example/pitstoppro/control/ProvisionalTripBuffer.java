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

    public static final class BufferedSample {
        public final double latitude;
        public final double longitude;
        public final double speedKmh;
        public final float accuracyMeters;
        public final long timestampMs;
        public final double deltaDistanceKm;

        public BufferedSample(double latitude, double longitude, double speedKmh,
                              float accuracyMeters, long timestampMs, double deltaDistanceKm) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.speedKmh = speedKmh;
            this.accuracyMeters = accuracyMeters;
            this.timestampMs = timestampMs;
            this.deltaDistanceKm = deltaDistanceKm;
        }

        public LocationSampleFilter.Sample toFilterSample() {
            return new LocationSampleFilter.Sample(latitude, longitude, accuracyMeters, speedKmh, timestampMs);
        }
    }

    public static final class PromotionSnapshot {
        public final List<BufferedSample> samples;
        public final double totalDistanceKm;
        public final long startedAtMs;
        public final double speedSumKmh;
        public final int speedSampleCount;
        public final LocationSampleFilter.Sample lastAcceptedSample;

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

    public synchronized void clear() {
        samples.clear();
        lastAcceptedSample = null;
        lastAcceptedTimestampMs = -1L;
        lastTransferredTimestampMs = -1L;
        totalDistanceKm = 0.0;
        promoted = false;
    }

    public synchronized int size() {
        return samples.size();
    }

    public synchronized boolean isEmpty() {
        return samples.isEmpty();
    }

    public synchronized double getTotalDistanceKm() {
        return totalDistanceKm;
    }

    public synchronized List<BufferedSample> getSamples() {
        return Collections.unmodifiableList(new ArrayList<>(samples));
    }

    public synchronized LocationSampleFilter.Sample getLastAcceptedSample() {
        return lastAcceptedSample;
    }

    public synchronized long getFirstTimestampMs() {
        return samples.isEmpty() ? -1L : samples.get(0).timestampMs;
    }

    public synchronized boolean isPromoted() {
        return promoted;
    }
}
