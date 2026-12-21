package com.example.pitstoppro.data.local.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import com.example.pitstoppro.entity.MaintenanceStatus;

/**
 * Room entity mapping table {@code maintenance_items}, storing configurable kilometre- and/or
 * date-based service schedules, alert thresholds, and cached {@link MaintenanceStatus}.
 * Cascades on delete of the owning {@link VehicleEntity}.
 */
@Entity(
        tableName = "maintenance_items",
        foreignKeys = @ForeignKey(
                entity = VehicleEntity.class,
                parentColumns = "vehicle_id",
                childColumns = "vehicle_id",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {@Index(value = {"vehicle_id", "status"})}
)
public class MaintenanceItemEntity {
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "item_id")
    public long itemId;

    @ColumnInfo(name = "vehicle_id")
    public long vehicleId;

    @ColumnInfo(name = "component_name")
    public String componentName;

    @ColumnInfo(name = "dashboard_title")
    public String dashboardTitle;

    @ColumnInfo(name = "interval_km")
    public double intervalKm;

    @ColumnInfo(name = "early_alert_km")
    public double earlyAlertKm;

    @ColumnInfo(name = "interval_days")
    public Integer intervalDays;

    @ColumnInfo(name = "early_alert_days")
    public Integer earlyAlertDays;

    @ColumnInfo(name = "last_service_odometer_km")
    public double lastServiceOdometerKm;

    @ColumnInfo(name = "last_service_at")
    public Long lastServiceAt;

    @ColumnInfo(name = "last_service_date_label")
    public String lastServiceDateLabel;

    @ColumnInfo(name = "due_at_odometer_km")
    public double dueAtOdometerKm;

    @ColumnInfo(name = "due_at_date")
    public Long dueAtDate;

    @ColumnInfo(name = "status")
    public MaintenanceStatus status;

    @ColumnInfo(name = "enabled")
    public boolean enabled = true;
}
