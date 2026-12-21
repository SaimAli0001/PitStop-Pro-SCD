package com.example.pitstoppro.data.local.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Room entity mapping table {@code reminders}, tracking pending, sent, snoozed, and resolved
 * maintenance alert notifications. Cascades on delete of {@link VehicleEntity} or {@link MaintenanceItemEntity}.
 */
@Entity(
        tableName = "reminders",
        foreignKeys = {
                @ForeignKey(
                        entity = VehicleEntity.class,
                        parentColumns = "vehicle_id",
                        childColumns = "vehicle_id",
                        onDelete = ForeignKey.CASCADE
                ),
                @ForeignKey(
                        entity = MaintenanceItemEntity.class,
                        parentColumns = "item_id",
                        childColumns = "maintenance_item_id",
                        onDelete = ForeignKey.CASCADE
                )
        },
        indices = {
                @Index(value = {"vehicle_id", "status"}),
                @Index(value = {"maintenance_item_id"})
        }
)
public class ReminderEntity {
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "reminder_id")
    public long reminderId;

    @ColumnInfo(name = "vehicle_id")
    public long vehicleId;

    @ColumnInfo(name = "maintenance_item_id")
    public long maintenanceItemId;

    @ColumnInfo(name = "title")
    public String title;

    @ColumnInfo(name = "message")
    public String message;

    @ColumnInfo(name = "trigger_odometer_km")
    public double triggerOdometerKm;

    @ColumnInfo(name = "trigger_at")
    public Long triggerAt;

    @ColumnInfo(name = "status")
    public String status;

    @ColumnInfo(name = "snoozed_until")
    public Long snoozedUntil;

    @ColumnInfo(name = "created_at")
    public long createdAt;
}
