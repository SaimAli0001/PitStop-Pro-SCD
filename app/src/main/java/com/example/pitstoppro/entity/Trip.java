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

    public String getRouteLabel() {
        return startLocation + " → " + endLocation;
    }

    public long getTripId() { return tripId; }
    public long getVehicleId() { return vehicleId; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public LocalDateTime getEndedAt() { return endedAt; }
    public double getDistanceKm() { return distanceKm; }
    public void setDistanceKm(double distanceKm) {
        this.distanceKm = distanceKm;
        this.afterOdometerKm = Math.round(this.beforeOdometerKm + distanceKm);
    }
    public TripStatus getStatus() { return status; }
    public String getDateLabel() { return dateLabel; }
    public String getTimeRangeLabel() { return timeRangeLabel; }
    public String getStartLocation() { return startLocation; }
    public String getEndLocation() { return endLocation; }
    public String getDurationLabel() { return durationLabel; }
    public String getSourceLabel() { return sourceLabel; }
    public void setSourceLabel(String sourceLabel) { this.sourceLabel = sourceLabel; }
    public double getAvgSpeedKmh() { return avgSpeedKmh; }
    public double getBeforeOdometerKm() { return beforeOdometerKm; }
    public double getAfterOdometerKm() { return afterOdometerKm; }
    public String getFilterBucket() { return filterBucket; }
    public boolean isOdometerApplied() { return odometerApplied; }
    public void setOdometerApplied(boolean odometerApplied) { this.odometerApplied = odometerApplied; }
}
