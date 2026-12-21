package com.example.pitstoppro.data.local.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Room entity mapping table {@code vehicles}, storing garage vehicle profiles, estimated odometer
 * baselines, photo paths, active selection, and soft-archive metadata.
 */
@Entity(
        tableName = "vehicles",
        indices = {@Index(value = {"is_archived", "is_active"})}
)
public class VehicleEntity {
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "vehicle_id")
    public long vehicleId;

    @ColumnInfo(name = "make")
    public String make;

    @ColumnInfo(name = "model")
    public String model;

    @ColumnInfo(name = "model_year")
    public int modelYear;

    @ColumnInfo(name = "registration_no")
    public String registrationNo;

    @ColumnInfo(name = "fuel_type")
    public String fuelType;

    @ColumnInfo(name = "engine_capacity")
    public String engineCapacity;

    @ColumnInfo(name = "body_style")
    public String bodyStyle;

    @ColumnInfo(name = "starting_odometer_km")
    public double startingOdometerKm;

    @ColumnInfo(name = "current_odometer_km")
    public double currentOdometerKm;

    @ColumnInfo(name = "photo_path")
    public String photoPath;

    @ColumnInfo(name = "is_active")
    public boolean active;

    @ColumnInfo(name = "is_archived")
    public boolean archived;

    @ColumnInfo(name = "archived_at")
    public Long archivedAt;

    @ColumnInfo(name = "created_at")
    public long createdAt;

    @ColumnInfo(name = "updated_at")
    public long updatedAt;
}
