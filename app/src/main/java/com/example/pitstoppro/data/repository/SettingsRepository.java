package com.example.pitstoppro.data.repository;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.pitstoppro.entity.PendingStationEvent;

/**
 * SharedPreferences-backed settings repository persisting active vehicle selection,
 * tracking/alert preferences, monitoring/station watch context, and display units across restarts.
 */
public class SettingsRepository {
    private static final String PREFS_NAME = "pitstop_pro_prefs";

    private static final String KEY_SELECTED_VEHICLE_ID = "selected_vehicle_id";
    private static final String KEY_AUTO_TRACKING = "auto_trip_tracking";
    private static final String KEY_MAINTENANCE_ALERTS = "maintenance_alerts";
    private static final String KEY_STATION_PROMPTS = "petrol_station_prompts";
    private static final String KEY_CURRENCY_UNIT = "currency_unit";
    private static final String KEY_DISTANCE_UNIT = "distance_unit";
    private static final String KEY_FUEL_VOLUME_UNIT = "fuel_volume_unit";
    private static final String KEY_ECONOMY_UNIT = "economy_unit";
    private static final String KEY_SNOOZED_STATIONS_PREFIX = "snooze_station_";

    private static final String KEY_MONITORING_STATE = "monitoring_state";
    private static final String KEY_MONITORING_VEHICLE_ID = "monitoring_vehicle_id";
    private static final String KEY_ACTIVE_TRIP_ID = "active_trip_id";
    private static final String KEY_CANDIDATE_TRIP_ID = "candidate_trip_id";
    private static final String KEY_LAST_ACCEPTED_LOC_TS = "last_accepted_loc_ts";
    private static final String KEY_PENDING_STATION_PLACE_ID = "pending_station_place_id";
    private static final String KEY_PENDING_STATION_NAME = "pending_station_name";
    private static final String KEY_PENDING_STATION_DWELL_MS = "pending_station_dwell_ms";
    private static final String KEY_PENDING_STATION_EVENT_ID = "pending_station_event_id";
    private static final String KEY_PENDING_STATION_DB_ID = "pending_station_db_id";
    private static final String KEY_PENDING_STATION_LAT_BITS = "pending_station_lat_bits";
    private static final String KEY_PENDING_STATION_LNG_BITS = "pending_station_lng_bits";
    private static final String KEY_PENDING_STATION_VEHICLE_ID = "pending_station_vehicle_id";
    private static final String KEY_PENDING_STATION_VEHICLE_NAME = "pending_station_vehicle_name";
    private static final String KEY_PENDING_STATION_TRIP_ID = "pending_station_trip_id";
    private static final String KEY_PENDING_STATION_SNOOZED = "pending_station_snoozed";
    private static final String KEY_STATION_WATCH_TRIP_ID = "station_watch_trip_id";
    private static final String KEY_STATION_WATCH_VEHICLE_ID = "station_watch_vehicle_id";
    private static final String KEY_STATION_WATCH_VEHICLE_NAME = "station_watch_vehicle_name";
    private static final String KEY_LAST_STATION_PROMPT_ID = "last_station_prompt_place_id";
    private static final String KEY_LAST_STATION_PROMPT_TS = "last_station_prompt_ts";
    private static final String KEY_PROVISIONAL_BUFFER_JSON = "provisional_buffer_json";

    private final SharedPreferences prefs;

    public SettingsRepository(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public long getSelectedVehicleId() {
        return prefs.getLong(KEY_SELECTED_VEHICLE_ID, -1L);
    }

    public void setSelectedVehicleId(long vehicleId) {
        prefs.edit().putLong(KEY_SELECTED_VEHICLE_ID, vehicleId).apply();
    }

    public boolean isAutoTripTracking() {
        return prefs.getBoolean(KEY_AUTO_TRACKING, false);
    }

    public void setAutoTripTracking(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_TRACKING, enabled).apply();
    }

    public boolean isMaintenanceAlerts() {
        return prefs.getBoolean(KEY_MAINTENANCE_ALERTS, true);
    }

    public void setMaintenanceAlerts(boolean enabled) {
        prefs.edit().putBoolean(KEY_MAINTENANCE_ALERTS, enabled).apply();
    }

    public boolean isPetrolStationPrompts() {
        return prefs.getBoolean(KEY_STATION_PROMPTS, true);
    }

    public void setPetrolStationPrompts(boolean enabled) {
        prefs.edit().putBoolean(KEY_STATION_PROMPTS, enabled).apply();
    }

    public String getCurrencyUnit() {
        return prefs.getString(KEY_CURRENCY_UNIT, "PKR");
    }

    public void setCurrencyUnit(String currency) {
        prefs.edit().putString(KEY_CURRENCY_UNIT, currency == null ? "PKR" : currency).apply();
    }

    public String getDistanceUnit() {
        return prefs.getString(KEY_DISTANCE_UNIT, "km");
    }

    public void setDistanceUnit(String unit) {
        prefs.edit().putString(KEY_DISTANCE_UNIT, unit == null ? "km" : unit).apply();
    }

