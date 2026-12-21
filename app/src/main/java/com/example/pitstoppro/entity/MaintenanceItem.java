package com.example.pitstoppro.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Configurable maintenance component item supporting km and optional date intervals + 4 states. */
public class MaintenanceItem {
    private long itemId;
    private long vehicleId;
    private String componentName;
    private String dashboardTitle;
    private double intervalKm;
    private double earlyAlertKm;
    private Integer intervalDays;
    private Integer earlyAlertDays;
    private double lastServiceOdometerKm;
    private Long lastServiceAt;
    private String lastServiceDateLabel;
    private double dueAtOdometerKm;
    private Long dueAtDate;
    private MaintenanceStatus status;
    private boolean enabled = true;
    private final List<ServiceRecord> serviceHistory = new ArrayList<>();

    public MaintenanceItem(long itemId, long vehicleId, String componentName, String dashboardTitle,
                           double intervalKm, double earlyAlertKm, double lastServiceOdometerKm,
                           String lastServiceDateLabel, double dueAtOdometerKm,
                           MaintenanceStatus status) {
        this.itemId = itemId;
        this.vehicleId = vehicleId;
        this.componentName = componentName;
        this.dashboardTitle = dashboardTitle;
        this.intervalKm = intervalKm;
        this.earlyAlertKm = earlyAlertKm;
        this.lastServiceOdometerKm = lastServiceOdometerKm;
        this.lastServiceDateLabel = lastServiceDateLabel;
        this.dueAtOdometerKm = dueAtOdometerKm;
        this.status = status;
    }

    /** Returns remaining distance (km) until {@code dueAtOdometerKm}; negative values indicate overdue distance. */
    public double remainingKm(double currentKm) {
        return dueAtOdometerKm - currentKm;
    }

    /** Evaluates and updates {@link MaintenanceStatus} using the current odometer reading and system clock. */
    public MaintenanceStatus updateStatus(double currentKm) {
        return updateStatus(currentKm, System.currentTimeMillis());
    }

    /**
     * Evaluates and updates {@link MaintenanceStatus} against both odometer and optional calendar thresholds.
     *
     * @param currentKm vehicle's current estimated odometer (km)
     * @param nowMillis reference timestamp in epoch milliseconds
     * @return updated maintenance status
     */
    public MaintenanceStatus updateStatus(double currentKm, long nowMillis) {
        boolean hasKmSchedule = intervalKm > 0;
        boolean hasDateSchedule = intervalDays != null && intervalDays > 0 && dueAtDate != null;
        if (!hasKmSchedule && !hasDateSchedule) {
            status = MaintenanceStatus.NOT_CONFIGURED;
            return status;
        }
        MaintenanceStatus kmState = MaintenanceStatus.NOT_CONFIGURED;
        if (hasKmSchedule) {
            double rem = remainingKm(currentKm);
            if (rem <= 0) kmState = MaintenanceStatus.OVERDUE;
            else if (rem <= earlyAlertKm) kmState = MaintenanceStatus.DUE_SOON;
            else kmState = MaintenanceStatus.ON_TRACK;
        }
        MaintenanceStatus dateState = MaintenanceStatus.NOT_CONFIGURED;
        if (hasDateSchedule) {
            long alertDays = earlyAlertDays != null ? Math.max(0, earlyAlertDays) : 7L;
            long remainingMs = dueAtDate - nowMillis;
            long remainingDays = (long) Math.floor(remainingMs / 86_400_000.0);
            if (remainingMs <= 0) dateState = MaintenanceStatus.OVERDUE;
            else if (remainingDays <= alertDays) dateState = MaintenanceStatus.DUE_SOON;
            else dateState = MaintenanceStatus.ON_TRACK;
        }
        status = worstStatus(kmState, dateState);
        return status;
    }

    private static MaintenanceStatus worstStatus(MaintenanceStatus a, MaintenanceStatus b) {
        if (a == MaintenanceStatus.OVERDUE || b == MaintenanceStatus.OVERDUE) return MaintenanceStatus.OVERDUE;
        if (a == MaintenanceStatus.DUE_SOON || b == MaintenanceStatus.DUE_SOON) return MaintenanceStatus.DUE_SOON;
        if (a == MaintenanceStatus.ON_TRACK || b == MaintenanceStatus.ON_TRACK) return MaintenanceStatus.ON_TRACK;
        return MaintenanceStatus.NOT_CONFIGURED;
    }

