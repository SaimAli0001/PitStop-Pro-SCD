package com.example.pitstoppro.control;

import com.example.pitstoppro.utils.MainThreadHelper;

import com.example.pitstoppro.data.MockDataProvider;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.ResultCallback;
import com.example.pitstoppro.data.repository.VehicleRepository;
import com.example.pitstoppro.entity.ActivityFeedItem;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.Vehicle;

import java.util.ArrayList;
import java.util.List;

/** Orchestrates dashboard summary and recent activity presentation for the active vehicle. */
public class DashboardController {
    private final MockDataProvider fallbackRepo = MockDataProvider.getInstance();

    /**
     * Loads the dashboard bundle (garage vehicles, active vehicle, next maintenance highlight, and recent activity),
     * falling back to {@link MockDataProvider} when repositories are uninitialized.
     *
     * @param callback receives the {@link VehicleRepository.DashboardBundle}, or may be {@code null}
     */
    public void loadDashboardAsync(ResultCallback<VehicleRepository.DashboardBundle> callback) {
        if (!RepositoryProvider.isInitialized()) {
            Vehicle active = fallbackRepo.getActiveVehicle();
            MaintenanceItem next = active == null ? null : fallbackRepo.getPrimaryDashboardMaintenance(active.getVehicleId());
            List<ActivityFeedItem> feed = active == null ? new ArrayList<>() : fallbackRepo.getRecentActivityForVehicle(active.getVehicleId());
            if (callback != null) {
                callback.onResult(new VehicleRepository.DashboardBundle(
                        fallbackRepo.getVehicles(), active, next, feed));
            }
            return;
        }
        RepositoryProvider.get().getVehicles().getDashboardBundleAsync(callback);
    }

    /**
     * Selects the active vehicle asynchronously and invokes {@code onDone} on the main thread when complete.
     *
     * @param vehicleId identifier of the vehicle to activate
     * @param onDone    optional completion callback
     */
    public void selectVehicleAsync(long vehicleId, Runnable onDone) {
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
     * Returns the currently active vehicle synchronously.
     *
     * @return active {@link Vehicle}, or {@code null} if none is selected
     */
    public Vehicle getActiveVehicle() {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getVehicles().getActiveVehicleSync()
                : fallbackRepo.getActiveVehicle();
    }

    /**
     * Returns all vehicles in the garage synchronously.
     *
     * @return list of garage vehicles
     */
    public List<Vehicle> getAllVehicles() {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getVehicles().getGarageVehiclesSync()
                : fallbackRepo.getVehicles();
    }

    /**
     * Selects the active vehicle synchronously.
     *
     * @param vehicleId identifier of the vehicle to activate
     */
    public void selectVehicle(long vehicleId) {
        if (RepositoryProvider.isInitialized()) {
            RepositoryProvider.get().getVehicles().selectActiveVehicleSync(vehicleId);
        } else {
            fallbackRepo.setActiveVehicle(vehicleId);
        }
    }

    /**
     * Returns the primary upcoming or overdue maintenance item highlighted on the dashboard.
     *
     * @param vehicleId identifier of the vehicle to query
     * @return highlighted {@link MaintenanceItem}, or {@code null} if none exists
     */
    public MaintenanceItem getNextMaintenanceHighlight(long vehicleId) {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getVehicles().getPrimaryDashboardMaintenanceSync(vehicleId)
                : fallbackRepo.getPrimaryDashboardMaintenance(vehicleId);
    }

    /**
     * Returns the recent activity feed for a vehicle synchronously.
     *
     * @param vehicleId identifier of the vehicle to query
     * @return list of recent {@link ActivityFeedItem} entries
     */
    public List<ActivityFeedItem> getRecentActivity(long vehicleId) {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getVehicles().getRecentActivitySync(vehicleId, true)
                : fallbackRepo.getRecentActivityForVehicle(vehicleId);
    }
}
