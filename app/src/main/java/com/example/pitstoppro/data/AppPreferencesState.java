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

    public boolean isAutoTripTracking() { return autoTripTracking; }
    public void setAutoTripTracking(boolean autoTripTracking) { this.autoTripTracking = autoTripTracking; }
    public boolean isLocationPermissionGranted() { return locationPermissionGranted; }
    public void setLocationPermissionGranted(boolean locationPermissionGranted) { this.locationPermissionGranted = locationPermissionGranted; }
    public boolean isActivityRecognitionGranted() { return activityRecognitionGranted; }
    public void setActivityRecognitionGranted(boolean activityRecognitionGranted) { this.activityRecognitionGranted = activityRecognitionGranted; }
    public boolean isPetrolStationPrompts() { return petrolStationPrompts; }
    public void setPetrolStationPrompts(boolean petrolStationPrompts) { this.petrolStationPrompts = petrolStationPrompts; }
    public boolean isMaintenanceAlerts() { return maintenanceAlerts; }
    public void setMaintenanceAlerts(boolean maintenanceAlerts) { this.maintenanceAlerts = maintenanceAlerts; }
    public boolean isHeadsUpPreview() { return headsUpPreview; }
    public void setHeadsUpPreview(boolean headsUpPreview) { this.headsUpPreview = headsUpPreview; }

    public void reset() {
        autoTripTracking = false;
        locationPermissionGranted = false;
        activityRecognitionGranted = false;
        petrolStationPrompts = false;
        maintenanceAlerts = false;
        headsUpPreview = false;
    }
}
