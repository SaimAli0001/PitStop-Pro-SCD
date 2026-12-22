package com.example.pitstoppro.service;

import androidx.annotation.Nullable;

import com.example.pitstoppro.control.LocationSampleFilter;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Local configurable dataset of Pakistani fuel stations (PSO, Shell, Total Parco, Attock, Hascol)
 * used for offline-capable station dwell detection when no Google Places API key is configured.
 */
public class LocalStationDatasetProvider implements StationLookupProvider {
    private final List<StationInfo> stations = new CopyOnWriteArrayList<>();

    /**
     * Creates a provider pre-populated with reference fuel stations across Islamabad, Rawalpindi,
     * Lahore, and Karachi.
     */
    public LocalStationDatasetProvider() {
        // Major Islamabad / Rawalpindi / Lahore / Karachi reference coordinates (configurable at runtime).
        registerStation("local_isb_pso_f7", "PSO F-7 Markaz", "PSO", 33.7215, 73.0561, "Islamabad");
        registerStation("local_isb_shell_blue", "Shell Blue Area", "Shell", 33.7112, 73.0638, "Islamabad");
        registerStation("local_isb_total_g9", "Total Parco G-9", "Total Parco", 33.6883, 73.0338, "Islamabad");
        registerStation("local_isb_pso_f10", "PSO F-10 Markaz", "PSO", 33.6967, 73.0124, "Islamabad");
        registerStation("local_rwp_attock_saddar", "Attock Petroleum Saddar", "Attock", 33.5973, 73.0479, "Rawalpindi");
        registerStation("local_lhr_pso_gulberg", "PSO Main Boulevard Gulberg", "PSO", 31.5150, 74.3487, "Lahore");
        registerStation("local_lhr_shell_dha", "Shell DHA Phase 5", "Shell", 31.4622, 74.4090, "Lahore");
        registerStation("local_lhr_total_jt", "Total Parco Johar Town", "Total Parco", 31.4697, 74.2728, "Lahore");
        registerStation("local_khi_pso_clifton", "PSO Clifton Block 5", "PSO", 24.8138, 67.0299, "Karachi");
        registerStation("local_khi_shell_sef", "Shell Shahrah-e-Faisal", "Shell", 24.8648, 67.0746, "Karachi");
        registerStation("local_khi_hascol_naz", "Hascol Nazimabad", "Hascol", 24.9180, 67.0320, "Karachi");
    }

    /**
     * Creates a provider initialized with the supplied custom stations instead of the built-in dataset.
     *
     * @param customStations initial station entries to add, or {@code null} for an empty provider
     */
    public LocalStationDatasetProvider(List<StationInfo> customStations) {
        if (customStations != null) {
            stations.addAll(customStations);
        }
    }

    /**
     * Appends a fuel station entry to the in-memory dataset with zero initial distance.
     *
     * @param placeId unique station identifier
     * @param name display name of the station
     * @param brand fuel brand label
     * @param latitude WGS84 latitude in degrees
     * @param longitude WGS84 longitude in degrees
     * @param city city name
     */
    public void registerStation(String placeId, String name, String brand,
                                double latitude, double longitude, String city) {
        stations.add(new StationInfo(placeId, name, brand, latitude, longitude, city, 0.0));
    }

    /**
     * Returns a snapshot copy of all configured fuel stations in this provider.
     *
     * @return list of configured {@link StationInfo} records
     */
    public List<StationInfo> getConfiguredStations() {
        return new ArrayList<>(stations);
    }

    /**
     * Returns the closest configured station within {@code radiusMeters} using haversine distance,
     * populated with the computed distance in meters.
     *
     * @param latitude query latitude in degrees
     * @param longitude query longitude in degrees
     * @param radiusMeters maximum search radius in meters
     * @return nearest matching {@link StationInfo}, or {@code null} if none lie within the radius
     */
    @Nullable
    @Override
    public StationInfo findNearestStation(double latitude, double longitude, double radiusMeters) {
        StationInfo best = null;
        double bestDistMeters = Double.MAX_VALUE;
        for (StationInfo s : stations) {
            double distMeters = LocationSampleFilter.haversineKm(latitude, longitude, s.latitude, s.longitude) * 1000.0;
            if (distMeters <= radiusMeters && distMeters < bestDistMeters) {
                bestDistMeters = distMeters;
                best = new StationInfo(s.placeId, s.name, s.brand, s.latitude, s.longitude, s.city, distMeters);
            }
        }
        return best;
    }
}
