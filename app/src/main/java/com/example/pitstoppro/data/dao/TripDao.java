package com.example.pitstoppro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.example.pitstoppro.data.local.entity.LocationSampleEntity;
import com.example.pitstoppro.data.local.entity.TripEntity;

import java.util.List;

@Dao
public interface TripDao {
    @Query("SELECT * FROM trips WHERE vehicle_id = :vehicleId AND status = 'COMPLETED' ORDER BY started_at DESC, trip_id DESC")
    List<TripEntity> getTripsForVehicleSync(long vehicleId);

    @Query("SELECT * FROM trips WHERE vehicle_id = :vehicleId AND status = 'COMPLETED' AND started_at >= :startMillis AND started_at <= :endMillis ORDER BY started_at DESC, trip_id DESC")
    List<TripEntity> getTripsForVehicleInRangeSync(long vehicleId, long startMillis, long endMillis);

    @Query("SELECT * FROM trips WHERE vehicle_id = :vehicleId AND status IN ('CANDIDATE', 'PENDING_CONFIRMATION') ORDER BY started_at DESC, trip_id DESC")
    List<TripEntity> getPendingTripsForVehicleSync(long vehicleId);

    @Query("SELECT * FROM trips WHERE status IN ('CANDIDATE', 'PENDING_CONFIRMATION') ORDER BY started_at DESC, trip_id DESC")
    List<TripEntity> getAllPendingTripsSync();

    @Query("SELECT * FROM trips WHERE vehicle_id = :vehicleId AND status = 'COMPLETED' AND odometer_applied = 1 ORDER BY COALESCE(ended_at, started_at) ASC, trip_id ASC")
    List<TripEntity> getAppliedCompletedTripsChronologicalSync(long vehicleId);

    @Query("SELECT * FROM trips ORDER BY trip_id ASC")
    List<TripEntity> getAllTripsSync();

    @Query("SELECT * FROM trips WHERE trip_id = :tripId LIMIT 1")
    TripEntity getTripByIdSync(long tripId);

    @Query("SELECT * FROM trips WHERE status IN ('ACTIVE', 'CANDIDATE') ORDER BY started_at DESC LIMIT 1")
    TripEntity getActiveTripSync();

    @Query("SELECT COALESCE(SUM(distance_km), 0.0) FROM trips WHERE vehicle_id = :vehicleId AND status = 'COMPLETED'")
    double getTotalCompletedDistanceForVehicleSync(long vehicleId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertTrip(TripEntity trip);

    @Update
    void updateTrip(TripEntity trip);

    @Query("UPDATE trips SET before_odometer_km = :beforeKm, after_odometer_km = :afterKm WHERE trip_id = :tripId")
    void updateTripOdometerBounds(long tripId, double beforeKm, double afterKm);

    @Query("DELETE FROM trips WHERE trip_id = :tripId")
    int deleteTripById(long tripId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertSample(LocationSampleEntity sample);

    @Query("SELECT * FROM location_samples WHERE trip_id = :tripId AND accepted = 1 ORDER BY recorded_at ASC, sample_id ASC")
    List<LocationSampleEntity> getAcceptedSamplesForTripSync(long tripId);

    @Query("SELECT * FROM location_samples WHERE trip_id = :tripId ORDER BY recorded_at ASC, sample_id ASC")
    List<LocationSampleEntity> getAllSamplesForTripSync(long tripId);

    @Query("DELETE FROM location_samples WHERE trip_id = :tripId")
    int deleteSamplesForTrip(long tripId);

    @Query("SELECT * FROM location_samples ORDER BY sample_id ASC")
    List<LocationSampleEntity> getAllSamplesSync();

    @Query("DELETE FROM location_samples")
    void deleteAllSamples();

    @Query("DELETE FROM trips")
    void deleteAllTrips();
}
