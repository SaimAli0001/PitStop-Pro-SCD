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

    public List<Vehicle> getGarageVehicles() {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getVehicles().getGarageVehiclesSync()
                : fallbackRepo.getVehicles();
    }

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

    public Vehicle getVehicleById(long vehicleId) {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getVehicles().getVehicleByIdSync(vehicleId)
                : fallbackRepo.getVehicleById(vehicleId);
    }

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

    public Vehicle getActiveVehicle() {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getVehicles().getActiveVehicleSync()
                : fallbackRepo.getActiveVehicle();
    }

    public void getActiveVehicleAsync(ResultCallback<Vehicle> callback) {
        getVehicleByIdOrActiveAsync(-1L, callback);
    }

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

    public static final class FuelVehicleContext {
        public final List<Vehicle> nonArchivedVehicles;
        public final VehicleAssociationPolicy.VehicleResolutionResult explicitResolution;
        public final Vehicle activeGarageVehicle;
        public final boolean fromStationPrompt;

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

    public void selectActiveVehicle(long vehicleId) {
        if (RepositoryProvider.isInitialized()) {
            RepositoryProvider.get().getVehicles().selectActiveVehicleSync(vehicleId);
        } else {
            fallbackRepo.setActiveVehicle(vehicleId);
        }
    }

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

    public boolean removeVehicleFromGarage(long vehicleId) {
        if (RepositoryProvider.isInitialized()) {
            return RepositoryProvider.get().getVehicles().archiveVehicleSync(vehicleId);
        }
        return fallbackRepo.archiveVehicle(vehicleId);
    }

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

    public List<ActivityFeedItem> getProfileLogs(long vehicleId) {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getVehicles().getRecentActivitySync(vehicleId)
                : fallbackRepo.getVehicleProfileLogs(vehicleId);
    }

    public static class GarageBundle {
        public final List<Vehicle> vehicles;
        public final int archivedCount;

        public GarageBundle(List<Vehicle> vehicles, int archivedCount) {
            this.vehicles = vehicles;
            this.archivedCount = archivedCount;
        }
    }

    public static class VehicleProfileBundle {
        public final Vehicle vehicle;
        public final List<ActivityFeedItem> logs;

        public VehicleProfileBundle(Vehicle vehicle, List<ActivityFeedItem> logs) {
            this.vehicle = vehicle;
            this.logs = logs;
        }
    }
}
