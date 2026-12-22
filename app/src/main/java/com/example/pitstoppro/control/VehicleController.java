package com.example.pitstoppro.control;

import com.example.pitstoppro.data.MockDataProvider;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.ResultCallback;
import com.example.pitstoppro.data.repository.VehicleRepository;
import com.example.pitstoppro.entity.ActivityFeedItem;
import com.example.pitstoppro.entity.ArchivedVehicleSummary;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.MainThreadHelper;

import java.util.Collections;
import java.util.List;

/**
 * Orchestrates vehicle validation, registration, edits, active selection, odometer corrections,
 * archiving, restoration, and permanent deletion across Room (app) or MockDataProvider (JVM unit tests).
 */
public class VehicleController {
    private final MockDataProvider fallbackRepo = MockDataProvider.getInstance();

    /**
     * Returns all non-archived vehicles in the garage synchronously.
     *
     * @return list of active garage vehicles
     */
    public List<Vehicle> getGarageVehicles() {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getVehicles().getGarageVehiclesSync()
                : fallbackRepo.getVehicles();
    }

    /**
     * Loads non-archived garage vehicles and the archived vehicle count asynchronously.
     *
     * @param callback receives the {@link GarageBundle}, or may be {@code null}
     */
    public void getGarageVehiclesAsync(ResultCallback<GarageBundle> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) {
                callback.onResult(new GarageBundle(fallbackRepo.getVehicles(), fallbackRepo.getArchivedVehicles().size()));
            }
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            VehicleRepository repo = RepositoryProvider.get().getVehicles();
            List<Vehicle> active = repo.getGarageVehiclesSync();
            int archivedCount = repo.countArchivedVehiclesSync();
            GarageBundle bundle = new GarageBundle(active, archivedCount);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(bundle));
        });
    }

    /**
     * Returns all archived vehicles synchronously.
     *
     * @return list of archived {@link Vehicle} records
     */
    public List<Vehicle> getArchivedVehicles() {
        if (!RepositoryProvider.isInitialized()) {
            return fallbackRepo.getArchivedVehicles();
        }
        List<VehicleRepository.ArchivedVehicleSummary> summaries =
                RepositoryProvider.get().getVehicles().getArchivedVehiclesSync();
        java.util.List<Vehicle> list = new java.util.ArrayList<>();
        for (VehicleRepository.ArchivedVehicleSummary s : summaries) list.add(s.vehicle);
        return list;
    }

    /**
     * Loads archived vehicles along with archive timestamps and related record counts asynchronously.
     *
     * @param callback receives the list of {@link ArchivedVehicleSummary} entries, or an empty list if uninitialized
     */
    public void getArchivedSummariesAsync(ResultCallback<List<ArchivedVehicleSummary>> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(Collections.emptyList());
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            List<VehicleRepository.ArchivedVehicleSummary> raw =
                    RepositoryProvider.get().getVehicles().getArchivedVehiclesSync();
            List<ArchivedVehicleSummary> mapped = new java.util.ArrayList<>();
            if (raw != null) {
                for (VehicleRepository.ArchivedVehicleSummary item : raw) {
                    if (item == null) continue;
                    int trips = item.counts != null ? item.counts.tripCount : 0;
                    int fuel = item.counts != null ? item.counts.fuelCount : 0;
                    int maint = item.counts != null ? item.counts.maintenanceCount : 0;
                    int exp = item.counts != null ? item.counts.expenseCount : 0;
                    mapped.add(new ArchivedVehicleSummary(
                            item.vehicle, item.archivedAtMillis, trips, fuel, maint, exp));
                }
            }
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(mapped));
        });
    }

    /**
     * Looks up a vehicle by ID synchronously.
     *
     * @param vehicleId identifier of the vehicle
     * @return matching {@link Vehicle}, or {@code null} if not found
     */
    public Vehicle getVehicleById(long vehicleId) {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getVehicles().getVehicleByIdSync(vehicleId)
                : fallbackRepo.getVehicleById(vehicleId);
    }

    /**
     * Loads a vehicle profile and its recent activity logs asynchronously, falling back to the active vehicle when {@code vehicleId <= 0}.
     *
     * @param vehicleId identifier of the vehicle, or {@code <= 0} for active
     * @param callback  receives the {@link VehicleProfileBundle}, or may be {@code null}
     */
    public void getProfileBundleAsync(long vehicleId, ResultCallback<VehicleProfileBundle> callback) {
        if (!RepositoryProvider.isInitialized()) {
            Vehicle v = fallbackRepo.getVehicleById(vehicleId);
            if (v == null) v = fallbackRepo.getActiveVehicle();
            List<ActivityFeedItem> logs = v == null ? Collections.emptyList()
                    : fallbackRepo.getVehicleProfileLogs(v.getVehicleId());
            if (callback != null) callback.onResult(new VehicleProfileBundle(v, logs));
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            VehicleRepository repo = RepositoryProvider.get().getVehicles();
            Vehicle v = vehicleId > 0 ? repo.getVehicleByIdSync(vehicleId) : repo.getActiveVehicleSync();
            List<ActivityFeedItem> logs = v == null ? Collections.emptyList()
                    : repo.getRecentActivitySync(v.getVehicleId());
            VehicleProfileBundle bundle = new VehicleProfileBundle(v, logs);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(bundle));
        });
    }

    /**
     * Loads a vehicle by ID asynchronously for editing.
     *
     * @param vehicleId identifier of the vehicle
     * @param callback  receives the {@link Vehicle}, or {@code null} if not found
     */
    public void getVehicleForEditAsync(long vehicleId, ResultCallback<Vehicle> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(fallbackRepo.getVehicleById(vehicleId));
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            Vehicle v = RepositoryProvider.get().getVehicles().getVehicleByIdSync(vehicleId);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(v));
        });
    }

    /**
     * Returns the currently active vehicle synchronously.
     *
     * @return active {@link Vehicle}, or {@code null} if none exists
     */
    public Vehicle getActiveVehicle() {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getVehicles().getActiveVehicleSync()
                : fallbackRepo.getActiveVehicle();
    }

    /**
     * Loads the currently active vehicle asynchronously.
     *
     * @param callback receives the active {@link Vehicle}, or {@code null} if none exists
     */
    public void getActiveVehicleAsync(ResultCallback<Vehicle> callback) {
        getVehicleByIdOrActiveAsync(-1L, callback);
    }

    /**
     * Explicitly resolves a vehicle ID without silently substituting an archived or missing vehicle.
     *
     * @param requestedVehicleId vehicle identifier to resolve
     * @param callback           receives the {@link VehicleAssociationPolicy.VehicleResolutionResult}, or may be {@code null}
     */
    public void resolveVehicleExplicitlyAsync(long requestedVehicleId,
                                              ResultCallback<VehicleAssociationPolicy.VehicleResolutionResult> callback) {
        if (!RepositoryProvider.isInitialized()) {
            Vehicle v = requestedVehicleId > 0 ? fallbackRepo.getVehicleById(requestedVehicleId) : null;
            VehicleAssociationPolicy.VehicleResolutionResult res = requestedVehicleId <= 0
                    ? VehicleAssociationPolicy.VehicleResolutionResult.selectionRequired("Please select a vehicle.")
                    : (v == null
                        ? VehicleAssociationPolicy.VehicleResolutionResult.notFound(requestedVehicleId)
                        : (v.isArchived()
                            ? VehicleAssociationPolicy.VehicleResolutionResult.archived(requestedVehicleId, v.getDisplayName())
                            : VehicleAssociationPolicy.VehicleResolutionResult.valid(v)));
            if (callback != null) callback.onResult(res);
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            VehicleAssociationPolicy.VehicleResolutionResult res =
                    RepositoryProvider.get().getVehicles().resolveVehicleExplicitlySync(requestedVehicleId);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(res));
        });
    }

    /**
     * Loads garage vehicles, explicit resolution of {@code requestedVehicleId}, and the active vehicle for fuel logging.
     *
     * @param requestedVehicleId explicit vehicle ID requested by navigation or station prompt
     * @param fromStationPrompt  whether the fuel screen was opened from a station prompt
     * @param callback           receives the {@link FuelVehicleContext}, or may be {@code null}
     */
    public void loadFuelVehicleContextAsync(long requestedVehicleId, boolean fromStationPrompt,
                                            ResultCallback<FuelVehicleContext> callback) {
        if (!RepositoryProvider.isInitialized()) {
            List<Vehicle> all = fallbackRepo.getVehicles();
            Vehicle active = fallbackRepo.getActiveVehicle();
            VehicleAssociationPolicy.VehicleResolutionResult res = requestedVehicleId > 0
                    ? (fallbackRepo.getVehicleById(requestedVehicleId) != null
                        ? VehicleAssociationPolicy.VehicleResolutionResult.valid(fallbackRepo.getVehicleById(requestedVehicleId))
                        : VehicleAssociationPolicy.VehicleResolutionResult.notFound(requestedVehicleId))
                    : VehicleAssociationPolicy.VehicleResolutionResult.selectionRequired("Please select a vehicle.");
            if (callback != null) {
                callback.onResult(new FuelVehicleContext(all, res, active, fromStationPrompt));
            }
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            VehicleRepository repo = RepositoryProvider.get().getVehicles();
            List<Vehicle> nonArchived = repo.getGarageVehiclesSync();
            VehicleAssociationPolicy.VehicleResolutionResult res =
                    repo.resolveVehicleExplicitlySync(requestedVehicleId);
            Vehicle active = repo.getActiveVehicleSync();
            FuelVehicleContext ctx = new FuelVehicleContext(nonArchived, res, active, fromStationPrompt);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(ctx));
        });
    }

    /**
     * Loads the vehicle matching {@code vehicleId} if positive, falling back to the active vehicle asynchronously.
     *
     * @param vehicleId target vehicle identifier, or {@code <= 0} for active
     * @param callback  receives the resolved {@link Vehicle}, or {@code null} if none exists
     */
    public void getVehicleByIdOrActiveAsync(long vehicleId, ResultCallback<Vehicle> callback) {
        if (!RepositoryProvider.isInitialized()) {
            Vehicle v = vehicleId > 0 ? fallbackRepo.getVehicleById(vehicleId) : null;
            if (v == null) v = fallbackRepo.getActiveVehicle();
            if (callback != null) callback.onResult(v);
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            VehicleRepository repo = RepositoryProvider.get().getVehicles();
            Vehicle v = vehicleId > 0 ? repo.getVehicleByIdSync(vehicleId) : null;
            if (v == null) v = repo.getActiveVehicleSync();
            Vehicle resolved = v;
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(resolved));
        });
    }

    /** Vehicle selection context provided to the fuel entry screen. */
    public static final class FuelVehicleContext {
        public final List<Vehicle> nonArchivedVehicles;
        public final VehicleAssociationPolicy.VehicleResolutionResult explicitResolution;
        public final Vehicle activeGarageVehicle;
        public final boolean fromStationPrompt;

        /**
         * Creates a fuel vehicle context.
         *
         * @param nonArchivedVehicles selectable non-archived vehicles
         * @param explicitResolution  explicit validation result for the requested vehicle ID
         * @param activeGarageVehicle currently active vehicle in the garage
         * @param fromStationPrompt   whether launched from a petrol-station prompt
         */
        public FuelVehicleContext(List<Vehicle> nonArchivedVehicles,
                                  VehicleAssociationPolicy.VehicleResolutionResult explicitResolution,
                                  Vehicle activeGarageVehicle,
                                  boolean fromStationPrompt) {
            this.nonArchivedVehicles = nonArchivedVehicles != null
                    ? nonArchivedVehicles : Collections.emptyList();
            this.explicitResolution = explicitResolution;
            this.activeGarageVehicle = activeGarageVehicle;
            this.fromStationPrompt = fromStationPrompt;
        }
    }

    /**
     * Selects the active vehicle synchronously.
     *
     * @param vehicleId identifier of the vehicle to activate
     */
    public void selectActiveVehicle(long vehicleId) {
        if (RepositoryProvider.isInitialized()) {
            RepositoryProvider.get().getVehicles().selectActiveVehicleSync(vehicleId);
        } else {
            fallbackRepo.setActiveVehicle(vehicleId);
        }
    }

    /**
     * Selects the active vehicle asynchronously and invokes {@code onDone} on the main thread.
     *
     * @param vehicleId identifier of the vehicle to activate
     * @param onDone    optional completion callback
     */
    public void selectActiveVehicleAsync(long vehicleId, Runnable onDone) {
        if (!RepositoryProvider.isInitialized()) {
            fallbackRepo.setActiveVehicle(vehicleId);
            if (onDone != null) onDone.run();
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            RepositoryProvider.get().getVehicles().selectActiveVehicleSync(vehicleId);
            if (onDone != null) MainThreadHelper.post(onDone);
        });
    }

    /**
     * Validates required vehicle form inputs (make, model, year 1950&ndash;2030, fuel type, and non-negative finite odometer).
     *
     * @param make     manufacturer name
     * @param model    model name
     * @param yearStr  model year string
     * @param fuelType selected fuel type label
     * @param odoStr   initial or current odometer string in km
     * @return user-facing error message, or {@code null} if all inputs are valid
     */
    public String validateVehicleInput(String make, String model, String yearStr,
                                       String fuelType, String odoStr) {
        if (make == null || make.trim().isEmpty()) {
            return "Manufacturer is required.";
        }
        if (model == null || model.trim().isEmpty()) {
            return "Model is required.";
        }
        if (yearStr == null || yearStr.trim().isEmpty()) {
            return "Model year is required.";
        }
        int year;
        try {
            year = Integer.parseInt(yearStr.trim());
        } catch (NumberFormatException ex) {
            return "Enter a valid numeric model year.";
        }
        if (year < 1950 || year > 2030) {
            return "Model year must be between 1950 and 2030.";
        }
        if (fuelType == null || fuelType.trim().isEmpty()
                || "Select fuel type".equalsIgnoreCase(fuelType.trim())) {
            return "Please select a fuel type.";
        }
        if (odoStr == null || odoStr.trim().isEmpty()) {
            return "Current odometer reading is required.";
        }
        double odo;
        try {
            odo = Double.parseDouble(odoStr.trim());
        } catch (NumberFormatException ex) {
            return "Enter a valid numeric odometer reading.";
        }
        if (!Double.isFinite(odo)) {
            return "Enter a valid numeric odometer reading.";
        }
        if (odo < 0) {
            return "Odometer reading cannot be negative.";
        }
        return null;
    }

    /**
     * Registers and persists a new vehicle synchronously.
     *
     * @param make       manufacturer name
     * @param model      model name
     * @param year       model year
     * @param fuelType   fuel type label
     * @param regNo      registration plate number
     * @param engine     engine capacity description
     * @param bodyStyle  body style label
     * @param odometerKm initial odometer reading in km
     * @param photoPath  optional vehicle photo file path
     * @return persisted {@link Vehicle}
     */
    public Vehicle registerVehicle(String make, String model, int year, String fuelType,
                                   String regNo, String engine, String bodyStyle,
                                   double odometerKm, String photoPath) {
        if (RepositoryProvider.isInitialized()) {
            return RepositoryProvider.get().getVehicles().registerVehicleSync(
                    make, model, year, fuelType, regNo, engine, bodyStyle, odometerKm, photoPath);
        }
        return fallbackRepo.addVehicle(
                make.trim(), model.trim(), year, fuelType.trim(),
                regNo, engine, bodyStyle, odometerKm, photoPath);
    }

    /**
     * Registers and persists a new vehicle asynchronously.
     *
     * @param make       manufacturer name
     * @param model      model name
     * @param year       model year
     * @param fuelType   fuel type label
     * @param regNo      registration plate number
     * @param engine     engine capacity description
     * @param bodyStyle  body style label
     * @param odometerKm initial odometer reading in km
     * @param photoPath  optional vehicle photo file path
     * @param callback   receives the persisted {@link Vehicle}, or may be {@code null}
     */
    public void registerVehicleAsync(String make, String model, int year, String fuelType,
                                     String regNo, String engine, String bodyStyle,
                                     double odometerKm, String photoPath,
                                     ResultCallback<Vehicle> callback) {
        if (!RepositoryProvider.isInitialized()) {
            Vehicle v = registerVehicle(make, model, year, fuelType, regNo, engine, bodyStyle, odometerKm, photoPath);
            if (callback != null) callback.onResult(v);
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            Vehicle v = RepositoryProvider.get().getVehicles().registerVehicleSync(
                    make, model, year, fuelType, regNo, engine, bodyStyle, odometerKm, photoPath);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(v));
        });
    }

    /**
     * Persists edits to an existing vehicle synchronously.
     *
     * @param vehicle updated vehicle entity
     * @return {@code true} if the vehicle was updated, {@code false} if {@code null} or update failed
     */
    public boolean updateVehicle(Vehicle vehicle) {
        if (vehicle == null) return false;
        if (RepositoryProvider.isInitialized()) {
            return RepositoryProvider.get().getVehicles().updateVehicleSync(
                    vehicle.getVehicleId(), vehicle.getMake(), vehicle.getModel(),
                    vehicle.getModelYear(), vehicle.getFuelType(), vehicle.getRegistrationNo(),
                    vehicle.getEngineCapacity(), vehicle.getBodyStyle(),
                    vehicle.getCurrentOdometerKm(), vehicle.getPhotoPath());
        }
        fallbackRepo.refreshMaintenanceStatuses(vehicle);
        return true;
    }

    /**
     * Updates a vehicle's metadata and odometer asynchronously, re-evaluating due maintenance alerts on success.
     *
     * @param vehicleId identifier of the vehicle to update
     * @param make      manufacturer name
     * @param model     model name
     * @param year      model year
     * @param fuelType  fuel type label
     * @param regNo     registration plate number
     * @param engine    engine capacity description
     * @param bodyStyle body style label
     * @param odoKm     updated odometer reading in km
     * @param photoPath optional vehicle photo file path
     * @param callback  receives {@code true} if updated, or may be {@code null}
     */
    public void updateVehicleAsync(long vehicleId, String make, String model, int year,
                                   String fuelType, String regNo, String engine,
                                   String bodyStyle, double odoKm, String photoPath,
                                   ResultCallback<Boolean> callback) {
        if (!RepositoryProvider.isInitialized()) {
            Vehicle v = fallbackRepo.getVehicleById(vehicleId);
            if (v != null) {
                v.setMake(make); v.setModel(model); v.setModelYear(year);
                v.setFuelType(fuelType); v.setRegistrationNo(regNo); v.setEngineCapacity(engine);
                v.setBodyStyle(bodyStyle); v.updateOdometer(odoKm); v.setPhotoPath(photoPath);
                fallbackRepo.refreshMaintenanceStatuses(v);
            }
            if (callback != null) callback.onResult(v != null);
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            boolean ok = RepositoryProvider.get().getVehicles().updateVehicleSync(
                    vehicleId, make, model, year, fuelType, regNo, engine, bodyStyle, odoKm, photoPath);
            if (ok) {
                RepositoryProvider.get().getMaintenance().evaluateDueAlertsSync();
            }
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(ok));
        });
    }

    /**
     * Applies a manual odometer correction synchronously and re-evaluates due maintenance alerts on success.
     *
     * @param vehicle       target vehicle
     * @param newOdometerKm corrected odometer reading in km (must be finite and &ge; 0)
     * @return {@code true} if updated
     */
    public boolean correctOdometer(Vehicle vehicle, double newOdometerKm) {
        if (vehicle == null || !Double.isFinite(newOdometerKm) || newOdometerKm < 0) return false;
        if (RepositoryProvider.isInitialized()) {
            boolean ok = RepositoryProvider.get().getVehicles()
                    .correctOdometerSync(vehicle.getVehicleId(), newOdometerKm, "Manual profile correction");
            if (ok) RepositoryProvider.get().getMaintenance().evaluateDueAlertsSync();
            return ok;
        }
        boolean updated = vehicle.updateOdometer(newOdometerKm);
        if (updated) {
            fallbackRepo.refreshMaintenanceStatuses(vehicle);
        }
        return updated;
    }

    /**
     * Applies a manual odometer correction asynchronously and re-evaluates due maintenance alerts on success.
     *
     * @param vehicleId     identifier of the target vehicle
     * @param newOdometerKm corrected odometer reading in km
     * @param callback      receives {@code true} if updated, or may be {@code null}
     */
    public void correctOdometerAsync(long vehicleId, double newOdometerKm,
                                     ResultCallback<Boolean> callback) {
        if (!RepositoryProvider.isInitialized()) {
            Vehicle v = fallbackRepo.getVehicleById(vehicleId);
            boolean ok = correctOdometer(v, newOdometerKm);
            if (callback != null) callback.onResult(ok);
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            boolean ok = RepositoryProvider.get().getVehicles()
                    .correctOdometerSync(vehicleId, newOdometerKm, "Manual profile correction");
            if (ok) RepositoryProvider.get().getMaintenance().evaluateDueAlertsSync();
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(ok));
        });
    }

    /**
     * Archives (soft-removes) a vehicle from the garage synchronously.
     *
     * @param vehicleId identifier of the vehicle to archive
     * @return {@code true} if archived
     */
    public boolean removeVehicleFromGarage(long vehicleId) {
        if (RepositoryProvider.isInitialized()) {
            return RepositoryProvider.get().getVehicles().archiveVehicleSync(vehicleId);
        }
        return fallbackRepo.archiveVehicle(vehicleId);
    }

    /**
     * Archives (soft-removes) a vehicle from the garage asynchronously.
     *
     * @param vehicleId identifier of the vehicle to archive
     * @param callback  receives {@code true} if archived, or may be {@code null}
     */
    public void removeVehicleFromGarageAsync(long vehicleId, ResultCallback<Boolean> callback) {
        if (!RepositoryProvider.isInitialized()) {
            boolean ok = fallbackRepo.archiveVehicle(vehicleId);
            if (callback != null) callback.onResult(ok);
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            boolean ok = RepositoryProvider.get().getVehicles().archiveVehicleSync(vehicleId);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(ok));
        });
    }

    /**
     * Restores an archived vehicle back to the active garage asynchronously.
     *
     * @param vehicleId identifier of the archived vehicle
     * @param callback  receives {@code true} if restored, or {@code false} if uninitialized or failed
     */
    public void restoreVehicleAsync(long vehicleId, ResultCallback<Boolean> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(false);
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            boolean ok = RepositoryProvider.get().getVehicles().restoreVehicleSync(vehicleId);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(ok));
        });
    }

    /**
     * Permanently deletes an archived vehicle and its associated data asynchronously.
     *
     * @param vehicleId identifier of the archived vehicle
     * @param callback  receives {@code true} if deleted, or {@code false} if uninitialized or failed
     */
    public void permanentlyDeleteArchivedVehicleAsync(long vehicleId, ResultCallback<Boolean> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(false);
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            boolean ok = RepositoryProvider.get().getVehicles().permanentlyDeleteArchivedVehicleSync(vehicleId);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(ok));
        });
    }

    /**
     * Returns recent activity feed entries for a vehicle profile synchronously.
     *
     * @param vehicleId identifier of the vehicle
     * @return list of {@link ActivityFeedItem} entries
     */
    public List<ActivityFeedItem> getProfileLogs(long vehicleId) {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getVehicles().getRecentActivitySync(vehicleId)
                : fallbackRepo.getVehicleProfileLogs(vehicleId);
    }

    /** Garage list payload pairing non-archived vehicles with the count of archived vehicles. */
    public static class GarageBundle {
        public final List<Vehicle> vehicles;
        public final int archivedCount;

        /**
         * Creates a garage bundle.
         *
         * @param vehicles      non-archived garage vehicles
         * @param archivedCount total number of archived vehicles
         */
        public GarageBundle(List<Vehicle> vehicles, int archivedCount) {
            this.vehicles = vehicles;
            this.archivedCount = archivedCount;
        }
    }

    /** Vehicle profile payload pairing a vehicle with its recent activity logs. */
    public static class VehicleProfileBundle {
        public final Vehicle vehicle;
        public final List<ActivityFeedItem> logs;

        /**
         * Creates a vehicle profile bundle.
         *
         * @param vehicle selected vehicle, or {@code null}
         * @param logs    recent activity logs for the vehicle
         */
        public VehicleProfileBundle(Vehicle vehicle, List<ActivityFeedItem> logs) {
            this.vehicle = vehicle;
            this.logs = logs;
        }
    }
}
