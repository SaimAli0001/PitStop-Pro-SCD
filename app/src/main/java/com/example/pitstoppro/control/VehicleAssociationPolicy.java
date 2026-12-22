package com.example.pitstoppro.control;

import com.example.pitstoppro.entity.Vehicle;

/**
 * Pure-Java rules governing multi-vehicle confirmation, explicit vehicle ID validation
 * (never silently substituting archived or missing vehicles), and petrol station journey attribution.
 */
public final class VehicleAssociationPolicy {
    /** Classification of how many non-archived vehicles exist for selection UI rules. */
    public enum VehicleSelectionMode {
        ZERO_VEHICLES,
        SINGLE_VEHICLE,
        MULTIPLE_VEHICLES
    }

    /** Outcome status of resolving a specific vehicle ID without silent fallback substitution. */
    public enum VehicleValidationStatus {
        VALID,
        ARCHIVED,
        NOT_FOUND,
        USER_SELECTION_REQUIRED
    }

    /** Result of validating an explicit vehicle ID against active and archived garage records. */
    public static final class VehicleResolutionResult {
        public final VehicleValidationStatus status;
        public final Vehicle vehicle;
        public final long requestedVehicleId;
        public final String warningMessage;

        private VehicleResolutionResult(VehicleValidationStatus status, Vehicle vehicle,
                                        long requestedVehicleId, String warningMessage) {
            this.status = status;
            this.vehicle = vehicle;
            this.requestedVehicleId = requestedVehicleId;
            this.warningMessage = warningMessage == null ? "" : warningMessage;
        }

        /**
         * Creates a valid resolution referencing an active non-archived vehicle.
         *
         * @param vehicle resolved vehicle
         * @return {@link VehicleResolutionResult} with status {@link VehicleValidationStatus#VALID}
         */
        public static VehicleResolutionResult valid(Vehicle vehicle) {
            return new VehicleResolutionResult(
                    VehicleValidationStatus.VALID,
                    vehicle,
                    vehicle != null ? vehicle.getVehicleId() : -1L,
                    "");
        }

        /**
         * Creates a resolution indicating the requested vehicle is archived.
         *
         * @param requestedId         archived vehicle ID
         * @param archivedVehicleName display name of the archived vehicle, if available
         * @return {@link VehicleResolutionResult} with status {@link VehicleValidationStatus#ARCHIVED}
         */
        public static VehicleResolutionResult archived(long requestedId, String archivedVehicleName) {
            String safeName = (archivedVehicleName == null || archivedVehicleName.trim().isEmpty())
                    ? "The linked vehicle" : archivedVehicleName.trim();
            return new VehicleResolutionResult(
                    VehicleValidationStatus.ARCHIVED,
                    null,
                    requestedId,
                    safeName + " is archived. Please choose an active vehicle.");
        }

        /**
         * Creates a resolution indicating the requested vehicle ID does not exist.
         *
         * @param requestedId missing vehicle ID
         * @return {@link VehicleResolutionResult} with status {@link VehicleValidationStatus#NOT_FOUND}
         */
        public static VehicleResolutionResult notFound(long requestedId) {
            return new VehicleResolutionResult(
                    VehicleValidationStatus.NOT_FOUND,
                    null,
                    requestedId,
                    "The vehicle linked to this event was deleted or is unavailable. Please choose a valid vehicle.");
        }

        /**
         * Creates a resolution requiring the user to pick a vehicle explicitly.
         *
         * @param reason user-facing explanation, or {@code null} for the default prompt
         * @return {@link VehicleResolutionResult} with status {@link VehicleValidationStatus#USER_SELECTION_REQUIRED}
         */
        public static VehicleResolutionResult selectionRequired(String reason) {
            return new VehicleResolutionResult(
                    VehicleValidationStatus.USER_SELECTION_REQUIRED,
                    null,
                    -1L,
                    reason == null ? "Please select a vehicle." : reason);
        }

        /** @return {@code true} when {@link #status} is {@link VehicleValidationStatus#VALID} and {@link #vehicle} is non-null */
        public boolean isValid() {
            return status == VehicleValidationStatus.VALID && vehicle != null;
        }
    }

