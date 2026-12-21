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

    /**
     * Creates an accepted GPS sample not yet bound to a trip ({@code tripId = 0}).
     *
     * @param sampleId sample identifier
     * @param latitude latitude in decimal degrees
     * @param longitude longitude in decimal degrees
     * @param speedKmh reported speed in km/h
     * @param accuracyM horizontal accuracy radius in metres
     * @param recordedAt timestamp when the sample was captured
     */
    public LocationSample(long sampleId, double latitude, double longitude,
                          double speedKmh, float accuracyM, LocalDateTime recordedAt) {
        this(sampleId, 0L, latitude, longitude, speedKmh, accuracyM, recordedAt, true);
    }

    /**
     * Creates a GPS sample associated with a specific trip and acceptance flag.
     *
     * @param sampleId sample identifier
     * @param tripId owning trip identifier
     * @param latitude latitude in decimal degrees
     * @param longitude longitude in decimal degrees
     * @param speedKmh reported speed in km/h
     * @param accuracyM horizontal accuracy radius in metres
     * @param recordedAt timestamp when the sample was captured
     * @param accepted whether the sample passed trip-distance filtering
     */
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

    /** Returns the location sample identifier. */
    public long getSampleId() { return sampleId; }
    /** Returns the identifier of the owning trip. */
    public long getTripId() { return tripId; }
    /** Sets the identifier of the owning trip. */
    public void setTripId(long tripId) { this.tripId = tripId; }
    /** Returns the latitude in decimal degrees. */
    public double getLatitude() { return latitude; }
    /** Returns the longitude in decimal degrees. */
    public double getLongitude() { return longitude; }
    /** Returns the reported speed in km/h. */
    public double getSpeedKmh() { return speedKmh; }
    /** Returns the horizontal accuracy radius in metres. */
    public float getAccuracyM() { return accuracyM; }
    /** Returns the timestamp when the sample was recorded. */
    public LocalDateTime getRecordedAt() { return recordedAt; }
    /** Returns whether the sample was accepted during trip filtering. */
    public boolean isAccepted() { return accepted; }
    /** Sets whether the sample was accepted during trip filtering. */
    public void setAccepted(boolean accepted) { this.accepted = accepted; }
}
