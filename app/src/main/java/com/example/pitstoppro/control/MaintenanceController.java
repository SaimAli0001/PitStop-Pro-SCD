package com.example.pitstoppro.control;

import com.example.pitstoppro.utils.MainThreadHelper;

import com.example.pitstoppro.data.MockDataProvider;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.ResultCallback;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.Reminder;
import com.example.pitstoppro.entity.Vehicle;

import java.util.Collections;
import java.util.List;

/** Orchestrates maintenance item creation, interval editing, due evaluation, service logging, and reminders. */
public class MaintenanceController {
    private final MockDataProvider fallbackRepo = MockDataProvider.getInstance();

    public List<MaintenanceItem> getMaintenanceItems(long vehicleId) {
        if (RepositoryProvider.isInitialized()) {
            return RepositoryProvider.get().getMaintenance().getItemsForVehicleSync(vehicleId);
        }
        Vehicle v = fallbackRepo.getVehicleById(vehicleId);
        if (v != null) {
            fallbackRepo.refreshMaintenanceStatuses(v);
        }
        return fallbackRepo.getMaintenanceItemsForVehicle(vehicleId);
    }

    public void getMaintenanceTabBundleAsync(ResultCallback<MaintenanceTabBundle> callback) {
        if (!RepositoryProvider.isInitialized()) {
            Vehicle active = fallbackRepo.getActiveVehicle();
            List<MaintenanceItem> items = active == null ? Collections.emptyList()
                    : getMaintenanceItems(active.getVehicleId());
            if (callback != null) callback.onResult(new MaintenanceTabBundle(active, items));
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            Vehicle active = RepositoryProvider.get().getVehicles().getActiveVehicleSync();
            List<MaintenanceItem> items = active == null ? Collections.emptyList()
                    : RepositoryProvider.get().getMaintenance().getItemsForVehicleSync(active.getVehicleId());
            MaintenanceTabBundle bundle = new MaintenanceTabBundle(active, items);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(bundle));
        });
    }

    public void getItemDetailBundleAsync(long itemId, ResultCallback<MaintenanceDetailBundle> callback) {
        if (!RepositoryProvider.isInitialized()) {
            MaintenanceItem item = fallbackRepo.getMaintenanceItemById(itemId);
            Vehicle v = item == null ? null : fallbackRepo.getVehicleById(item.getVehicleId());
            if (callback != null) callback.onResult(new MaintenanceDetailBundle(item, v));
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            MaintenanceItem item = RepositoryProvider.get().getMaintenance().getItemByIdSync(itemId);
            Vehicle v = item == null ? null
                    : RepositoryProvider.get().getVehicles().getVehicleByIdSync(item.getVehicleId());
            MaintenanceDetailBundle bundle = new MaintenanceDetailBundle(item, v);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(bundle));
        });
    }

    public void createItemAsync(long vehicleId, String componentName, double intervalKm,
                                double earlyAlertKm, double lastServiceOdoKm,
                                Integer intervalDays, Integer earlyAlertDays,
                                ResultCallback<MaintenanceItem> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(null);
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            MaintenanceItem created = RepositoryProvider.get().getMaintenance().createItemSync(
                    vehicleId, componentName, intervalKm, earlyAlertKm,
                    lastServiceOdoKm, intervalDays, earlyAlertDays);
            RepositoryProvider.get().getMaintenance().evaluateDueAlertsSync();
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(created));
        });
    }

    public void updateIntervalAsync(long itemId, double intervalKm, double earlyAlertKm,
                                    Integer intervalDays, Integer earlyAlertDays,
                                    Runnable onDone) {
        if (!RepositoryProvider.isInitialized()) {
            MaintenanceItem item = fallbackRepo.getMaintenanceItemById(itemId);
            updateInterval(item, intervalKm, earlyAlertKm);
            if (onDone != null) onDone.run();
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            RepositoryProvider.get().getMaintenance().updateItemIntervalSync(
                    itemId, intervalKm, earlyAlertKm, intervalDays, earlyAlertDays);
            RepositoryProvider.get().getMaintenance().evaluateDueAlertsSync();
            if (onDone != null) MainThreadHelper.post(onDone);
        });
    }

    public void deleteItemAsync(long itemId, Runnable onDone) {
        if (!RepositoryProvider.isInitialized()) {
            if (onDone != null) onDone.run();
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            RepositoryProvider.get().getMaintenance().deleteItemSync(itemId);
            if (onDone != null) MainThreadHelper.post(onDone);
        });
    }

    public void logCompletedServiceAsync(long itemId, double odometerKm, String workshop,
                                         double costPkr, String notes, String dateLabel,
                                         Runnable onDone) {
        if (!RepositoryProvider.isInitialized()) {
            MaintenanceItem item = fallbackRepo.getMaintenanceItemById(itemId);
            logCompletedService(item, odometerKm, workshop, costPkr, notes, dateLabel);
            if (onDone != null) onDone.run();
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            RepositoryProvider.get().getMaintenance().logCompletedServiceSync(
                    itemId, odometerKm, workshop, costPkr, notes, dateLabel);
            RepositoryProvider.get().getMaintenance().evaluateDueAlertsSync();
            if (onDone != null) MainThreadHelper.post(onDone);
        });
    }

    public void getRemindersAsync(ResultCallback<List<Reminder>> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(Collections.emptyList());
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            RepositoryProvider.get().getMaintenance().evaluateDueAlertsSync();
            List<Reminder> list = RepositoryProvider.get().getMaintenance().getRemindersSync();
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(list));
        });
    }

    public void snoozeReminderAsync(long reminderId, int days, Runnable onDone) {
        if (!RepositoryProvider.isInitialized()) return;
        RepositoryProvider.executeAsync(() -> {
            RepositoryProvider.get().getMaintenance().snoozeReminderSync(reminderId, days);
            if (onDone != null) MainThreadHelper.post(onDone);
        });
    }

    public void dismissReminderAsync(long reminderId, Runnable onDone) {
        if (!RepositoryProvider.isInitialized()) return;
        RepositoryProvider.executeAsync(() -> {
            RepositoryProvider.get().getMaintenance().dismissReminderSync(reminderId);
            if (onDone != null) MainThreadHelper.post(onDone);
        });
    }

    public MaintenanceItem getItemById(long itemId) {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getMaintenance().getItemByIdSync(itemId)
                : fallbackRepo.getMaintenanceItemById(itemId);
    }

    public void updateInterval(MaintenanceItem item, double intervalKm, double earlyAlertKm) {
        if (item == null || intervalKm <= 0) return;
        item.setIntervalKm(intervalKm);
        item.setEarlyAlertKm(Math.max(0, earlyAlertKm));
        Vehicle v = fallbackRepo.getVehicleById(item.getVehicleId());
        if (v != null) {
            fallbackRepo.refreshMaintenanceStatuses(v);
        }
    }

    public void logCompletedService(MaintenanceItem item, double odometerKm, String workshop,
                                    double costPkr, String notes, String dateLabel) {
        fallbackRepo.logCompletedService(item, odometerKm, workshop, costPkr, notes, dateLabel);
    }

    /** Combined maintenance overview bundle containing active vehicle and grouped maintenance items. */
    public static class MaintenanceTabBundle {
        public final Vehicle activeVehicle;
        public final List<MaintenanceItem> items;

        public MaintenanceTabBundle(Vehicle activeVehicle, List<MaintenanceItem> items) {
            this.activeVehicle = activeVehicle;
            this.items = items;
        }
    }

    /** Detail bundle pairing a single maintenance item with its vehicle and historical service logs. */
    public static class MaintenanceDetailBundle {
        public final MaintenanceItem item;
        public final Vehicle vehicle;

        public MaintenanceDetailBundle(MaintenanceItem item, Vehicle vehicle) {
            this.item = item;
            this.vehicle = vehicle;
        }
    }
}