    /** Attribution context linking a petrol-station dwell event to a confirmed trip and vehicle. */
    public static final class StationVehicleContext {
        public final long tripId;
        public final long vehicleId;
        public final String vehicleName;
        public final boolean confirmedSource;

        /**
         * Creates a station vehicle attribution context.
         *
         * @param tripId          associated confirmed trip ID, or {@code -1} if none
         * @param vehicleId       associated vehicle ID, or {@code -1} if none
         * @param vehicleName     associated vehicle display name, or empty string
         * @param confirmedSource {@code true} if derived from a confirmed trip or post-trip watch
         */
        public StationVehicleContext(long tripId, long vehicleId, String vehicleName, boolean confirmedSource) {
            this.tripId = tripId;
            this.vehicleId = vehicleId;
            this.vehicleName = vehicleName == null ? "" : vehicleName;
            this.confirmedSource = confirmedSource;
        }
    }

    private VehicleAssociationPolicy() {}

    /**
     * Classifies the garage count into zero, single, or multiple vehicle selection modes.
     *
     * @param nonArchivedVehicleCount number of non-archived vehicles
     * @return matching {@link VehicleSelectionMode}
     */
    public static VehicleSelectionMode resolveSelectionMode(int nonArchivedVehicleCount) {
        if (nonArchivedVehicleCount <= 0) {
            return VehicleSelectionMode.ZERO_VEHICLES;
        }
        if (nonArchivedVehicleCount == 1) {
            return VehicleSelectionMode.SINGLE_VEHICLE;
        }
        return VehicleSelectionMode.MULTIPLE_VEHICLES;
    }

    /**
     * Returns whether the user must explicitly select a vehicle.
     *
     * @param nonArchivedVehicleCount number of non-archived vehicles
     * @return {@code true} when multiple non-archived vehicles exist
     */
    public static boolean requiresExplicitVehicleSelection(int nonArchivedVehicleCount) {
        return resolveSelectionMode(nonArchivedVehicleCount) == VehicleSelectionMode.MULTIPLE_VEHICLES;
    }

    /**
     * Returns whether confirmation actions may proceed in a single tap without a chooser.
     *
     * @param nonArchivedVehicleCount number of non-archived vehicles
     * @return {@code true} when exactly one non-archived vehicle exists
     */
    public static boolean canOneTapConfirm(int nonArchivedVehicleCount) {
        return resolveSelectionMode(nonArchivedVehicleCount) == VehicleSelectionMode.SINGLE_VEHICLE;
    }

    /**
     * Single-vehicle workflows bypass redundant vehicle pickers whenever exactly one valid
     * non-archived vehicle exists and no explicit conflict (such as an archived/deleted target ID)
     * requires warning the user.
     */
    public static boolean shouldBypassVehicleChooser(int nonArchivedVehicleCount,
                                                     VehicleValidationStatus targetStatus) {
        if (resolveSelectionMode(nonArchivedVehicleCount) != VehicleSelectionMode.SINGLE_VEHICLE) {
            return false;
        }
        return targetStatus != VehicleValidationStatus.ARCHIVED
                && targetStatus != VehicleValidationStatus.NOT_FOUND;
    }

    /**
     * Resolves which confirmed journey/vehicle owns a detected petrol station dwell event.
     * Never falls back silently to an unrelated selected vehicle when no confirmed journey context exists.
     */
    public static StationVehicleContext resolveStationEventVehicle(
            boolean hasActiveConfirmedTrip,
            long activeConfirmedTripId,
            long activeConfirmedVehicleId,
            String activeConfirmedVehicleName,
            boolean inPostTripStationWatch,
            long watchTripId,
            long watchVehicleId,
            String watchVehicleName) {
        if (hasActiveConfirmedTrip && activeConfirmedTripId > 0 && activeConfirmedVehicleId > 0) {
            return new StationVehicleContext(
                    activeConfirmedTripId, activeConfirmedVehicleId, activeConfirmedVehicleName, true);
        }
        if (inPostTripStationWatch && watchTripId > 0 && watchVehicleId > 0) {
            return new StationVehicleContext(
                    watchTripId, watchVehicleId, watchVehicleName, true);
        }
        return new StationVehicleContext(-1L, -1L, "", false);
    }
}
