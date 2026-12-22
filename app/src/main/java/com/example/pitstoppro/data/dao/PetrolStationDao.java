package com.example.pitstoppro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.example.pitstoppro.data.local.entity.PetrolStationEntity;

import java.util.List;

/**
 * Room DAO managing cached petrol stations in {@code petrol_stations} (unique on {@code place_id}).
 * Synchronous methods must execute off the Android main thread.
 */
@Dao
public interface PetrolStationDao {
    /** Returns all cached petrol stations sorted alphabetically by name. */
    @Query("SELECT * FROM petrol_stations ORDER BY name ASC")
    List<PetrolStationEntity> getAllStationsSync();

    /** Looks up a cached station by its external provider {@code place_id}, or {@code null}. */
    @Query("SELECT * FROM petrol_stations WHERE place_id = :placeId LIMIT 1")
    PetrolStationEntity getByPlaceIdSync(String placeId);

    /** Looks up a cached station by its local {@code station_id}, or {@code null}. */
    @Query("SELECT * FROM petrol_stations WHERE station_id = :stationId LIMIT 1")
    PetrolStationEntity getByIdSync(long stationId);

    /** Inserts stations while ignoring duplicates that conflict on {@code place_id}. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertAllIgnore(List<PetrolStationEntity> stations);

    /** Inserts or replaces a single petrol station row and returns its {@code station_id}. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long upsertStation(PetrolStationEntity station);

    /** Deletes all rows from {@code petrol_stations}. */
    @Query("DELETE FROM petrol_stations")
    void deleteAllStations();
}
