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

@Dao
public interface VehicleDao {
    @Query("SELECT * FROM vehicles WHERE is_archived = 0 ORDER BY is_active DESC, updated_at DESC, vehicle_id DESC")
    List<VehicleEntity> getActiveGarageVehiclesSync();

    @Query("SELECT * FROM vehicles WHERE is_archived = 0 ORDER BY is_active DESC, updated_at DESC, vehicle_id DESC")
    LiveData<List<VehicleEntity>> observeActiveGarageVehicles();

    @Query("SELECT * FROM vehicles WHERE is_archived = 1 ORDER BY archived_at DESC, vehicle_id DESC")
    List<VehicleEntity> getArchivedVehiclesSync();

    @Query("SELECT COUNT(*) FROM vehicles WHERE is_archived = 1")
    int countArchivedVehiclesSync();

    @Query("SELECT * FROM vehicles ORDER BY vehicle_id ASC")
    List<VehicleEntity> getAllVehiclesIncludingArchivedSync();

    @Query("SELECT * FROM vehicles WHERE is_archived = 0 AND is_active = 1 LIMIT 1")
    VehicleEntity getActiveVehicleSync();

    @Query("SELECT * FROM vehicles WHERE is_archived = 0 ORDER BY updated_at DESC, vehicle_id DESC LIMIT 1")
    VehicleEntity getFirstNonArchivedVehicleSync();

    @Query("SELECT * FROM vehicles WHERE is_archived = 0 AND vehicle_id = :id LIMIT 1")
    VehicleEntity getActiveGarageVehicleByIdSync(long id);

    @Query("SELECT * FROM vehicles WHERE vehicle_id = :id LIMIT 1")
    VehicleEntity getVehicleByIdIncludingArchivedSync(long id);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertVehicle(VehicleEntity vehicle);

    @Update
    void updateVehicle(VehicleEntity vehicle);

    @Query("UPDATE vehicles SET is_active = 0 WHERE is_archived = 0")
    void clearAllActiveFlags();

    @Query("UPDATE vehicles SET is_active = 1, updated_at = :timestamp WHERE vehicle_id = :id AND is_archived = 0")
    void markVehicleActive(long id, long timestamp);

    @Transaction
    default void selectActiveVehicle(long vehicleId, long timestamp) {
        clearAllActiveFlags();
        markVehicleActive(vehicleId, timestamp);
    }

    @Query("UPDATE vehicles SET is_archived = 1, is_active = 0, archived_at = :timestamp, updated_at = :timestamp WHERE vehicle_id = :id AND is_archived = 0")
    int archiveVehicleRow(long id, long timestamp);

    @Query("UPDATE vehicles SET is_archived = 0, archived_at = NULL, updated_at = :timestamp WHERE vehicle_id = :id AND is_archived = 1")
    int restoreVehicleRow(long id, long timestamp);

    @Query("UPDATE vehicles SET current_odometer_km = :newOdo, updated_at = :timestamp WHERE vehicle_id = :id")
    void updateOdometer(long id, double newOdo, long timestamp);

    @Query("DELETE FROM vehicles WHERE vehicle_id = :id AND is_archived = 1")
    int permanentlyDeleteArchivedVehicle(long id);

    @Query("DELETE FROM vehicles")
    void deleteAllVehicles();

    @Query("DELETE FROM odometer_adjustments")
    void deleteAllOdometerAdjustments();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertOdometerAdjustment(OdometerAdjustmentEntity adjustment);

    @Query("SELECT * FROM odometer_adjustments WHERE vehicle_id = :vehicleId ORDER BY recorded_at DESC")
    List<OdometerAdjustmentEntity> getAdjustmentsForVehicleSync(long vehicleId);

    @Query("SELECT * FROM odometer_adjustments ORDER BY recorded_at ASC")
    List<OdometerAdjustmentEntity> getAllAdjustmentsSync();

    @Query("SELECT COUNT(*) FROM trips WHERE vehicle_id = :vehicleId")
    int countTripsForVehicle(long vehicleId);

    @Query("SELECT COUNT(*) FROM fuel_records WHERE vehicle_id = :vehicleId")
    int countFuelForVehicle(long vehicleId);

    @Query("SELECT COUNT(*) FROM maintenance_items WHERE vehicle_id = :vehicleId")
    int countMaintenanceForVehicle(long vehicleId);

    @Query("SELECT COUNT(*) FROM expenses WHERE vehicle_id = :vehicleId")
    int countExpensesForVehicle(long vehicleId);

    @Query("SELECT COUNT(*) FROM service_records WHERE vehicle_id = :vehicleId")
    int countServicesForVehicle(long vehicleId);
}
