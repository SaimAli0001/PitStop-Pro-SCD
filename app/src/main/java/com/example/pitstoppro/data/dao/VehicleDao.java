package com.example.pitstoppro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Update;

import com.example.pitstoppro.data.local.entity.OdometerAdjustmentEntity;
import com.example.pitstoppro.data.local.entity.VehicleEntity;

import java.util.List;

/**
 * Room DAO managing vehicle profiles ({@code vehicles}), active selection, archiving,
 * odometer adjustments ({@code odometer_adjustments}), and per-vehicle record counts.
 */
@Dao
public interface VehicleDao {
    /** Returns non-archived garage vehicles ordered with the active vehicle first. */
    @Query("SELECT * FROM vehicles WHERE is_archived = 0 ORDER BY is_active DESC, updated_at DESC, vehicle_id DESC")
    List<VehicleEntity> getActiveGarageVehiclesSync();

    /** Observes non-archived garage vehicles reactively for UI screens. */
    @Query("SELECT * FROM vehicles WHERE is_archived = 0 ORDER BY is_active DESC, updated_at DESC, vehicle_id DESC")
    LiveData<List<VehicleEntity>> observeActiveGarageVehicles();

    /** Returns archived vehicles ordered by most recently archived first. */
    @Query("SELECT * FROM vehicles WHERE is_archived = 1 ORDER BY archived_at DESC, vehicle_id DESC")
    List<VehicleEntity> getArchivedVehiclesSync();

    /** Returns the number of archived vehicles. */
    @Query("SELECT COUNT(*) FROM vehicles WHERE is_archived = 1")
    int countArchivedVehiclesSync();

    /** Returns every vehicle row (active and archived) ordered by {@code vehicle_id} for backup export. */
    @Query("SELECT * FROM vehicles ORDER BY vehicle_id ASC")
    List<VehicleEntity> getAllVehiclesIncludingArchivedSync();

    /** Returns the currently active non-archived vehicle, or {@code null} if none is selected. */
    @Query("SELECT * FROM vehicles WHERE is_archived = 0 AND is_active = 1 LIMIT 1")
    VehicleEntity getActiveVehicleSync();

    /** Returns the most recently updated non-archived vehicle, or {@code null} if the garage is empty. */
    @Query("SELECT * FROM vehicles WHERE is_archived = 0 ORDER BY updated_at DESC, vehicle_id DESC LIMIT 1")
    VehicleEntity getFirstNonArchivedVehicleSync();

    /** Looks up a non-archived vehicle by ID, or returns {@code null}. */
    @Query("SELECT * FROM vehicles WHERE is_archived = 0 AND vehicle_id = :id LIMIT 1")
    VehicleEntity getActiveGarageVehicleByIdSync(long id);

    /** Looks up any vehicle by ID including archived rows, or returns {@code null}. */
    @Query("SELECT * FROM vehicles WHERE vehicle_id = :id LIMIT 1")
    VehicleEntity getVehicleByIdIncludingArchivedSync(long id);

    /** Inserts or replaces a vehicle row and returns its {@code vehicle_id}. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertVehicle(VehicleEntity vehicle);

    /** Updates an existing vehicle row. */
    @Update
    void updateVehicle(VehicleEntity vehicle);

    /** Clears {@code is_active} on all non-archived vehicles. */
    @Query("UPDATE vehicles SET is_active = 0 WHERE is_archived = 0")
    void clearAllActiveFlags();

    /** Marks a single non-archived vehicle as active and refreshes {@code updated_at}. */
    @Query("UPDATE vehicles SET is_active = 1, updated_at = :timestamp WHERE vehicle_id = :id AND is_archived = 0")
    void markVehicleActive(long id, long timestamp);

    /**
     * Atomically switches the active vehicle selection to {@code vehicleId}.
     *
     * @param vehicleId ID of the non-archived vehicle to activate
     * @param timestamp update timestamp in epoch milliseconds
     */
    @Transaction
    default void selectActiveVehicle(long vehicleId, long timestamp) {
        clearAllActiveFlags();
        markVehicleActive(vehicleId, timestamp);
    }

    /** Archives a non-archived vehicle and clears its active flag. */
    @Query("UPDATE vehicles SET is_archived = 1, is_active = 0, archived_at = :timestamp, updated_at = :timestamp WHERE vehicle_id = :id AND is_archived = 0")
    int archiveVehicleRow(long id, long timestamp);

    /** Restores an archived vehicle back to the garage without forcing active selection. */
    @Query("UPDATE vehicles SET is_archived = 0, archived_at = NULL, updated_at = :timestamp WHERE vehicle_id = :id AND is_archived = 1")
    int restoreVehicleRow(long id, long timestamp);

    /** Updates a vehicle's estimated current odometer and {@code updated_at} timestamp. */
    @Query("UPDATE vehicles SET current_odometer_km = :newOdo, updated_at = :timestamp WHERE vehicle_id = :id")
    void updateOdometer(long id, double newOdo, long timestamp);

    /** Permanently deletes an archived vehicle (cascades to dependent vehicle-scoped rows). */
    @Query("DELETE FROM vehicles WHERE vehicle_id = :id AND is_archived = 1")
    int permanentlyDeleteArchivedVehicle(long id);

    /** Deletes all rows from {@code vehicles}. */
    @Query("DELETE FROM vehicles")
    void deleteAllVehicles();

    /** Deletes all rows from {@code odometer_adjustments}. */
    @Query("DELETE FROM odometer_adjustments")
    void deleteAllOdometerAdjustments();

    /** Inserts or replaces a manual odometer adjustment audit row. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertOdometerAdjustment(OdometerAdjustmentEntity adjustment);

    /** Returns odometer adjustment audit rows for {@code vehicleId}, newest first. */
    @Query("SELECT * FROM odometer_adjustments WHERE vehicle_id = :vehicleId ORDER BY recorded_at DESC")
    List<OdometerAdjustmentEntity> getAdjustmentsForVehicleSync(long vehicleId);

    /** Returns all odometer adjustment rows ordered chronologically for backup export. */
    @Query("SELECT * FROM odometer_adjustments ORDER BY recorded_at ASC")
    List<OdometerAdjustmentEntity> getAllAdjustmentsSync();

    /** Counts trips linked to {@code vehicleId}. */
    @Query("SELECT COUNT(*) FROM trips WHERE vehicle_id = :vehicleId")
    int countTripsForVehicle(long vehicleId);

    /** Counts fuel records linked to {@code vehicleId}. */
    @Query("SELECT COUNT(*) FROM fuel_records WHERE vehicle_id = :vehicleId")
    int countFuelForVehicle(long vehicleId);

    /** Counts maintenance items linked to {@code vehicleId}. */
    @Query("SELECT COUNT(*) FROM maintenance_items WHERE vehicle_id = :vehicleId")
    int countMaintenanceForVehicle(long vehicleId);

    /** Counts expenses linked to {@code vehicleId}. */
    @Query("SELECT COUNT(*) FROM expenses WHERE vehicle_id = :vehicleId")
    int countExpensesForVehicle(long vehicleId);

    /** Counts service records linked to {@code vehicleId}. */
    @Query("SELECT COUNT(*) FROM service_records WHERE vehicle_id = :vehicleId")
    int countServicesForVehicle(long vehicleId);
}
