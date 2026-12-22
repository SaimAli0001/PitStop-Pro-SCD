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

    /**
     * Opens the private {@code pitstop_pro_prefs} {@link SharedPreferences} store using the
     * application context.
     *
     * @param context application or activity context
     */
    public SettingsRepository(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /**
     * Returns the persisted selected vehicle ID, or {@code -1} if none is selected.
     *
     * @return selected vehicle ID or {@code -1L}
     */
    public long getSelectedVehicleId() {
        return prefs.getLong(KEY_SELECTED_VEHICLE_ID, -1L);
    }

    /**
     * Persists the selected vehicle ID asynchronously via {@code apply()}.
     *
     * @param vehicleId vehicle ID to select
     */
    public void setSelectedVehicleId(long vehicleId) {
        prefs.edit().putLong(KEY_SELECTED_VEHICLE_ID, vehicleId).apply();
    }

    /**
     * Returns whether automatic trip tracking is enabled (defaults to {@code false}).
     *
     * @return {@code true} if automatic trip tracking is enabled
     */
    public boolean isAutoTripTracking() {
        return prefs.getBoolean(KEY_AUTO_TRACKING, false);
    }

    /**
     * Persists the automatic trip tracking preference asynchronously via {@code apply()}.
     *
     * @param enabled {@code true} to enable automatic trip tracking
     */
    public void setAutoTripTracking(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_TRACKING, enabled).apply();
    }

    /**
     * Returns whether maintenance alert notifications are enabled (defaults to {@code true}).
     *
     * @return {@code true} if maintenance alerts are enabled
     */
    public boolean isMaintenanceAlerts() {
        return prefs.getBoolean(KEY_MAINTENANCE_ALERTS, true);
    }

    /**
     * Persists the maintenance alert preference asynchronously via {@code apply()}.
     *
     * @param enabled {@code true} to enable maintenance alerts
     */
    public void setMaintenanceAlerts(boolean enabled) {
        prefs.edit().putBoolean(KEY_MAINTENANCE_ALERTS, enabled).apply();
    }

    /**
     * Returns whether petrol station fill-up prompts are enabled (defaults to {@code true}).
     *
     * @return {@code true} if station prompts are enabled
     */
    public boolean isPetrolStationPrompts() {
        return prefs.getBoolean(KEY_STATION_PROMPTS, true);
    }

    /**
     * Persists the petrol station prompt preference asynchronously via {@code apply()}.
     *
     * @param enabled {@code true} to enable station prompts
     */
    public void setPetrolStationPrompts(boolean enabled) {
        prefs.edit().putBoolean(KEY_STATION_PROMPTS, enabled).apply();
    }

    /**
     * Returns the configured display currency code (defaults to {@code "PKR"}).
     *
     * @return currency unit code
     */
    public String getCurrencyUnit() {
        return prefs.getString(KEY_CURRENCY_UNIT, "PKR");
    }

    /**
     * Persists the display currency code asynchronously via {@code apply()}, defaulting {@code null}
     * to {@code "PKR"}.
     *
     * @param currency currency unit code, or {@code null} for {@code "PKR"}
     */
    public void setCurrencyUnit(String currency) {
        prefs.edit().putString(KEY_CURRENCY_UNIT, currency == null ? "PKR" : currency).apply();
    }

    /**
     * Returns the configured distance unit label (defaults to {@code "km"}).
     *
     * @return distance unit label
     */
    public String getDistanceUnit() {
        return prefs.getString(KEY_DISTANCE_UNIT, "km");
    }

    /**
     * Persists the distance unit label asynchronously via {@code apply()}, defaulting {@code null}
     * to {@code "km"}.
     *
     * @param unit distance unit label, or {@code null} for {@code "km"}
     */
    public void setDistanceUnit(String unit) {
        prefs.edit().putString(KEY_DISTANCE_UNIT, unit == null ? "km" : unit).apply();
    }

    /**
     * Returns the configured fuel volume unit label (defaults to {@code "Litres"}).
     *
     * @return fuel volume unit label
     */
    public String getFuelVolumeUnit() {
        return prefs.getString(KEY_FUEL_VOLUME_UNIT, "Litres");
    }

    /**
     * Returns the configured fuel economy unit label (defaults to {@code "km/L"}).
     *
     * @return economy unit label
     */
    public String getEconomyUnit() {
        return prefs.getString(KEY_ECONOMY_UNIT, "km/L");
    }

    /**
     * Snoozes future prompts for {@code placeId} until {@code durationMillis} from now using
     * {@code apply()}; no-op if {@code placeId} is {@code null}.
     *
     * @param placeId petrol station place identifier
     * @param durationMillis snooze duration in milliseconds
     */
    public void snoozeStationPrompt(String placeId, long durationMillis) {
        if (placeId == null) return;
        prefs.edit()
                .putLong(KEY_SNOOZED_STATIONS_PREFIX + placeId, System.currentTimeMillis() + durationMillis)
                .apply();
    }

    /**
     * Returns whether prompts for {@code placeId} are still snoozed at {@code nowMillis}.
     *
     * @param placeId petrol station place identifier
     * @param nowMillis current epoch timestamp in milliseconds
     * @return {@code true} if {@code nowMillis} is before the stored snooze expiry
     */
    public boolean isStationSnoozed(String placeId, long nowMillis) {
        if (placeId == null) return false;
        long until = prefs.getLong(KEY_SNOOZED_STATIONS_PREFIX + placeId, 0L);
        return nowMillis < until;
    }

    /**
     * Returns the persisted trip monitoring state string (defaults to {@code "DISABLED"}).
     *
     * @return monitoring state name
     */
    public String getMonitoringState() {
        return prefs.getString(KEY_MONITORING_STATE, "DISABLED");
    }

    /**
     * Persists the trip monitoring state asynchronously via {@code apply()}, defaulting {@code null}
     * to {@code "DISABLED"}.
     *
     * @param state monitoring state name, or {@code null} for {@code "DISABLED"}
     */
    public void setMonitoringState(String state) {
        prefs.edit().putString(KEY_MONITORING_STATE, state == null ? "DISABLED" : state).apply();
    }

    /**
     * Returns the vehicle ID currently associated with monitoring, or {@code -1} if unset.
     *
     * @return monitoring vehicle ID or {@code -1L}
     */
    public long getMonitoringVehicleId() {
        return prefs.getLong(KEY_MONITORING_VEHICLE_ID, -1L);
    }

    /**
     * Persists the monitoring vehicle ID asynchronously via {@code apply()}.
     *
     * @param vehicleId vehicle ID being monitored
     */
    public void setMonitoringVehicleId(long vehicleId) {
        prefs.edit().putLong(KEY_MONITORING_VEHICLE_ID, vehicleId).apply();
    }

    /**
     * Returns the persisted active trip ID, or {@code -1} if no trip is active.
     *
     * @return active trip ID or {@code -1L}
     */
    public long getActiveTripId() {
        return prefs.getLong(KEY_ACTIVE_TRIP_ID, -1L);
    }

    /**
     * Persists the active trip ID asynchronously via {@code apply()}.
     *
     * @param tripId active trip ID or {@code -1L} to clear
     */
    public void setActiveTripId(long tripId) {
        prefs.edit().putLong(KEY_ACTIVE_TRIP_ID, tripId).apply();
    }

    /**
     * Returns the persisted candidate trip ID, or {@code -1} if none is pending.
     *
     * @return candidate trip ID or {@code -1L}
     */
    public long getCandidateTripId() {
        return prefs.getLong(KEY_CANDIDATE_TRIP_ID, -1L);
    }

    /**
     * Persists the candidate trip ID asynchronously via {@code apply()}.
     *
     * @param tripId candidate trip ID or {@code -1L} to clear
     */
    public void setCandidateTripId(long tripId) {
        prefs.edit().putLong(KEY_CANDIDATE_TRIP_ID, tripId).apply();
    }

    /**
     * Returns the epoch timestamp of the last accepted GPS location sample, or {@code 0}.
     *
     * @return last accepted location timestamp in milliseconds
     */
    public long getLastAcceptedLocationTs() {
        return prefs.getLong(KEY_LAST_ACCEPTED_LOC_TS, 0L);
    }

    /**
     * Persists the last accepted GPS location timestamp asynchronously via {@code apply()}.
     *
     * @param ts epoch timestamp in milliseconds
     */
    public void setLastAcceptedLocationTs(long ts) {
        prefs.edit().putLong(KEY_LAST_ACCEPTED_LOC_TS, ts).apply();
    }

    /**
     * Returns the pending station place ID, or an empty string if unset.
     *
     * @return pending station place ID
     */
    public String getPendingStationPlaceId() {
        return prefs.getString(KEY_PENDING_STATION_PLACE_ID, "");
    }

    /**
     * Returns the pending station display name, or an empty string if unset.
     *
     * @return pending station name
     */
    public String getPendingStationName() {
        return prefs.getString(KEY_PENDING_STATION_NAME, "");
    }

    /**
     * Returns the epoch timestamp when dwell detection began at the pending station, or {@code -1}.
     *
     * @return dwell start timestamp in milliseconds or {@code -1L}
     */
    public long getPendingStationDwellStartMs() {
        return prefs.getLong(KEY_PENDING_STATION_DWELL_MS, -1L);
    }

    /**
     * Persists basic pending station dwell fields asynchronously via {@code apply()}.
     *
     * @param placeId station place ID (null normalized to empty string)
     * @param name station display name (null normalized to empty string)
     * @param dwellStartMs dwell start epoch timestamp in milliseconds
     */
    public void setPendingStationState(String placeId, String name, long dwellStartMs) {
        prefs.edit()
                .putString(KEY_PENDING_STATION_PLACE_ID, placeId == null ? "" : placeId)
                .putString(KEY_PENDING_STATION_NAME, name == null ? "" : name)
                .putLong(KEY_PENDING_STATION_DWELL_MS, dwellStartMs)
                .apply();
    }

    /**
     * Synchronously commits a full {@link PendingStationEvent} snapshot via {@code commit()},
     * or clears the stored event if {@code event} is {@code null} or invalid.
     *
     * @param event pending station event to persist, or {@code null} to clear
     */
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

    /**
     * Reconstructs the persisted {@link PendingStationEvent}, or returns {@code null} when no
     * pending station place ID is stored.
     *
     * @return persisted event snapshot, or {@code null}
     */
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

    /**
     * Synchronously updates the snoozed flag on the currently stored pending station event if it
     * matches {@code placeId} (or when {@code placeId} is null/empty).
     *
     * @param placeId optional place ID guard
     * @param snoozed new snoozed flag value
     */
    public void markPendingStationSnoozed(String placeId, boolean snoozed) {
        PendingStationEvent current = getPendingStationEvent();
        if (current == null) return;
        if (placeId != null && !placeId.isEmpty() && !placeId.equals(current.placeId)) return;
        prefs.edit().putBoolean(KEY_PENDING_STATION_SNOOZED, snoozed).commit();
    }

    /**
     * Synchronously removes all persisted pending station event keys via {@code commit()}.
     */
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

    /**
     * Alias for {@link #clearPendingStationEvent()}.
     */
    public void clearPendingStationState() {
        clearPendingStationEvent();
    }

    /**
     * Synchronously persists the active station-watch trip and vehicle context via {@code commit()}.
     *
     * @param tripId associated trip ID
     * @param vehicleId associated vehicle ID
     * @param vehicleName vehicle display name (null normalized to empty string)
     */
    public void setStationWatchContext(long tripId, long vehicleId, String vehicleName) {
        prefs.edit()
                .putLong(KEY_STATION_WATCH_TRIP_ID, tripId)
                .putLong(KEY_STATION_WATCH_VEHICLE_ID, vehicleId)
                .putString(KEY_STATION_WATCH_VEHICLE_NAME, vehicleName == null ? "" : vehicleName)
                .commit();
    }

    /**
     * Returns the station-watch trip ID, or {@code -1} if unset.
     *
     * @return trip ID or {@code -1L}
     */
    public long getStationWatchTripId() {
        return prefs.getLong(KEY_STATION_WATCH_TRIP_ID, -1L);
    }

    /**
     * Returns the station-watch vehicle ID, or {@code -1} if unset.
     *
     * @return vehicle ID or {@code -1L}
     */
    public long getStationWatchVehicleId() {
        return prefs.getLong(KEY_STATION_WATCH_VEHICLE_ID, -1L);
    }

    /**
     * Returns the station-watch vehicle display name, or an empty string if unset.
     *
     * @return vehicle display name
     */
    public String getStationWatchVehicleName() {
        return prefs.getString(KEY_STATION_WATCH_VEHICLE_NAME, "");
    }

    /**
     * Synchronously removes the persisted station-watch context keys via {@code commit()}.
     */
    public void clearStationWatchContext() {
        prefs.edit()
                .remove(KEY_STATION_WATCH_TRIP_ID)
                .remove(KEY_STATION_WATCH_VEHICLE_ID)
                .remove(KEY_STATION_WATCH_VEHICLE_NAME)
                .commit();
    }

    /**
     * Returns the place ID of the last shown station prompt, or an empty string if none.
     *
     * @return last prompted station place ID
     */
    public String getLastStationPromptPlaceId() {
        return prefs.getString(KEY_LAST_STATION_PROMPT_ID, "");
    }

    /**
     * Returns the epoch timestamp of the last shown station prompt, or {@code 0}.
     *
     * @return last prompt timestamp in milliseconds
     */
    public long getLastStationPromptTs() {
        return prefs.getLong(KEY_LAST_STATION_PROMPT_TS, 0L);
    }

    /**
     * Persists the last station prompt place ID and timestamp asynchronously via {@code apply()}.
     *
     * @param placeId station place ID (null normalized to empty string)
     * @param tsMs prompt epoch timestamp in milliseconds
     */
    public void setLastStationPrompt(String placeId, long tsMs) {
        prefs.edit()
                .putString(KEY_LAST_STATION_PROMPT_ID, placeId == null ? "" : placeId)
                .putLong(KEY_LAST_STATION_PROMPT_TS, tsMs)
                .apply();
    }

    /**
     * Returns the serialized provisional GPS trip buffer JSON, or an empty string if unset.
     *
     * @return provisional buffer JSON string
     */
    public String getProvisionalBufferJson() {
        return prefs.getString(KEY_PROVISIONAL_BUFFER_JSON, "");
    }

    /**
     * Persists the serialized provisional GPS trip buffer JSON asynchronously via {@code apply()}.
     *
     * @param json serialized JSON string (null normalized to empty string)
     */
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

    /**
     * Synchronously removes every key in the {@code pitstop_pro_prefs} preferences store via
     * {@code commit()}.
     */
    public void clearAll() {
        prefs.edit().clear().commit();
    }
}
