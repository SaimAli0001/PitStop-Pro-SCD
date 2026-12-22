package com.example.pitstoppro.data;

/**
 * In-memory UI presentation state for Settings controls.
 * All tracking and permission flags default to false until real Android permission/service integrations exist.
 */
public class AppPreferencesState {
    private boolean autoTripTracking = false;
    private boolean locationPermissionGranted = false;
    private boolean activityRecognitionGranted = false;
    private boolean petrolStationPrompts = false;
    private boolean maintenanceAlerts = false;
    private boolean headsUpPreview = false;

    /** Returns whether automatic trip tracking is enabled. */
    public boolean isAutoTripTracking() { return autoTripTracking; }
    /** Sets whether automatic trip tracking is enabled. */
    public void setAutoTripTracking(boolean autoTripTracking) { this.autoTripTracking = autoTripTracking; }
    /** Returns whether location permission is marked as granted in UI state. */
    public boolean isLocationPermissionGranted() { return locationPermissionGranted; }
    /** Sets whether location permission is marked as granted in UI state. */
    public void setLocationPermissionGranted(boolean locationPermissionGranted) { this.locationPermissionGranted = locationPermissionGranted; }
    /** Returns whether activity recognition permission is marked as granted in UI state. */
    public boolean isActivityRecognitionGranted() { return activityRecognitionGranted; }
    /** Sets whether activity recognition permission is marked as granted in UI state. */
    public void setActivityRecognitionGranted(boolean activityRecognitionGranted) { this.activityRecognitionGranted = activityRecognitionGranted; }
    /** Returns whether petrol station prompts are enabled. */
    public boolean isPetrolStationPrompts() { return petrolStationPrompts; }
    /** Sets whether petrol station prompts are enabled. */
    public void setPetrolStationPrompts(boolean petrolStationPrompts) { this.petrolStationPrompts = petrolStationPrompts; }
    /** Returns whether maintenance alerts are enabled. */
    public boolean isMaintenanceAlerts() { return maintenanceAlerts; }
    /** Sets whether maintenance alerts are enabled. */
    public void setMaintenanceAlerts(boolean maintenanceAlerts) { this.maintenanceAlerts = maintenanceAlerts; }
    /** Returns whether heads-up notification previews are enabled. */
    public boolean isHeadsUpPreview() { return headsUpPreview; }
    /** Sets whether heads-up notification previews are enabled. */
    public void setHeadsUpPreview(boolean headsUpPreview) { this.headsUpPreview = headsUpPreview; }

    /** Resets all tracking, permission, and notification flags to {@code false}. */
    public void reset() {
        autoTripTracking = false;
        locationPermissionGranted = false;
        activityRecognitionGranted = false;
        petrolStationPrompts = false;
        maintenanceAlerts = false;
        headsUpPreview = false;
    }
}
