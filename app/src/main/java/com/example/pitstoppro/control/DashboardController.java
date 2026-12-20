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

    public Vehicle getActiveVehicle() {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getVehicles().getActiveVehicleSync()
                : fallbackRepo.getActiveVehicle();
    }

    public List<Vehicle> getAllVehicles() {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getVehicles().getGarageVehiclesSync()
                : fallbackRepo.getVehicles();
    }

    public void selectVehicle(long vehicleId) {
        if (RepositoryProvider.isInitialized()) {
            RepositoryProvider.get().getVehicles().selectActiveVehicleSync(vehicleId);
        } else {
            fallbackRepo.setActiveVehicle(vehicleId);
        }
    }

    public MaintenanceItem getNextMaintenanceHighlight(long vehicleId) {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getVehicles().getPrimaryDashboardMaintenanceSync(vehicleId)
                : fallbackRepo.getPrimaryDashboardMaintenance(vehicleId);
    }

    public List<ActivityFeedItem> getRecentActivity(long vehicleId) {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getVehicles().getRecentActivitySync(vehicleId, true)
                : fallbackRepo.getRecentActivityForVehicle(vehicleId);
    }
}
