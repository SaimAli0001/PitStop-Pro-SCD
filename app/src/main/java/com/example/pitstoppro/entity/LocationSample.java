package com.example.pitstoppro.entity;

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

    public boolean isValid() {
        return accuracyM > 0f && accuracyM <= 50f;
    }

    public double distanceFrom(LocationSample p) {
        if (p == null) return 0.0;
        double dLat = Math.toRadians(p.latitude - this.latitude);
        double dLon = Math.toRadians(p.longitude - this.longitude);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(this.latitude)) * Math.cos(Math.toRadians(p.latitude))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 6371.0 * 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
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
