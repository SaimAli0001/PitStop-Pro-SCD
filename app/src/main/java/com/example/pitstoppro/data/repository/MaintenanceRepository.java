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

    public MaintenanceRepository(Context appContext, PitStopDatabase db) {
        this.appContext = appContext == null ? null : appContext.getApplicationContext();
        this.maintenanceDao = db.maintenanceDao();
        this.vehicleDao = db.vehicleDao();
    }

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

    public void deleteItemSync(long itemId) {
        maintenanceDao.deleteItem(itemId);
    }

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

    public List<Reminder> getRemindersSync() {
        List<Reminder> list = new ArrayList<>();
        for (ReminderEntity e : maintenanceDao.getAllRemindersSync()) {
            list.add(EntityMapper.toDomain(e));
        }
        return list;
    }

    public void markReminderSentSync(long reminderId) {
        maintenanceDao.updateReminderStatus(reminderId, "SENT", null);
    }

    public void snoozeReminderSync(long reminderId, int days) {
        long until = System.currentTimeMillis() + (days * 86_400_000L);
        maintenanceDao.updateReminderStatus(reminderId, "SNOOZED", until);
    }

    public void dismissReminderSync(long reminderId) {
        maintenanceDao.updateReminderStatus(reminderId, "DISMISSED", null);
    }

    public void getItemsAsync(long vehicleId, ResultCallback<List<MaintenanceItem>> callback) {
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            List<MaintenanceItem> items = getItemsForVehicleSync(vehicleId);
            if (callback != null) {
                mainHandler.post(() -> callback.onResult(items));
            }
        });
    }
}
