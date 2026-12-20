package com.example.pitstoppro.service;

import androidx.annotation.Nullable;

/**
 * Abstraction for nearby petrol station lookup during GPS tracking.
 * Supports live Google Places Nearby Search (New) with local dataset fallback
 * when API credentials are unavailable.
 */
public interface StationLookupProvider {
    final class StationInfo {
        public final String placeId;
        public final String name;
        public final String brand;
        public final double latitude;
        public final double longitude;
        public final String city;
        public final double distanceMeters;
        public final String address;

        public StationInfo(String placeId, String name, String brand,
                           double latitude, double longitude, String city, double distanceMeters) {
            this(placeId, name, brand, latitude, longitude, city, distanceMeters, city);
        }

        public StationInfo(String placeId, String name, String brand,
                           double latitude, double longitude, String city,
                           double distanceMeters, String address) {
            this.placeId = placeId;
            this.name = name;
            this.brand = brand;
            this.latitude = latitude;
            this.longitude = longitude;
            this.city = city;
            this.distanceMeters = distanceMeters;
            this.address = address != null ? address : "";
        }
    }

    @Nullable
    StationInfo findNearestStation(double latitude, double longitude, double radiusMeters);

    default String getProviderName() {
        return getClass().getSimpleName();
    }

    default boolean isLiveApiConfigured() {
        return false;
    }

    default String getLastLookupStatus() {
        return "Local dataset";
    }

    default int getCachedStationCount() {
        return 0;
    }

    default void refreshNearbyStationsAsync(double latitude, double longitude,
                                            double radiusMeters, long nowMillis) {
        // Optional asynchronous network refresh for live API providers.
    }
}