    public String getFuelVolumeUnit() {
        return prefs.getString(KEY_FUEL_VOLUME_UNIT, "Litres");
    }

    public String getEconomyUnit() {
        return prefs.getString(KEY_ECONOMY_UNIT, "km/L");
    }

    public void snoozeStationPrompt(String placeId, long durationMillis) {
        if (placeId == null) return;
        prefs.edit()
                .putLong(KEY_SNOOZED_STATIONS_PREFIX + placeId, System.currentTimeMillis() + durationMillis)
                .apply();
    }

    public boolean isStationSnoozed(String placeId, long nowMillis) {
        if (placeId == null) return false;
        long until = prefs.getLong(KEY_SNOOZED_STATIONS_PREFIX + placeId, 0L);
        return nowMillis < until;
    }

    public String getMonitoringState() {
        return prefs.getString(KEY_MONITORING_STATE, "DISABLED");
    }

    public void setMonitoringState(String state) {
        prefs.edit().putString(KEY_MONITORING_STATE, state == null ? "DISABLED" : state).apply();
    }

    public long getMonitoringVehicleId() {
        return prefs.getLong(KEY_MONITORING_VEHICLE_ID, -1L);
    }

    public void setMonitoringVehicleId(long vehicleId) {
        prefs.edit().putLong(KEY_MONITORING_VEHICLE_ID, vehicleId).apply();
    }

    public long getActiveTripId() {
        return prefs.getLong(KEY_ACTIVE_TRIP_ID, -1L);
    }

    public void setActiveTripId(long tripId) {
        prefs.edit().putLong(KEY_ACTIVE_TRIP_ID, tripId).apply();
    }

    public long getCandidateTripId() {
        return prefs.getLong(KEY_CANDIDATE_TRIP_ID, -1L);
    }

    public void setCandidateTripId(long tripId) {
        prefs.edit().putLong(KEY_CANDIDATE_TRIP_ID, tripId).apply();
    }

    public long getLastAcceptedLocationTs() {
        return prefs.getLong(KEY_LAST_ACCEPTED_LOC_TS, 0L);
    }

    public void setLastAcceptedLocationTs(long ts) {
        prefs.edit().putLong(KEY_LAST_ACCEPTED_LOC_TS, ts).apply();
    }

    public String getPendingStationPlaceId() {
        return prefs.getString(KEY_PENDING_STATION_PLACE_ID, "");
    }

    public String getPendingStationName() {
        return prefs.getString(KEY_PENDING_STATION_NAME, "");
    }

    public long getPendingStationDwellStartMs() {
        return prefs.getLong(KEY_PENDING_STATION_DWELL_MS, -1L);
    }

    public void setPendingStationState(String placeId, String name, long dwellStartMs) {
        prefs.edit()
                .putString(KEY_PENDING_STATION_PLACE_ID, placeId == null ? "" : placeId)
                .putString(KEY_PENDING_STATION_NAME, name == null ? "" : name)
                .putLong(KEY_PENDING_STATION_DWELL_MS, dwellStartMs)
                .apply();
    }

    public void savePendingStationEvent(PendingStationEvent event) {
        if (event == null || !event.hasValidEvent()) {
            clearPendingStationEvent();
            return;
        }
        prefs.edit()
                .putString(KEY_PENDING_STATION_EVENT_ID, event.eventId)
                .putLong(KEY_PENDING_STATION_DB_ID, event.stationId != null ? event.stationId : -1L)
                .putString(KEY_PENDING_STATION_PLACE_ID, event.placeId)
                .putString(KEY_PENDING_STATION_NAME, event.stationName)
                .putLong(KEY_PENDING_STATION_LAT_BITS, Double.doubleToRawLongBits(event.latitude))
                .putLong(KEY_PENDING_STATION_LNG_BITS, Double.doubleToRawLongBits(event.longitude))
                .putLong(KEY_PENDING_STATION_VEHICLE_ID, event.vehicleId)
                .putString(KEY_PENDING_STATION_VEHICLE_NAME, event.vehicleName)
                .putLong(KEY_PENDING_STATION_TRIP_ID, event.tripId)
                .putLong(KEY_PENDING_STATION_DWELL_MS, event.detectedAtMs)
                .putBoolean(KEY_PENDING_STATION_SNOOZED, event.snoozed)
                .commit();
    }

