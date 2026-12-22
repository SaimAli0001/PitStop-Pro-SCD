package com.example.pitstoppro.data.local.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Room entity mapping table {@code odometer_adjustments}, recording manual odometer corrections
 * and audit reasons for a {@link VehicleEntity}. Cascades on delete of the parent vehicle.
 */
@Entity(
        tableName = "odometer_adjustments",
        foreignKeys = @ForeignKey(
                entity = VehicleEntity.class,
                parentColumns = "vehicle_id",
                childColumns = "vehicle_id",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {@Index(value = {"vehicle_id", "recorded_at"})}
)
public class OdometerAdjustmentEntity {
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "adjustment_id")
    public long adjustmentId;

    @ColumnInfo(name = "vehicle_id")
    public long vehicleId;

    @ColumnInfo(name = "previous_odometer_km")
    public double previousOdometerKm;

    @ColumnInfo(name = "new_odometer_km")
    public double newOdometerKm;

    @ColumnInfo(name = "reason")
    public String reason;

    @ColumnInfo(name = "recorded_at")
    public long recordedAt;
}
