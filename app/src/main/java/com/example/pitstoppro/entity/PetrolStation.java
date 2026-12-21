package com.example.pitstoppro.entity;

import com.example.pitstoppro.utils.GeoUtils;

/** Petrol station entity used for station dwell detection and fuel prefill. */
public class PetrolStation {
    private String placeId;
    private String name;
    private double latitude;
    private double longitude;
    private String address;

    public PetrolStation(String placeId, String name, double latitude, double longitude, String address) {
        this.placeId = placeId;
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
        this.address = address;
    }

    public double distanceFrom(double lat, double lng) {
        return GeoUtils.haversineMeters(this.latitude, this.longitude, lat, lng);
    }

    public String getPlaceId() { return placeId; }
    public String getName() { return name; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public String getAddress() { return address; }
}
