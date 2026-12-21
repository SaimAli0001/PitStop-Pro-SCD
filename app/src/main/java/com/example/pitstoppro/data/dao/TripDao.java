package com.example.pitstoppro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.example.pitstoppro.data.local.entity.LocationSampleEntity;
import com.example.pitstoppro.data.local.entity.TripEntity;

import java.util.List;

/**
 * Room DAO managing recorded journeys ({@code trips}) and GPS points ({@code location_samples}).
 * Synchronous methods must execute off the Android main thread.
 */
@Dao
public interface TripDao {
    /** Returns completed trips for {@code vehicleId}, newest first. */
    @Query("SELECT * FROM trips WHERE vehicle_id = :vehicleId AND status = 'COMPLETED' ORDER BY started_at DESC, trip_id DESC")
    List<TripEntity> getTripsForVehicleSync(long vehicleId);

    /** Returns completed trips whose {@code started_at} falls inclusively within {@code [startMillis, endMillis]}. */
    @Query("SELECT * FROM trips WHERE vehicle_id = :vehicleId AND status = 'COMPLETED' AND started_at >= :startMillis AND started_at <= :endMillis ORDER BY started_at DESC, trip_id DESC")
    List<TripEntity> getTripsForVehicleInRangeSync(long vehicleId, long startMillis, long endMillis);

    /** Returns candidate or pending-confirmation trips for {@code vehicleId}, newest first. */
    @Query("SELECT * FROM trips WHERE vehicle_id = :vehicleId AND status IN ('CANDIDATE', 'PENDING_CONFIRMATION') ORDER BY started_at DESC, trip_id DESC")
    List<TripEntity> getPendingTripsForVehicleSync(long vehicleId);

    /** Returns all candidate or pending-confirmation trips across every vehicle. */
    @Query("SELECT * FROM trips WHERE status IN ('CANDIDATE', 'PENDING_CONFIRMATION') ORDER BY started_at DESC, trip_id DESC")
    List<TripEntity> getAllPendingTripsSync();

    /** Returns completed trips whose distance was applied to the odometer, in chronological order. */
    @Query("SELECT * FROM trips WHERE vehicle_id = :vehicleId AND status = 'COMPLETED' AND odometer_applied = 1 ORDER BY COALESCE(ended_at, started_at) ASC, trip_id ASC")
    List<TripEntity> getAppliedCompletedTripsChronologicalSync(long vehicleId);

    /** Returns every trip row ordered by {@code trip_id} for backup export. */
    @Query("SELECT * FROM trips ORDER BY trip_id ASC")
    List<TripEntity> getAllTripsSync();

    /** Looks up a single trip by ID, or returns {@code null} if missing. */
    @Query("SELECT * FROM trips WHERE trip_id = :tripId LIMIT 1")
    TripEntity getTripByIdSync(long tripId);

    /** Returns the most recent {@code ACTIVE} or {@code CANDIDATE} trip, or {@code null} if none. */
    @Query("SELECT * FROM trips WHERE status IN ('ACTIVE', 'CANDIDATE') ORDER BY started_at DESC LIMIT 1")
    TripEntity getActiveTripSync();

    /** Sums {@code distance_km} across all completed trips for {@code vehicleId}. */
    @Query("SELECT COALESCE(SUM(distance_km), 0.0) FROM trips WHERE vehicle_id = :vehicleId AND status = 'COMPLETED'")
    double getTotalCompletedDistanceForVehicleSync(long vehicleId);

    /** Inserts or replaces a trip row and returns its {@code trip_id}. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertTrip(TripEntity trip);

    /** Updates an existing trip row. */
    @Update
    void updateTrip(TripEntity trip);

    /** Updates recalculated {@code before_odometer_km} and {@code after_odometer_km} bounds for a trip. */
    @Query("UPDATE trips SET before_odometer_km = :beforeKm, after_odometer_km = :afterKm WHERE trip_id = :tripId")
    void updateTripOdometerBounds(long tripId, double beforeKm, double afterKm);

    /** Deletes a trip by ID (cascades to its location samples). */
    @Query("DELETE FROM trips WHERE trip_id = :tripId")
    int deleteTripById(long tripId);

    /** Inserts or replaces a single GPS location sample and returns its {@code sample_id}. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertSample(LocationSampleEntity sample);

    /** Returns accepted GPS samples for {@code tripId} ordered chronologically. */
    @Query("SELECT * FROM location_samples WHERE trip_id = :tripId AND accepted = 1 ORDER BY recorded_at ASC, sample_id ASC")
    List<LocationSampleEntity> getAcceptedSamplesForTripSync(long tripId);

    /** Returns all GPS samples (accepted and rejected) for {@code tripId} ordered chronologically. */
    @Query("SELECT * FROM location_samples WHERE trip_id = :tripId ORDER BY recorded_at ASC, sample_id ASC")
    List<LocationSampleEntity> getAllSamplesForTripSync(long tripId);

    /** Deletes all location samples linked to {@code tripId}. */
    @Query("DELETE FROM location_samples WHERE trip_id = :tripId")
    int deleteSamplesForTrip(long tripId);

    /** Returns every location sample ordered by {@code sample_id} for backup export. */
    @Query("SELECT * FROM location_samples ORDER BY sample_id ASC")
    List<LocationSampleEntity> getAllSamplesSync();

    /** Deletes all rows from {@code location_samples}. */
    @Query("DELETE FROM location_samples")
    void deleteAllSamples();

    /** Deletes all rows from {@code trips}. */
    @Query("DELETE FROM trips")
    void deleteAllTrips();
}
