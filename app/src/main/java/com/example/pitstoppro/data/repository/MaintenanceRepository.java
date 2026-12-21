package com.example.pitstoppro.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.example.pitstoppro.service.AppLifecycleQuiesceCoordinator;
import com.example.pitstoppro.service.NotificationHelper;

import com.example.pitstoppro.data.dao.MaintenanceDao;
import com.example.pitstoppro.data.dao.VehicleDao;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.local.entity.ExpenseEntity;
import com.example.pitstoppro.data.local.entity.MaintenanceItemEntity;
import com.example.pitstoppro.data.local.entity.ReminderEntity;
import com.example.pitstoppro.data.local.entity.ServiceRecordEntity;
import com.example.pitstoppro.data.local.entity.VehicleEntity;
import com.example.pitstoppro.data.mapper.EntityMapper;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.entity.Reminder;
import com.example.pitstoppro.entity.ServiceRecord;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Room-backed repository owning maintenance items, service history (with optional 1:1 expense),
 * and due/overdue Reminder records.
 */
public class MaintenanceRepository {
    private final Context appContext;
    private final MaintenanceDao maintenanceDao;
    private final VehicleDao vehicleDao;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    /**
     * Creates a maintenance repository backed by the given Room database.
     *
     * @param appContext optional context used to post reminder notifications (stored as app context)
     * @param db Room database providing {@link MaintenanceDao} and {@link VehicleDao}
     */
    public MaintenanceRepository(Context appContext, PitStopDatabase db) {
        this.appContext = appContext == null ? null : appContext.getApplicationContext();
        this.maintenanceDao = db.maintenanceDao();
        this.vehicleDao = db.vehicleDao();
    }

    /**
     * Synchronously loads all maintenance items for a vehicle, updates and persists any changed
     * due status against the vehicle's current odometer and wall clock, and attaches service history.
     *
     * @param vehicleId target vehicle ID
     * @return hydrated list of {@link MaintenanceItem} domain objects
     */
    public List<MaintenanceItem> getItemsForVehicleSync(long vehicleId) {
        VehicleEntity v = vehicleDao.getVehicleByIdIncludingArchivedSync(vehicleId);
        double odo = v != null ? v.currentOdometerKm : 0.0;
        long now = System.currentTimeMillis();

        List<MaintenanceItemEntity> entities = maintenanceDao.getItemsForVehicleSync(vehicleId);
        List<MaintenanceItem> items = new ArrayList<>();
        for (MaintenanceItemEntity e : entities) {
            MaintenanceItem domain = EntityMapper.toDomain(e);
            if (domain == null) continue;
            MaintenanceStatus prev = domain.getStatus();
            MaintenanceStatus updated = domain.updateStatus(odo, now);
            if (updated != prev) {
                e.status = updated;
                maintenanceDao.updateItem(e);
            }
            for (ServiceRecordEntity sr : maintenanceDao.getServiceHistoryForItemSync(e.itemId)) {
                domain.getServiceHistory().add(EntityMapper.toDomain(sr));
            }
            items.add(domain);
        }
        return items;
    }

    /**
     * Synchronously fetches a single maintenance item by ID, refreshes its in-memory status
     * against the owning vehicle's odometer, and attaches its service history.
     *
     * @param itemId maintenance item row ID
     * @return hydrated {@link MaintenanceItem}, or {@code null} if not found
     */
    public MaintenanceItem getItemByIdSync(long itemId) {
        MaintenanceItemEntity e = maintenanceDao.getItemByIdSync(itemId);
        if (e == null) return null;
        VehicleEntity v = vehicleDao.getVehicleByIdIncludingArchivedSync(e.vehicleId);
        double odo = v != null ? v.currentOdometerKm : 0.0;
        MaintenanceItem domain = EntityMapper.toDomain(e);
        domain.updateStatus(odo, System.currentTimeMillis());
        for (ServiceRecordEntity sr : maintenanceDao.getServiceHistoryForItemSync(itemId)) {
            domain.getServiceHistory().add(EntityMapper.toDomain(sr));
        }
        return domain;
    }