    public PendingStationEvent getPendingStationEvent() {
        String placeId = prefs.getString(KEY_PENDING_STATION_PLACE_ID, "");
        if (placeId == null || placeId.trim().isEmpty()) {
            return null;
        }
        long dbIdRaw = prefs.getLong(KEY_PENDING_STATION_DB_ID, -1L);
        Long dbId = dbIdRaw > 0 ? dbIdRaw : null;
        double lat = prefs.contains(KEY_PENDING_STATION_LAT_BITS)
                ? Double.longBitsToDouble(prefs.getLong(KEY_PENDING_STATION_LAT_BITS, 0L)) : 0.0;
        double lng = prefs.contains(KEY_PENDING_STATION_LNG_BITS)
                ? Double.longBitsToDouble(prefs.getLong(KEY_PENDING_STATION_LNG_BITS, 0L)) : 0.0;
        return new PendingStationEvent(
                prefs.getString(KEY_PENDING_STATION_EVENT_ID, ""),
                dbId,
                placeId,
                prefs.getString(KEY_PENDING_STATION_NAME, ""),
                lat,
                lng,
                prefs.getLong(KEY_PENDING_STATION_VEHICLE_ID, -1L),
                prefs.getString(KEY_PENDING_STATION_VEHICLE_NAME, ""),
                prefs.getLong(KEY_PENDING_STATION_TRIP_ID, -1L),
                prefs.getLong(KEY_PENDING_STATION_DWELL_MS, -1L),
                prefs.getBoolean(KEY_PENDING_STATION_SNOOZED, false));
    }

    public void markPendingStationSnoozed(String placeId, boolean snoozed) {
        PendingStationEvent current = getPendingStationEvent();
        if (current == null) return;
        if (placeId != null && !placeId.isEmpty() && !placeId.equals(current.placeId)) return;
        prefs.edit().putBoolean(KEY_PENDING_STATION_SNOOZED, snoozed).commit();
    }

    public void clearPendingStationEvent() {
        prefs.edit()
                .remove(KEY_PENDING_STATION_EVENT_ID)
                .remove(KEY_PENDING_STATION_DB_ID)
                .remove(KEY_PENDING_STATION_PLACE_ID)
                .remove(KEY_PENDING_STATION_NAME)
                .remove(KEY_PENDING_STATION_LAT_BITS)
                .remove(KEY_PENDING_STATION_LNG_BITS)
                .remove(KEY_PENDING_STATION_VEHICLE_ID)
                .remove(KEY_PENDING_STATION_VEHICLE_NAME)
                .remove(KEY_PENDING_STATION_TRIP_ID)
                .remove(KEY_PENDING_STATION_DWELL_MS)
                .remove(KEY_PENDING_STATION_SNOOZED)
                .commit();
    }

    public void clearPendingStationState() {
        clearPendingStationEvent();
    }

    public void setStationWatchContext(long tripId, long vehicleId, String vehicleName) {
        prefs.edit()
                .putLong(KEY_STATION_WATCH_TRIP_ID, tripId)
                .putLong(KEY_STATION_WATCH_VEHICLE_ID, vehicleId)
                .putString(KEY_STATION_WATCH_VEHICLE_NAME, vehicleName == null ? "" : vehicleName)
                .commit();
    }

    public long getStationWatchTripId() {
        return prefs.getLong(KEY_STATION_WATCH_TRIP_ID, -1L);
    }

    public long getStationWatchVehicleId() {
        return prefs.getLong(KEY_STATION_WATCH_VEHICLE_ID, -1L);
    }

    public String getStationWatchVehicleName() {
        return prefs.getString(KEY_STATION_WATCH_VEHICLE_NAME, "");
    }

    public void clearStationWatchContext() {
        prefs.edit()
                .remove(KEY_STATION_WATCH_TRIP_ID)
                .remove(KEY_STATION_WATCH_VEHICLE_ID)
                .remove(KEY_STATION_WATCH_VEHICLE_NAME)
                .commit();
    }

    public String getLastStationPromptPlaceId() {
        return prefs.getString(KEY_LAST_STATION_PROMPT_ID, "");
    }

    public long getLastStationPromptTs() {
        return prefs.getLong(KEY_LAST_STATION_PROMPT_TS, 0L);
    }

    public void setLastStationPrompt(String placeId, long tsMs) {
        prefs.edit()
                .putString(KEY_LAST_STATION_PROMPT_ID, placeId == null ? "" : placeId)
                .putLong(KEY_LAST_STATION_PROMPT_TS, tsMs)
                .apply();
    }

    public String getProvisionalBufferJson() {
        return prefs.getString(KEY_PROVISIONAL_BUFFER_JSON, "");
    }

    public void setProvisionalBufferJson(String json) {
        prefs.edit().putString(KEY_PROVISIONAL_BUFFER_JSON, json == null ? "" : json).apply();
    }

    /**
     * Clears transient tracking, station-prompt, and provisional runtime keys while preserving
     * durable user preferences (selected vehicle, units, toggles) in case a pre-commit restore fails.
     */
    public void clearTransientRuntimeState() {
        prefs.edit()
                .remove(KEY_MONITORING_STATE)
                .remove(KEY_MONITORING_VEHICLE_ID)
                .remove(KEY_ACTIVE_TRIP_ID)
                .remove(KEY_CANDIDATE_TRIP_ID)
                .remove(KEY_LAST_ACCEPTED_LOC_TS)
                .remove(KEY_LAST_STATION_PROMPT_ID)
                .remove(KEY_LAST_STATION_PROMPT_TS)
                .remove(KEY_PROVISIONAL_BUFFER_JSON)
                .commit();
        clearPendingStationEvent();
        clearStationWatchContext();
    }

    public void clearAll() {
        prefs.edit().clear().commit();
    }
}
