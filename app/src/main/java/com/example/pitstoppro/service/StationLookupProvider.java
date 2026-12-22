package com.example.pitstoppro.service;

import androidx.annotation.Nullable;

/**
 * Abstraction for nearby petrol station lookup during GPS tracking.
 * Supports live Google Places Nearby Search (New) with local dataset fallback
 * when API credentials are unavailable.
 */
public interface StationLookupProvider {
    /**
     * Immutable metadata snapshot describing a discovered petrol station and its distance from a query point.
     */
    final class StationInfo {
        public final String placeId;
        public final String name;
        public final String brand;
        public final double latitude;
        public final double longitude;
        public final String city;
        public final double distanceMeters;
        public final String address;

        /**
         * Creates a station record using {@code city} as the default address.
         *
         * @param placeId unique station identifier
         * @param name station display name
         * @param brand fuel brand label
         * @param latitude WGS84 latitude in degrees
         * @param longitude WGS84 longitude in degrees
         * @param city city name
         * @param distanceMeters distance from the query location in meters
         */
        public StationInfo(String placeId, String name, String brand,
                           double latitude, double longitude, String city, double distanceMeters) {
            this(placeId, name, brand, latitude, longitude, city, distanceMeters, city);
        }

        /**
         * Creates a station record with an explicit street address.
         *
         * @param placeId unique station identifier
         * @param name station display name
         * @param brand fuel brand label
         * @param latitude WGS84 latitude in degrees
         * @param longitude WGS84 longitude in degrees
         * @param city city name
         * @param distanceMeters distance from the query location in meters
         * @param address street address ({@code null} normalized to empty string)
         */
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

    /**
     * Finds the nearest petrol station within {@code radiusMeters} of the specified coordinates.
     *
     * @param latitude query latitude in degrees
     * @param longitude query longitude in degrees
     * @param radiusMeters maximum search radius in meters
     * @return closest {@link StationInfo}, or {@code null} if none match
     */
    @Nullable
    StationInfo findNearestStation(double latitude, double longitude, double radiusMeters);

    /**
     * Returns the human-readable name describing the active station data source.
     *
     * @return provider display name
     */
    default String getProviderName() {
        return getClass().getSimpleName();
    }

    /**
     * Indicates whether a live remote station lookup API is configured for this provider.
     *
     * @return {@code true} if live lookups are enabled; {@code false} for local-only providers
     */
    default boolean isLiveApiConfigured() {
        return false;
    }

    /**
     * Returns a short status string describing the outcome of the most recent station lookup.
     *
     * @return human-readable lookup status
     */
    default String getLastLookupStatus() {
        return "Local dataset";
    }

    /**
     * Returns the number of stations currently held in this provider's in-memory cache.
     *
     * @return cached station count
     */
    default int getCachedStationCount() {
        return 0;
    }

    /**
     * Optionally triggers an asynchronous refresh of nearby stations around the given coordinates.
     *
     * @param latitude center latitude in degrees
     * @param longitude center longitude in degrees
     * @param radiusMeters search radius in meters
     * @param nowMillis current epoch timestamp in milliseconds
     */
    default void refreshNearbyStationsAsync(double latitude, double longitude,
                                            double radiusMeters, long nowMillis) {
        // Optional asynchronous network refresh for live API providers.
    }
}