    /** Resets service baseline to {@code km} at the current time and recalculates next due targets. */
    public void markServiced(double km) {
        markServiced(km, System.currentTimeMillis());
    }

    /**
     * Resets service baseline to {@code km} and {@code servicedAtMillis}, refreshing next due odometer/date.
     *
     * @param km odometer reading at completion (km)
     * @param servicedAtMillis completion timestamp in epoch milliseconds
     */
    public void markServiced(double km, long servicedAtMillis) {
        this.lastServiceOdometerKm = km;
        this.lastServiceAt = servicedAtMillis;
        this.dueAtOdometerKm = intervalKm > 0 ? km + intervalKm : km;
        if (intervalDays != null && intervalDays > 0) {
            LocalDate dueDate = Instant.ofEpochMilli(servicedAtMillis)
                    .atZone(ZoneId.systemDefault()).toLocalDate().plusDays(intervalDays);
            this.dueAtDate = dueDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        }
        updateStatus(km, servicedAtMillis);
    }

    public int getUsedPercent(double currentKm) {
        if (intervalKm <= 0) return 0;
        double driven = Math.max(0.0, currentKm - lastServiceOdometerKm);
        int pct = (int) Math.round((driven / intervalKm) * 100.0);
        return Math.max(0, Math.min(100, pct));
    }

    public double getDrivenSinceLastService(double currentKm) {
        return Math.max(0.0, currentKm - lastServiceOdometerKm);
    }

    public long getItemId() { return itemId; }
    public long getVehicleId() { return vehicleId; }
    public String getComponentName() { return componentName; }
    public String getDashboardTitle() { return dashboardTitle; }
    public double getIntervalKm() { return intervalKm; }
    public void setIntervalKm(double intervalKm) {
        this.intervalKm = intervalKm;
        this.dueAtOdometerKm = this.lastServiceOdometerKm + intervalKm;
    }
    public double getEarlyAlertKm() { return earlyAlertKm; }
    public void setEarlyAlertKm(double earlyAlertKm) { this.earlyAlertKm = earlyAlertKm; }
    public Integer getIntervalDays() { return intervalDays; }
    public void setIntervalDays(Integer intervalDays) {
        this.intervalDays = intervalDays;
        if (intervalDays != null && intervalDays > 0 && lastServiceAt != null) {
            LocalDate dueDate = Instant.ofEpochMilli(lastServiceAt)
                    .atZone(ZoneId.systemDefault()).toLocalDate().plusDays(intervalDays);
            this.dueAtDate = dueDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        } else if (intervalDays == null || intervalDays <= 0) {
            this.dueAtDate = null;
        }
    }
    public Integer getEarlyAlertDays() { return earlyAlertDays; }
    public void setEarlyAlertDays(Integer earlyAlertDays) { this.earlyAlertDays = earlyAlertDays; }
    public Long getLastServiceAt() { return lastServiceAt; }
    public void setLastServiceAt(Long lastServiceAt) { this.lastServiceAt = lastServiceAt; }
    public double getLastServiceOdometerKm() { return lastServiceOdometerKm; }
    public void setLastServiceOdometerKm(double lastServiceOdometerKm) { this.lastServiceOdometerKm = lastServiceOdometerKm; }
    public String getLastServiceDateLabel() { return lastServiceDateLabel; }
    public void setLastServiceDateLabel(String lastServiceDateLabel) { this.lastServiceDateLabel = lastServiceDateLabel; }
    public double getDueAtOdometerKm() { return dueAtOdometerKm; }
    public void setDueAtOdometerKm(double dueAtOdometerKm) { this.dueAtOdometerKm = dueAtOdometerKm; }
    public Long getDueAtDate() { return dueAtDate; }
    public void setDueAtDate(Long dueAtDate) { this.dueAtDate = dueAtDate; }
    public MaintenanceStatus getStatus() { return status; }
    public void setStatus(MaintenanceStatus status) { this.status = status; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public List<ServiceRecord> getServiceHistory() { return serviceHistory; }
}
