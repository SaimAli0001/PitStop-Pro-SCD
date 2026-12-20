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

    public boolean hasValidEvent() {
        return !placeId.isEmpty();
    }
}
