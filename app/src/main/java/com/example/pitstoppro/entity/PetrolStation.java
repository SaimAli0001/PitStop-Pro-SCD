package com.example.pitstoppro.entity;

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
        double dLat = Math.toRadians(lat - this.latitude);
        double dLon = Math.toRadians(lng - this.longitude);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(this.latitude)) * Math.cos(Math.toRadians(lat))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 6371000.0 * 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
    }

    public String getPlaceId() { return placeId; }
    public String getName() { return name; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public String getAddress() { return address; }
}
