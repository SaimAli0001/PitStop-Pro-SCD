package com.example.pitstoppro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.example.pitstoppro.data.local.entity.PetrolStationEntity;

import java.util.List;

@Dao
public interface PetrolStationDao {
    @Query("SELECT * FROM petrol_stations ORDER BY name ASC")
    List<PetrolStationEntity> getAllStationsSync();

    @Query("SELECT * FROM petrol_stations WHERE place_id = :placeId LIMIT 1")
    PetrolStationEntity getByPlaceIdSync(String placeId);

    @Query("SELECT * FROM petrol_stations WHERE station_id = :stationId LIMIT 1")
    PetrolStationEntity getByIdSync(long stationId);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertAllIgnore(List<PetrolStationEntity> stations);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long upsertStation(PetrolStationEntity station);

    @Query("DELETE FROM petrol_stations")
    void deleteAllStations();
}