    /**
     * Synchronously creates and persists a new enabled maintenance item seeded from the supplied
     * baseline odometer reading and current timestamp, computing initial due targets and status.
     *
     * @param vehicleId owning vehicle ID
     * @param componentName component display name (trimmed before saving)
     * @param intervalKm service interval in kilometres (clamped to {@code >= 0})
     * @param earlyAlertKm early warning window in kilometres (clamped to {@code >= 0})
     * @param lastServiceOdoKm baseline last-serviced odometer reading in kilometres
     * @param intervalDays optional time-based service interval in days, or {@code null}
     * @param earlyAlertDays optional early warning window in days (defaults to {@code 7})
     * @return persisted {@link MaintenanceItem} domain object
     */
    public MaintenanceItem createItemSync(long vehicleId, String componentName,
                                          double intervalKm, double earlyAlertKm,
                                          double lastServiceOdoKm, Integer intervalDays,
                                          Integer earlyAlertDays) {
        long now = System.currentTimeMillis();
        MaintenanceItemEntity e = new MaintenanceItemEntity();
        e.vehicleId = vehicleId;
        e.componentName = componentName.trim();
        e.dashboardTitle = componentName.trim();
        e.intervalKm = Math.max(0, intervalKm);
        e.earlyAlertKm = Math.max(0, earlyAlertKm);
        e.intervalDays = (intervalDays != null && intervalDays > 0) ? intervalDays : null;
        e.earlyAlertDays = (earlyAlertDays != null && earlyAlertDays >= 0) ? earlyAlertDays : 7;
        e.lastServiceOdometerKm = Math.max(0, lastServiceOdoKm);
        e.lastServiceAt = now;
        e.lastServiceDateLabel = "Baseline";
        e.dueAtOdometerKm = intervalKm > 0 ? lastServiceOdoKm + intervalKm : lastServiceOdoKm;
        if (e.intervalDays != null) {
            LocalDate dueDate = Instant.ofEpochMilli(now)
                    .atZone(ZoneId.systemDefault()).toLocalDate().plusDays(e.intervalDays);
            e.dueAtDate = dueDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        }
        e.enabled = true;

        VehicleEntity v = vehicleDao.getVehicleByIdIncludingArchivedSync(vehicleId);
        double currentOdo = v != null ? v.currentOdometerKm : lastServiceOdoKm;
        MaintenanceItem domain = EntityMapper.toDomain(e);
        e.status = domain.updateStatus(currentOdo, now);

        long id = maintenanceDao.insertItem(e);
        e.itemId = id;
        return EntityMapper.toDomain(e);
    }

    /**
     * Synchronously updates a maintenance item's distance/time intervals, recomputes due targets
     * and status from the last service record and current odometer, and persists the changes.
     *
     * @param itemId maintenance item row ID
     * @param intervalKm updated distance interval in kilometres (clamped to {@code >= 0})
     * @param earlyAlertKm updated early warning window in kilometres (clamped to {@code >= 0})
     * @param intervalDays optional time interval in days; {@code null} or non-positive clears due date
     * @param earlyAlertDays optional early warning days; {@code null} or negative retains current value
     */
    public void updateItemIntervalSync(long itemId, double intervalKm, double earlyAlertKm,
                                       Integer intervalDays, Integer earlyAlertDays) {
        MaintenanceItemEntity e = maintenanceDao.getItemByIdSync(itemId);
        if (e == null) return;
        e.intervalKm = Math.max(0, intervalKm);
        e.earlyAlertKm = Math.max(0, earlyAlertKm);
        e.dueAtOdometerKm = e.intervalKm > 0 ? e.lastServiceOdometerKm + e.intervalKm : e.lastServiceOdometerKm;
        e.intervalDays = (intervalDays != null && intervalDays > 0) ? intervalDays : null;
        e.earlyAlertDays = (earlyAlertDays != null && earlyAlertDays >= 0) ? earlyAlertDays : e.earlyAlertDays;
        if (e.intervalDays != null) {
            long baseAt = e.lastServiceAt != null ? e.lastServiceAt : System.currentTimeMillis();
            LocalDate dueDate = Instant.ofEpochMilli(baseAt)
                    .atZone(ZoneId.systemDefault()).toLocalDate().plusDays(e.intervalDays);
            e.dueAtDate = dueDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        } else {
            e.dueAtDate = null;
        }
        VehicleEntity v = vehicleDao.getVehicleByIdIncludingArchivedSync(e.vehicleId);
        double currentOdo = v != null ? v.currentOdometerKm : e.lastServiceOdometerKm;
        MaintenanceItem domain = EntityMapper.toDomain(e);
        e.status = domain.updateStatus(currentOdo, System.currentTimeMillis());
        maintenanceDao.updateItem(e);
    }

