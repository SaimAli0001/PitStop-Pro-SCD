package com.example.pitstoppro.control;

/**
 * Centralized, pure-Java state machine controlling PitStop Pro's continuous automatic
 * monitoring, GPS power profiles, station watch protection, and OS process-recreation recovery.
 */
public class TrackingStateMachine {
    /** Lifecycle states of the automatic trip and station monitoring controller. */
    public enum MonitoringState {
        DISABLED,
        IDLE_MONITORING,
        VEHICLE_CANDIDATE,
        PROVISIONAL_TRIP,
        CONFIRMED_TRIP,
        VEHICLE_STATIONARY,
        STATION_WATCH
    }

    /** Location request power profiles derived from the active {@link MonitoringState}. */
    public enum GpsPowerProfile {
        NONE,
        LOW_POWER_IDLE,
        STATIONARY_WATCH,
        HIGH_ACCURACY_ACTIVE
    }

    private MonitoringState state = MonitoringState.DISABLED;
    private MonitoringState preStationState = MonitoringState.VEHICLE_STATIONARY;

    /** @return current {@link MonitoringState} */
    public synchronized MonitoringState getState() {
        return state;
    }

    /** @return {@code true} when monitoring is not {@link MonitoringState#DISABLED} */
    public synchronized boolean isMonitoringEnabled() {
        return state != MonitoringState.DISABLED;
    }

    /** @return {@code true} when the foreground tracking service should remain active */
    public synchronized boolean shouldServiceRemainAlive() {
        return state != MonitoringState.DISABLED;
    }

    /** @return {@code true} when currently in {@link MonitoringState#STATION_WATCH} */
    public synchronized boolean isStationWatchActive() {
        return state == MonitoringState.STATION_WATCH;
    }

    /** @return {@code true} when currently in {@link MonitoringState#VEHICLE_STATIONARY} */
    public synchronized boolean shouldAllowIdleDowngrade() {
        return state == MonitoringState.VEHICLE_STATIONARY;
    }

    /**
     * Maps the current {@link MonitoringState} to its required {@link GpsPowerProfile}.
     *
     * @return active GPS power profile
     */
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

    /**
     * Transitions from {@link MonitoringState#DISABLED} to {@link MonitoringState#IDLE_MONITORING}.
     *
     * @return resulting {@link MonitoringState}
     */
    public synchronized MonitoringState enableMonitoring() {
        if (state == MonitoringState.DISABLED) {
            state = MonitoringState.IDLE_MONITORING;
        }
        return state;
    }

    /**
     * Forces the state machine to {@link MonitoringState#DISABLED} and resets the pre-station state.
     *
     * @return {@link MonitoringState#DISABLED}
     */
    public synchronized MonitoringState disableMonitoring() {
        state = MonitoringState.DISABLED;
        preStationState = MonitoringState.VEHICLE_STATIONARY;
        return state;
    }

    /**
     * Transitions idle or stationary monitoring to {@link MonitoringState#VEHICLE_CANDIDATE}.
     *
     * @return resulting {@link MonitoringState}
     */
    public synchronized MonitoringState onProbableVehicleMovement() {
        if (state == MonitoringState.IDLE_MONITORING
                || state == MonitoringState.VEHICLE_STATIONARY) {
            state = MonitoringState.VEHICLE_CANDIDATE;
        }
        return state;
    }

    /**
     * Promotes {@link MonitoringState#VEHICLE_CANDIDATE} to {@link MonitoringState#PROVISIONAL_TRIP}.
     *
     * @return resulting {@link MonitoringState}
     */
    public synchronized MonitoringState onCandidatePromotedToProvisional() {
        if (state == MonitoringState.VEHICLE_CANDIDATE) {
            state = MonitoringState.PROVISIONAL_TRIP;
        }
        return state;
    }

    /**
     * Transitions a candidate or provisional trip to {@link MonitoringState#CONFIRMED_TRIP},
     * updating {@code preStationState} when inside {@link MonitoringState#STATION_WATCH}.
     *
     * @return resulting {@link MonitoringState}
     */
    public synchronized MonitoringState onCandidateConfirmed() {
        if (state == MonitoringState.PROVISIONAL_TRIP || state == MonitoringState.VEHICLE_CANDIDATE) {
            state = MonitoringState.CONFIRMED_TRIP;
        } else if (state == MonitoringState.STATION_WATCH && preStationState == MonitoringState.PROVISIONAL_TRIP) {
            preStationState = MonitoringState.CONFIRMED_TRIP;
        }
        return state;
    }

    /**
     * Returns candidate or provisional monitoring to {@link MonitoringState#IDLE_MONITORING}
     * (or updates {@code preStationState} during station watch) when rejected or suppressed.
     *
     * @return resulting {@link MonitoringState}
     */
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

    /**
     * Transitions active vehicle movement states to {@link MonitoringState#VEHICLE_STATIONARY}.
     *
     * @return resulting {@link MonitoringState}
     */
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

    /**
     * Enters {@link MonitoringState#STATION_WATCH} while preserving the previous state for restoration.
     * Ignored when monitoring is disabled.
     *
     * @return resulting {@link MonitoringState}
     */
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

    /**
     * Exits {@link MonitoringState#STATION_WATCH}, resuming any saved candidate/confirmed trip state
     * or transitioning to {@link MonitoringState#VEHICLE_CANDIDATE} or {@link MonitoringState#VEHICLE_STATIONARY}.
     *
     * @param vehicleMoving {@code true} if the vehicle is moving when station watch concludes
     * @return resulting {@link MonitoringState}
     */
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

    /**
     * Downgrades {@link MonitoringState#VEHICLE_STATIONARY} to {@link MonitoringState#IDLE_MONITORING}
     * once the stationary idle cooldown expires.
     *
     * @return resulting {@link MonitoringState}
     */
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

    /**
     * Parses a persisted monitoring state name, returning {@code fallback} when blank or unrecognized.
     *
     * @param raw      raw enum name string
     * @param fallback default state returned on parse failure
     * @return parsed {@link MonitoringState} or {@code fallback}
     */
    public static MonitoringState parseOrDefault(String raw, MonitoringState fallback) {
        if (raw == null || raw.trim().isEmpty()) return fallback;
        try {
            return MonitoringState.valueOf(raw.trim());
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }
}
