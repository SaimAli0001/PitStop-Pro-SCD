package com.example.pitstoppro.data.local.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.math.BigDecimal;

@Entity(
        tableName = "petrol_stations",
        indices = {@Index(value = {"place_id"}, unique = true)}
)
public class PetrolStationEntity {
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "station_id")
    public long stationId;

    @ColumnInfo(name = "place_id")
    public String placeId;

    @ColumnInfo(name = "name")
    public String name;

    @ColumnInfo(name = "latitude")
    public double latitude;

    @ColumnInfo(name = "longitude")
    public double longitude;

    @ColumnInfo(name = "address")
    public String address;

    @ColumnInfo(name = "last_known_price_pkr")
    public BigDecimal lastKnownPricePkr;
}