    /**
     * Synchronously deletes the maintenance item with the given ID.
     *
     * @param itemId maintenance item row ID
     */
    public void deleteItemSync(long itemId) {
        maintenanceDao.deleteItem(itemId);
    }

    /**
     * Synchronously records a completed service for a maintenance item in a transaction, creates a
     * linked maintenance expense when {@code costPkr > 0}, advances the vehicle odometer if higher,
     * and marks any active reminder for the item {@code "RESOLVED"}.
     *
     * @param itemId maintenance item row ID
     * @param odoKm odometer reading at service completion in kilometres
     * @param workshop workshop name (defaults to {@code "Workshop"} if blank)
     * @param costPkr service cost in PKR; an expense row is created only when greater than zero
     * @param notes service notes (defaults to {@code "Standard Service"} if blank)
     * @param dateLabel formatted display date label
     */
    public void logCompletedServiceSync(long itemId, double odoKm, String workshop,
                                        double costPkr, String notes, String dateLabel) {
        MaintenanceItemEntity e = maintenanceDao.getItemByIdSync(itemId);
        if (e == null) return;
        long now = System.currentTimeMillis();

        MaintenanceItem domain = EntityMapper.toDomain(e);
        domain.markServiced(odoKm, now);
        e.lastServiceOdometerKm = domain.getLastServiceOdometerKm();
        e.lastServiceAt = domain.getLastServiceAt();
        e.lastServiceDateLabel = dateLabel;
        e.dueAtOdometerKm = domain.getDueAtOdometerKm();
        e.dueAtDate = domain.getDueAtDate();
        e.status = domain.getStatus();

        ServiceRecordEntity sr = new ServiceRecordEntity();
        sr.vehicleId = e.vehicleId;
        sr.maintenanceItemId = e.itemId;
        sr.odometerKm = odoKm;
        sr.serviceType = e.componentName;
        sr.workshopName = (workshop == null || workshop.trim().isEmpty()) ? "Workshop" : workshop.trim();
        sr.notes = (notes == null || notes.trim().isEmpty()) ? "Standard Service" : notes.trim();
        sr.amountPkr = BigDecimal.valueOf(Math.max(0, costPkr));
        sr.dateLabel = dateLabel;
        sr.servicedAt = now;

        ExpenseEntity expense = null;
        if (costPkr > 0) {
            expense = new ExpenseEntity();
            expense.vehicleId = e.vehicleId;
            expense.expenseType = ExpenseEntity.TYPE_SERVICE;
            expense.category = "Maintenance";
            expense.amountPkr = BigDecimal.valueOf(costPkr);
            expense.description = e.componentName + " Service";
            expense.dateLabel = dateLabel;
            expense.incurredAt = now;
        }

        maintenanceDao.logServiceTransaction(e, sr, expense);

        VehicleEntity veh = vehicleDao.getVehicleByIdIncludingArchivedSync(e.vehicleId);
        if (veh != null && odoKm > veh.currentOdometerKm) {
            vehicleDao.updateOdometer(e.vehicleId, odoKm, now);
        }

        // Mark prior active reminders for this item resolved after servicing.
        ReminderEntity existingReminder = maintenanceDao.getLatestActiveReminderForItemSync(itemId);
        if (existingReminder != null) {
            maintenanceDao.updateReminderStatus(existingReminder.reminderId, "RESOLVED", null);
        }
    }

