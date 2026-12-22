package com.example.pitstoppro.entity;

import java.time.LocalDateTime;

/** Domain entity representing a recorded or active vehicle trip. */
public class Trip {
    private long tripId;
    private long vehicleId;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
    private double distanceKm;
    private TripStatus status;
    private String dateLabel;
    private String timeRangeLabel;
    private String startLocation;
    private String endLocation;
    private String durationLabel;
    private String sourceLabel;
    private double avgSpeedKmh;
    private double beforeOdometerKm;
    private double afterOdometerKm;
    private String filterBucket;
    private boolean odometerApplied;

    /**
     * Creates a vehicle trip entity with display labels and odometer bounds.
     *
     * @param tripId trip identifier
     * @param vehicleId associated vehicle identifier
     * @param startedAt trip start timestamp
     * @param endedAt trip end timestamp
     * @param distanceKm recorded distance in kilometres
     * @param status lifecycle status of the trip
     * @param dateLabel formatted display date label
     * @param timeRangeLabel formatted start/end time range label
     * @param startLocation origin label
     * @param endLocation destination label
     * @param durationLabel formatted duration label
     * @param sourceLabel trip capture source label
     * @param avgSpeedKmh average speed in km/h
     * @param beforeOdometerKm estimated odometer before the trip (km)
     * @param afterOdometerKm estimated odometer after the trip (km)
     * @param filterBucket bucket label used for trip list filtering
     */
    public Trip(long tripId, long vehicleId, LocalDateTime startedAt, LocalDateTime endedAt,
                double distanceKm, TripStatus status, String dateLabel, String timeRangeLabel,
                String startLocation, String endLocation, String durationLabel, String sourceLabel,
                double avgSpeedKmh, double beforeOdometerKm, double afterOdometerKm,
                String filterBucket) {
        this.tripId = tripId;
        this.vehicleId = vehicleId;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
        this.distanceKm = distanceKm;
        this.status = status;
        this.dateLabel = dateLabel;
        this.timeRangeLabel = timeRangeLabel;
        this.startLocation = startLocation;
        this.endLocation = endLocation;
        this.durationLabel = durationLabel;
        this.sourceLabel = sourceLabel;
        this.avgSpeedKmh = avgSpeedKmh;
        this.beforeOdometerKm = beforeOdometerKm;
        this.afterOdometerKm = afterOdometerKm;
        this.filterBucket = filterBucket;
    }

    /** Transitions the trip to {@link TripStatus#ACTIVE} and records the current start timestamp. */
    public void start() {
        this.status = TripStatus.ACTIVE;
        this.startedAt = LocalDateTime.now();
    }

    /** Accumulates positive {@code km} distance and advances {@code afterOdometerKm}. */
    public void addDistance(double km) {
        if (km > 0) {
            this.distanceKm += km;
            this.afterOdometerKm = this.beforeOdometerKm + this.distanceKm;
        }
    }

    /** Marks the trip {@link TripStatus#COMPLETED} and records the current end timestamp. */
    public void complete() {
        this.status = TripStatus.COMPLETED;
        this.endedAt = LocalDateTime.now();
    }

    /** Formats the route summary as {@code "<startLocation> → <endLocation>"}. */
    public String getRouteLabel() {
        return startLocation + " → " + endLocation;
    }

    /** Returns the trip identifier. */
    public long getTripId() { return tripId; }
    /** Returns the associated vehicle identifier. */
    public long getVehicleId() { return vehicleId; }
    /** Returns the trip start timestamp. */
    public LocalDateTime getStartedAt() { return startedAt; }
    /** Returns the trip end timestamp. */
    public LocalDateTime getEndedAt() { return endedAt; }
    /** Returns the recorded trip distance in kilometres. */
    public double getDistanceKm() { return distanceKm; }
    /** Updates the trip distance (km) and rounds {@code afterOdometerKm} to {@code beforeOdometerKm + distanceKm}. */
    public void setDistanceKm(double distanceKm) {
        this.distanceKm = distanceKm;
        this.afterOdometerKm = Math.round(this.beforeOdometerKm + distanceKm);
    }
    /** Returns the current {@link TripStatus}. */
    public TripStatus getStatus() { return status; }
    /** Returns the formatted date label. */
    public String getDateLabel() { return dateLabel; }
    /** Returns the formatted time range label. */
    public String getTimeRangeLabel() { return timeRangeLabel; }
    /** Returns the starting location label. */
    public String getStartLocation() { return startLocation; }
    /** Returns the ending location label. */
    public String getEndLocation() { return endLocation; }
    /** Returns the formatted duration label. */
    public String getDurationLabel() { return durationLabel; }
    /** Returns the trip capture source label. */
    public String getSourceLabel() { return sourceLabel; }
    /** Sets the trip capture source label. */
    public void setSourceLabel(String sourceLabel) { this.sourceLabel = sourceLabel; }
    /** Returns the average trip speed in km/h. */
    public double getAvgSpeedKmh() { return avgSpeedKmh; }
    /** Returns the odometer reading before the trip (km). */
    public double getBeforeOdometerKm() { return beforeOdometerKm; }
    /** Returns the odometer reading after the trip (km). */
    public double getAfterOdometerKm() { return afterOdometerKm; }
    /** Returns the list filtering bucket label. */
    public String getFilterBucket() { return filterBucket; }
    /** Returns whether this trip's distance has been applied to the vehicle odometer. */
    public boolean isOdometerApplied() { return odometerApplied; }
    /** Sets whether this trip's distance has been applied to the vehicle odometer. */
    public void setOdometerApplied(boolean odometerApplied) { this.odometerApplied = odometerApplied; }
}
