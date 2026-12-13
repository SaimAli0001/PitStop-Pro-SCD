package com.example.pitstoppro.control;

import com.example.pitstoppro.entity.Vehicle;

/**
 * Pure-Java rules governing multi-vehicle confirmation, explicit vehicle ID validation
 * (never silently substituting archived or missing vehicles), and petrol station journey attribution.
 */
public final class VehicleAssociationPolicy {
    public enum VehicleSelectionMode {
        ZERO_VEHICLES,
        SINGLE_VEHICLE,
        MULTIPLE_VEHICLES
    }

    public enum VehicleValidationStatus {
        VALID,
        ARCHIVED,
        NOT_FOUND,
        USER_SELECTION_REQUIRED
    }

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

        public static VehicleResolutionResult valid(Vehicle vehicle) {
            return new VehicleResolutionResult(
                    VehicleValidationStatus.VALID,
                    vehicle,
                    vehicle != null ? vehicle.getVehicleId() : -1L,
                    "");
        }

        public static VehicleResolutionResult archived(long requestedId, String archivedVehicleName) {
            String safeName = (archivedVehicleName == null || archivedVehicleName.trim().isEmpty())
                    ? "The linked vehicle" : archivedVehicleName.trim();
            return new VehicleResolutionResult(
                    VehicleValidationStatus.ARCHIVED,
                    null,
                    requestedId,
                    safeName + " is archived. Please choose an active vehicle.");
        }

        public static VehicleResolutionResult notFound(long requestedId) {
            return new VehicleResolutionResult(
                    VehicleValidationStatus.NOT_FOUND,
                    null,
                    requestedId,
                    "The vehicle linked to this event was deleted or is unavailable. Please choose a valid vehicle.");
        }

        public static VehicleResolutionResult selectionRequired(String reason) {
            return new VehicleResolutionResult(
                    VehicleValidationStatus.USER_SELECTION_REQUIRED,
                    null,
                    -1L,
                    reason == null ? "Please select a vehicle." : reason);
        }

        public boolean isValid() {
            return status == VehicleValidationStatus.VALID && vehicle != null;
        }
    }

    public static final class StationVehicleContext {
        public final long tripId;
        public final long vehicleId;
        public final String vehicleName;
        public final boolean confirmedSource;

        public StationVehicleContext(long tripId, long vehicleId, String vehicleName, boolean confirmedSource) {
            this.tripId = tripId;
            this.vehicleId = vehicleId;
            this.vehicleName = vehicleName == null ? "" : vehicleName;
            this.confirmedSource = confirmedSource;
        }
    }

    private VehicleAssociationPolicy() {}

    public static VehicleSelectionMode resolveSelectionMode(int nonArchivedVehicleCount) {
        if (nonArchivedVehicleCount <= 0) {
            return VehicleSelectionMode.ZERO_VEHICLES;
        }
        if (nonArchivedVehicleCount == 1) {
            return VehicleSelectionMode.SINGLE_VEHICLE;
        }
        return VehicleSelectionMode.MULTIPLE_VEHICLES;
    }

    public static boolean requiresExplicitVehicleSelection(int nonArchivedVehicleCount) {
        return resolveSelectionMode(nonArchivedVehicleCount) == VehicleSelectionMode.MULTIPLE_VEHICLES;
    }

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
