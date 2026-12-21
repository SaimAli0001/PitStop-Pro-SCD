package com.example.pitstoppro.data.local.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.math.BigDecimal;

/**
 * Room entity mapping table {@code service_records}, storing completed maintenance/workshop events
 * optionally linked to a {@link MaintenanceItemEntity} and a unique {@link ExpenseEntity}.
 * Cascades on delete of {@link VehicleEntity} and sets optional links to NULL when removed.
 */
@Entity(
        tableName = "service_records",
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
                        onDelete = ForeignKey.SET_NULL
                ),
                @ForeignKey(
                        entity = ExpenseEntity.class,
                        parentColumns = "expense_id",
                        childColumns = "expense_id",
                        onDelete = ForeignKey.SET_NULL
                )
        },
        indices = {
                @Index(value = {"vehicle_id", "serviced_at"}),
                @Index(value = {"maintenance_item_id"}),
                @Index(value = {"expense_id"}, unique = true)
        }
)
public class ServiceRecordEntity {
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "service_id")
    public long serviceId;

    @ColumnInfo(name = "vehicle_id")
    public long vehicleId;

    @ColumnInfo(name = "maintenance_item_id")
    public Long maintenanceItemId;

    @ColumnInfo(name = "expense_id")
    public Long expenseId;

    @ColumnInfo(name = "odometer_km")
    public double odometerKm;

    @ColumnInfo(name = "service_type")
    public String serviceType;

    @ColumnInfo(name = "workshop_name")
    public String workshopName;

    @ColumnInfo(name = "notes")
    public String notes;

    @ColumnInfo(name = "amount_pkr")
    public BigDecimal amountPkr;

    @ColumnInfo(name = "date_label")
    public String dateLabel;

    @ColumnInfo(name = "serviced_at")
    public long servicedAt;
}