    /** Evaluates all enabled items across all active vehicles and creates Reminder rows for newly due/overdue alerts. */
    public List<ReminderEntity> evaluateDueAlertsSync() {
        long capturedGen = AppLifecycleQuiesceCoordinator.currentGeneration();
        if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
            return Collections.emptyList();
        }
        long now = System.currentTimeMillis();
        List<ReminderEntity> newlyTriggered = new ArrayList<>();
        for (MaintenanceItemEntity e : maintenanceDao.getAllEnabledItemsSync()) {
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                return Collections.emptyList();
            }
            VehicleEntity v = vehicleDao.getActiveGarageVehicleByIdSync(e.vehicleId);
            if (v == null) continue;
            MaintenanceItem domain = EntityMapper.toDomain(e);
            MaintenanceStatus newStatus = domain.updateStatus(v.currentOdometerKm, now);
            if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                return Collections.emptyList();
            }
            if (newStatus != e.status) {
                e.status = newStatus;
                maintenanceDao.updateItem(e);
            }
            if (newStatus == MaintenanceStatus.DUE_SOON || newStatus == MaintenanceStatus.OVERDUE) {
                ReminderEntity existing = maintenanceDao.getLatestActiveReminderForItemSync(e.itemId);
                boolean snoozed = existing != null && "SNOOZED".equals(existing.status)
                        && existing.snoozedUntil != null && existing.snoozedUntil > now;
                if (!snoozed && existing == null) {
                    if (!AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
                        return Collections.emptyList();
                    }
                    ReminderEntity r = new ReminderEntity();
                    r.vehicleId = v.vehicleId;
                    r.maintenanceItemId = e.itemId;
                    r.title = v.make + " " + v.model + ": " + e.componentName
                            + (newStatus == MaintenanceStatus.OVERDUE ? " overdue" : " due soon");
                    r.message = buildAlertMessage(domain, v.currentOdometerKm, newStatus);
                    r.triggerOdometerKm = e.dueAtOdometerKm;
                    r.triggerAt = e.dueAtDate;
                    r.status = "PENDING";
                    r.createdAt = now;
                    r.reminderId = maintenanceDao.insertReminder(r);
                    newlyTriggered.add(r);
                }
            }
        }
        if (appContext != null && !newlyTriggered.isEmpty()
                && AppLifecycleQuiesceCoordinator.isGenerationActive(capturedGen)) {
            NotificationHelper.notifyMaintenanceReminders(appContext, newlyTriggered, this);
        }
        return newlyTriggered;
    }

    private static String buildAlertMessage(MaintenanceItem item, double currentOdo, MaintenanceStatus st) {
        if (item.getIntervalKm() > 0) {
            double rem = item.remainingKm(currentOdo);
            if (st == MaintenanceStatus.OVERDUE) {
                return "Overdue by " + Math.round(Math.abs(rem)) + " km (due at " + Math.round(item.getDueAtOdometerKm()) + " km).";
            }
            return "Due in " + Math.max(0, Math.round(rem)) + " km (at " + Math.round(item.getDueAtOdometerKm()) + " km).";
        }
        return st == MaintenanceStatus.OVERDUE ? "Scheduled service date has passed." : "Scheduled service date is approaching.";
    }

    /**
     * Synchronously retrieves all persisted maintenance reminders.
     *
     * @return list of mapped {@link Reminder} domain objects
     */
    public List<Reminder> getRemindersSync() {
        List<Reminder> list = new ArrayList<>();
        for (ReminderEntity e : maintenanceDao.getAllRemindersSync()) {
            list.add(EntityMapper.toDomain(e));
        }
        return list;
    }

    /**
     * Synchronously marks a reminder as {@code "SENT"}.
     *
     * @param reminderId reminder row ID
     */
    public void markReminderSentSync(long reminderId) {
        maintenanceDao.updateReminderStatus(reminderId, "SENT", null);
    }

    /**
     * Synchronously marks a reminder as {@code "SNOOZED"} for the specified number of days from now.
     *
     * @param reminderId reminder row ID
     * @param days number of days to snooze the reminder
     */
    public void snoozeReminderSync(long reminderId, int days) {
        long until = System.currentTimeMillis() + (days * 86_400_000L);
        maintenanceDao.updateReminderStatus(reminderId, "SNOOZED", until);
    }

    /**
     * Synchronously marks a reminder as {@code "DISMISSED"}.
     *
     * @param reminderId reminder row ID
     */
    public void dismissReminderSync(long reminderId) {
        maintenanceDao.updateReminderStatus(reminderId, "DISMISSED", null);
    }

    /**
     * Loads maintenance items for a vehicle on {@link PitStopDatabase#DB_EXECUTOR} and delivers
     * them to {@code callback} on the main thread.
     *
     * @param vehicleId target vehicle ID
     * @param callback main-thread callback receiving the item list, or {@code null}
     */
    public void getItemsAsync(long vehicleId, ResultCallback<List<MaintenanceItem>> callback) {
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            List<MaintenanceItem> items = getItemsForVehicleSync(vehicleId);
            if (callback != null) {
                mainHandler.post(() -> callback.onResult(items));
            }
        });
    }
}
