package com.example.pitstoppro.data.local.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.math.BigDecimal;

/**
 * Room entity mapping table {@code fuel_records}, storing fuel-specific attributes paired
 * one-to-one with a parent {@link ExpenseEntity} via the shared primary key {@code expense_id}.
 * Cascades on delete of the parent expense or vehicle; clears {@code station_id} if the station is deleted.
 */
@Entity(
        tableName = "fuel_records",
        foreignKeys = {
                @ForeignKey(
                        entity = ExpenseEntity.class,
                        parentColumns = "expense_id",
                        childColumns = "expense_id",
                        onDelete = ForeignKey.CASCADE
                ),
                @ForeignKey(
                        entity = VehicleEntity.class,
                        parentColumns = "vehicle_id",
                        childColumns = "vehicle_id",
                        onDelete = ForeignKey.CASCADE
                ),
                @ForeignKey(
                        entity = PetrolStationEntity.class,
                        parentColumns = "station_id",
                        childColumns = "station_id",
                        onDelete = ForeignKey.SET_NULL
                )
        },
        indices = {
                @Index(value = {"vehicle_id", "odometer_km"}),
                @Index(value = {"station_id"})
        }
)
public class FuelRecordEntity {
    @PrimaryKey
    @ColumnInfo(name = "expense_id")
    public long expenseId;

    @ColumnInfo(name = "vehicle_id")
    public long vehicleId;

    @ColumnInfo(name = "station_id")
    public Long stationId;

    @ColumnInfo(name = "odometer_km")
    public double odometerKm;

    @ColumnInfo(name = "litres")
    public double litres;

    @ColumnInfo(name = "price_per_litre")
    public BigDecimal pricePerLitre;

    @ColumnInfo(name = "is_full_tank")
    public boolean fullTank;

    @ColumnInfo(name = "station_name")
    public String stationName;

    @ColumnInfo(name = "fuel_grade")
    public String fuelGrade;

    @ColumnInfo(name = "cycle_economy_km_l")
    public double cycleEconomyKmL;
}
