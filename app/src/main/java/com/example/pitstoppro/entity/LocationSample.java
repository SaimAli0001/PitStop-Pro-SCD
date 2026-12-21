package com.example.pitstoppro.entity;

import com.example.pitstoppro.utils.GeoUtils;

import java.time.LocalDateTime;

/** Sampled GPS location point associated with a tracked trip. */
public class LocationSample {
    private long sampleId;
    private long tripId;
    private double latitude;
    private double longitude;
    private double speedKmh;
    private float accuracyM;
    private LocalDateTime recordedAt;
    private boolean accepted;

    public LocationSample(long sampleId, double latitude, double longitude,
                          double speedKmh, float accuracyM, LocalDateTime recordedAt) {
        this(sampleId, 0L, latitude, longitude, speedKmh, accuracyM, recordedAt, true);
    }

    public LocationSample(long sampleId, long tripId, double latitude, double longitude,
                          double speedKmh, float accuracyM, LocalDateTime recordedAt, boolean accepted) {
        this.sampleId = sampleId;
        this.tripId = tripId;
        this.latitude = latitude;
        this.longitude = longitude;
        this.speedKmh = speedKmh;
        this.accuracyM = accuracyM;
        this.recordedAt = recordedAt;
        this.accepted = accepted;
    }

    /** Returns {@code true} when horizontal accuracy is strictly positive and at most 50 metres. */
    public boolean isValid() {
        return accuracyM > 0f && accuracyM <= 50f;
    }

    /**
     * Computes great-circle distance in kilometres to {@code p} via {@link GeoUtils#haversineKm}.
     *
     * @param p target sample, or {@code null}
     * @return distance in kilometres, or {@code 0.0} when {@code p} is {@code null}
     */
    public double distanceFrom(LocationSample p) {
        if (p == null) return 0.0;
        return GeoUtils.haversineKm(this.latitude, this.longitude, p.latitude, p.longitude);
    }

    public long getSampleId() { return sampleId; }
    public long getTripId() { return tripId; }
    public void setTripId(long tripId) { this.tripId = tripId; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public double getSpeedKmh() { return speedKmh; }
    public float getAccuracyM() { return accuracyM; }
    public LocalDateTime getRecordedAt() { return recordedAt; }
    public boolean isAccepted() { return accepted; }
    public void setAccepted(boolean accepted) { this.accepted = accepted; }
}
