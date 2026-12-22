package com.example.pitstoppro.entity;

/**
 * Immutable persisted context describing a detected petrol station dwell prompt event,
 * retaining its linked station DB row, journey trip ID, vehicle ID, and snooze state
 * across process deaths or delayed confirmation taps.
 */
public final class PendingStationEvent {
    public final String eventId;
    public final Long stationId;
    public final String placeId;
    public final String stationName;
    public final double latitude;
    public final double longitude;
    public final long vehicleId;
    public final String vehicleName;
    public final long tripId;
    public final long detectedAtMs;
    public final boolean snoozed;

    /**
     * Creates an immutable pending station dwell event, normalizing {@code null} strings to empty
     * strings and non-positive {@code stationId} values to {@code null}.
     *
     * @param eventId unique event identifier
     * @param stationId persisted petrol station row ID, or {@code null} if non-positive/unlinked
     * @param placeId external place identifier for the detected station
     * @param stationName station display name
     * @param latitude station latitude in decimal degrees
     * @param longitude station longitude in decimal degrees
     * @param vehicleId active vehicle identifier at detection time
     * @param vehicleName vehicle display name at detection time
     * @param tripId associated trip identifier
     * @param detectedAtMs epoch timestamp (ms) when the dwell event was detected
     * @param snoozed whether the prompt is currently snoozed
     */
    public PendingStationEvent(String eventId, Long stationId, String placeId, String stationName,
                               double latitude, double longitude, long vehicleId, String vehicleName,
                               long tripId, long detectedAtMs, boolean snoozed) {
        this.eventId = eventId == null ? "" : eventId;
        this.stationId = (stationId != null && stationId > 0) ? stationId : null;
        this.placeId = placeId == null ? "" : placeId.trim();
        this.stationName = stationName == null ? "" : stationName.trim();
        this.latitude = latitude;
        this.longitude = longitude;
        this.vehicleId = vehicleId;
        this.vehicleName = vehicleName == null ? "" : vehicleName.trim();
        this.tripId = tripId;
        this.detectedAtMs = detectedAtMs;
        this.snoozed = snoozed;
    }

    /** Returns {@code true} when {@link #placeId} is non-empty. */
    public boolean hasValidEvent() {
        return !placeId.isEmpty();
    }
}
