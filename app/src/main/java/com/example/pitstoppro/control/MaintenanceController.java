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

    /**
     * Returns all maintenance items for a vehicle synchronously, refreshing statuses in the fallback store when uninitialized.
     *
     * @param vehicleId identifier of the vehicle
     * @return list of {@link MaintenanceItem} entries
     */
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

    /**
     * Loads the active vehicle and its maintenance items asynchronously.
     *
     * @param callback receives the {@link MaintenanceTabBundle}, or may be {@code null}
     */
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

    /**
     * Loads a single maintenance item and its associated vehicle asynchronously.
     *
     * @param itemId   identifier of the maintenance item
     * @param callback receives the {@link MaintenanceDetailBundle}, or may be {@code null}
     */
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

    /**
     * Creates a new maintenance item asynchronously and re-evaluates due alerts.
     *
     * @param vehicleId        identifier of the vehicle
     * @param componentName    component or service name
     * @param intervalKm       recurring distance interval in km
     * @param earlyAlertKm     early warning distance threshold in km
     * @param lastServiceOdoKm odometer reading at last service in km
     * @param intervalDays     optional recurring time interval in days
     * @param earlyAlertDays   optional early warning threshold in days
     * @param callback         receives the created {@link MaintenanceItem}, or {@code null} if unavailable
     */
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

    /**
     * Updates a maintenance item's distance and optional time intervals asynchronously and re-evaluates due alerts.
     *
     * @param itemId         identifier of the maintenance item
     * @param intervalKm     recurring distance interval in km
     * @param earlyAlertKm   early warning distance threshold in km
     * @param intervalDays   optional recurring time interval in days
     * @param earlyAlertDays optional early warning threshold in days
     * @param onDone         optional completion callback
     */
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

    /**
     * Deletes a maintenance item asynchronously when Room storage is initialized.
     *
     * @param itemId identifier of the maintenance item
     * @param onDone optional completion callback
     */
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

    /**
     * Logs a completed service for a maintenance item asynchronously and re-evaluates due alerts.
     *
     * @param itemId     identifier of the maintenance item
     * @param odometerKm odometer reading when serviced in km
     * @param workshop   workshop or mechanic name
     * @param costPkr    service cost in PKR
     * @param notes      optional service notes
     * @param dateLabel  formatted display date string
     * @param onDone     optional completion callback
     */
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

    /**
     * Evaluates due maintenance alerts and returns current reminders asynchronously.
     *
     * @param callback receives the list of {@link Reminder} items, or an empty list if uninitialized
     */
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

    /**
     * Snoozes a reminder by the specified number of days asynchronously.
     *
     * @param reminderId identifier of the reminder
     * @param days       number of days to snooze
     * @param onDone     optional completion callback
     */
    public void snoozeReminderAsync(long reminderId, int days, Runnable onDone) {
        if (!RepositoryProvider.isInitialized()) return;
        RepositoryProvider.executeAsync(() -> {
            RepositoryProvider.get().getMaintenance().snoozeReminderSync(reminderId, days);
            if (onDone != null) MainThreadHelper.post(onDone);
        });
    }

    /**
     * Dismisses a reminder asynchronously.
     *
     * @param reminderId identifier of the reminder
     * @param onDone     optional completion callback
     */
    public void dismissReminderAsync(long reminderId, Runnable onDone) {
        if (!RepositoryProvider.isInitialized()) return;
        RepositoryProvider.executeAsync(() -> {
            RepositoryProvider.get().getMaintenance().dismissReminderSync(reminderId);
            if (onDone != null) MainThreadHelper.post(onDone);
        });
    }

    /**
     * Returns a maintenance item by ID synchronously.
     *
     * @param itemId identifier of the maintenance item
     * @return matching {@link MaintenanceItem}, or {@code null} if not found
     */
    public MaintenanceItem getItemById(long itemId) {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getMaintenance().getItemByIdSync(itemId)
                : fallbackRepo.getMaintenanceItemById(itemId);
    }

    /**
     * Updates a maintenance item's distance interval and early-alert threshold in memory and refreshes statuses.
     * Ignored if {@code item} is {@code null} or {@code intervalKm <= 0}.
     *
     * @param item         item to update
     * @param intervalKm   new recurring distance interval in km
     * @param earlyAlertKm new early warning distance threshold in km (clamped to &ge; 0)
     */
    public void updateInterval(MaintenanceItem item, double intervalKm, double earlyAlertKm) {
        if (item == null || intervalKm <= 0) return;
        item.setIntervalKm(intervalKm);
        item.setEarlyAlertKm(Math.max(0, earlyAlertKm));
        Vehicle v = fallbackRepo.getVehicleById(item.getVehicleId());
        if (v != null) {
            fallbackRepo.refreshMaintenanceStatuses(v);
        }
    }

    /**
     * Logs a completed service in the in-memory {@link MockDataProvider} fallback store.
     *
     * @param item       maintenance item serviced
     * @param odometerKm odometer reading when serviced in km
     * @param workshop   workshop name
     * @param costPkr    service cost in PKR
     * @param notes      optional notes
     * @param dateLabel  formatted display date string
     */
    public void logCompletedService(MaintenanceItem item, double odometerKm, String workshop,
                                    double costPkr, String notes, String dateLabel) {
        fallbackRepo.logCompletedService(item, odometerKm, workshop, costPkr, notes, dateLabel);
    }

    /** Combined maintenance overview bundle containing active vehicle and grouped maintenance items. */
    public static class MaintenanceTabBundle {
        public final Vehicle activeVehicle;
        public final List<MaintenanceItem> items;

        /**
         * Creates a maintenance overview bundle.
         *
         * @param activeVehicle active vehicle, or {@code null}
         * @param items         maintenance items belonging to the active vehicle
         */
        public MaintenanceTabBundle(Vehicle activeVehicle, List<MaintenanceItem> items) {
            this.activeVehicle = activeVehicle;
            this.items = items;
        }
    }

    /** Detail bundle pairing a single maintenance item with its vehicle and historical service logs. */
    public static class MaintenanceDetailBundle {
        public final MaintenanceItem item;
        public final Vehicle vehicle;

        /**
         * Creates a maintenance item detail bundle.
         *
         * @param item    selected maintenance item, or {@code null}
         * @param vehicle associated vehicle, or {@code null}
         */
        public MaintenanceDetailBundle(MaintenanceItem item, Vehicle vehicle) {
            this.item = item;
            this.vehicle = vehicle;
        }
    }
}
