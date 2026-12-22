package com.example.pitstoppro.data.local.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import com.example.pitstoppro.entity.TripStatus;

/**
 * Room entity mapping table {@code trips}, storing journey metadata, estimated GPS distance,
 * odometer bounds, {@link TripStatus}, and the {@code odometer_applied} idempotency guard.
 * Cascades on delete of the owning {@link VehicleEntity}.
 */
@Entity(
        tableName = "trips",
        foreignKeys = @ForeignKey(
                entity = VehicleEntity.class,
                parentColumns = "vehicle_id",
                childColumns = "vehicle_id",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {@Index(value = {"vehicle_id", "started_at"})}
)
public class TripEntity {
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "trip_id")
    public long tripId;

    @ColumnInfo(name = "vehicle_id")
    public long vehicleId;

    @ColumnInfo(name = "started_at")
    public long startedAt;

    @ColumnInfo(name = "ended_at")
    public Long endedAt;

    @ColumnInfo(name = "distance_km")
    public double distanceKm;

    @ColumnInfo(name = "status")
    public TripStatus status;

    @ColumnInfo(name = "tracking_source")
    public String trackingSource;

    @ColumnInfo(name = "start_location_label")
    public String startLocationLabel;

    @ColumnInfo(name = "end_location_label")
    public String endLocationLabel;

    @ColumnInfo(name = "avg_speed_kmh")
    public double avgSpeedKmh;

    @ColumnInfo(name = "before_odometer_km")
    public double beforeOdometerKm;

    @ColumnInfo(name = "after_odometer_km")
    public double afterOdometerKm;

    @ColumnInfo(name = "odometer_applied")
    public boolean odometerApplied;
}
