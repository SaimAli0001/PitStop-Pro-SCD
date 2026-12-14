package com.example.pitstoppro.control;

/**
 * Centralized, pure-Java state machine controlling PitStop Pro's continuous automatic
 * monitoring, GPS power profiles, station watch protection, and OS process-recreation recovery.
 */
public class TrackingStateMachine {
    public enum MonitoringState {
        DISABLED,
        IDLE_MONITORING,
        VEHICLE_CANDIDATE,
        PROVISIONAL_TRIP,
        CONFIRMED_TRIP,
        VEHICLE_STATIONARY,
        STATION_WATCH
    }

    public enum GpsPowerProfile {
        NONE,
        LOW_POWER_IDLE,
        STATIONARY_WATCH,
        HIGH_ACCURACY_ACTIVE
    }

    private MonitoringState state = MonitoringState.DISABLED;
    private MonitoringState preStationState = MonitoringState.VEHICLE_STATIONARY;

    public synchronized MonitoringState getState() {
        return state;
    }

    public synchronized boolean isMonitoringEnabled() {
        return state != MonitoringState.DISABLED;
    }

    public synchronized boolean shouldServiceRemainAlive() {
        return state != MonitoringState.DISABLED;
    }

    public synchronized boolean isStationWatchActive() {
        return state == MonitoringState.STATION_WATCH;
    }

    public synchronized boolean shouldAllowIdleDowngrade() {
        return state == MonitoringState.VEHICLE_STATIONARY;
    }

    public synchronized GpsPowerProfile getPowerProfile() {
        switch (state) {
            case IDLE_MONITORING:
                return GpsPowerProfile.LOW_POWER_IDLE;
            case VEHICLE_STATIONARY:
                return GpsPowerProfile.STATIONARY_WATCH;
            case VEHICLE_CANDIDATE:
            case PROVISIONAL_TRIP:
            case CONFIRMED_TRIP:
            case STATION_WATCH:
                return GpsPowerProfile.HIGH_ACCURACY_ACTIVE;
            case DISABLED:
            default:
                return GpsPowerProfile.NONE;
        }
    }

    public synchronized MonitoringState enableMonitoring() {
        if (state == MonitoringState.DISABLED) {
            state = MonitoringState.IDLE_MONITORING;
        }
        return state;
    }

    public synchronized MonitoringState disableMonitoring() {
        state = MonitoringState.DISABLED;
        preStationState = MonitoringState.VEHICLE_STATIONARY;
        return state;
    }

    public synchronized MonitoringState onProbableVehicleMovement() {
        if (state == MonitoringState.IDLE_MONITORING
                || state == MonitoringState.VEHICLE_STATIONARY) {
            state = MonitoringState.VEHICLE_CANDIDATE;
        }
        return state;
    }

    public synchronized MonitoringState onCandidatePromotedToProvisional() {
        if (state == MonitoringState.VEHICLE_CANDIDATE) {
            state = MonitoringState.PROVISIONAL_TRIP;
        }
        return state;
    }

    public synchronized MonitoringState onCandidateConfirmed() {
        if (state == MonitoringState.PROVISIONAL_TRIP || state == MonitoringState.VEHICLE_CANDIDATE) {
            state = MonitoringState.CONFIRMED_TRIP;
        } else if (state == MonitoringState.STATION_WATCH && preStationState == MonitoringState.PROVISIONAL_TRIP) {
            preStationState = MonitoringState.CONFIRMED_TRIP;
        }
        return state;
    }

    public synchronized MonitoringState onCandidateRejectedOrSuppressed() {
        if (state == MonitoringState.DISABLED) {
            return state;
        }
        if (state == MonitoringState.VEHICLE_CANDIDATE
                || state == MonitoringState.PROVISIONAL_TRIP) {
            state = MonitoringState.IDLE_MONITORING;
        } else if (state == MonitoringState.STATION_WATCH
                && (preStationState == MonitoringState.VEHICLE_CANDIDATE
                || preStationState == MonitoringState.PROVISIONAL_TRIP)) {
            preStationState = MonitoringState.IDLE_MONITORING;
        }
        return state;
    }

    public synchronized MonitoringState onVehicleStopped() {
        if (state == MonitoringState.DISABLED) {
            return state;
        }
        if (state == MonitoringState.CONFIRMED_TRIP
                || state == MonitoringState.PROVISIONAL_TRIP
                || state == MonitoringState.VEHICLE_CANDIDATE) {
            state = MonitoringState.VEHICLE_STATIONARY;
        }
        return state;
    }

    public synchronized MonitoringState onStationApproached() {
        if (state == MonitoringState.DISABLED) {
            return state;
        }
        if (state != MonitoringState.STATION_WATCH) {
            preStationState = state;
            state = MonitoringState.STATION_WATCH;
        }
        return state;
    }

    public synchronized MonitoringState onStationWatchResolved(boolean vehicleMoving) {
        if (state != MonitoringState.STATION_WATCH) {
            return state;
        }
        if (vehicleMoving) {
            if (preStationState == MonitoringState.CONFIRMED_TRIP
                    || preStationState == MonitoringState.PROVISIONAL_TRIP) {
                state = preStationState;
            } else {
                state = MonitoringState.VEHICLE_CANDIDATE;
            }
        } else {
            if (preStationState == MonitoringState.CONFIRMED_TRIP
                    || preStationState == MonitoringState.PROVISIONAL_TRIP) {
                state = preStationState;
            } else {
                state = MonitoringState.VEHICLE_STATIONARY;
            }
        }
        return state;
    }

    public synchronized MonitoringState onStationaryIdleCooldownElapsed() {
        if (state == MonitoringState.VEHICLE_STATIONARY) {
            state = MonitoringState.IDLE_MONITORING;
        }
        return state;
    }

    /**
     * Reconstructs state safely after OS service/process recreation from persisted Room + settings state.
     * Never bypasses user-disabled state and never duplicates trips.
     */
    public synchronized MonitoringState restoreState(boolean autoTrackingEnabled,
                                                   MonitoringState persisted,
                                                   boolean hasActiveCandidate,
                                                   boolean hasConfirmedActiveTrip) {
        if (!autoTrackingEnabled) {
            state = MonitoringState.DISABLED;
            return state;
        }
        if (hasConfirmedActiveTrip) {
            state = MonitoringState.CONFIRMED_TRIP;
            return state;
        }
        if (hasActiveCandidate) {
            state = MonitoringState.PROVISIONAL_TRIP;
            return state;
        }
        if (persisted == MonitoringState.STATION_WATCH) {
            preStationState = MonitoringState.VEHICLE_STATIONARY;
            state = MonitoringState.STATION_WATCH;
            return state;
        }
        if (persisted == MonitoringState.VEHICLE_STATIONARY) {
            state = MonitoringState.VEHICLE_STATIONARY;
            return state;
        }
        state = MonitoringState.IDLE_MONITORING;
        return state;
    }

    public static MonitoringState parseOrDefault(String raw, MonitoringState fallback) {
        if (raw == null || raw.trim().isEmpty()) return fallback;
        try {
            return MonitoringState.valueOf(raw.trim());
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }
}
