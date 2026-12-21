package com.example.pitstoppro.entity;

/** Maintenance alert reminder entity. */
public class Reminder {
    private long reminderId;
    private long vehicleId;
    private long maintenanceItemId;
    private String title;
    private String message;
    private double triggerOdometerKm;
    private Long triggerAt;
    private String status;
    private Long snoozedUntil;
    private long createdAt;

    public Reminder(long reminderId, String title, double triggerOdometerKm, String status) {
        this(reminderId, 0L, 0L, title, "", triggerOdometerKm, null, status, null, System.currentTimeMillis());
    }

    public Reminder(long reminderId, long vehicleId, long maintenanceItemId, String title,
                    String message, double triggerOdometerKm, Long triggerAt,
                    String status, Long snoozedUntil, long createdAt) {
        this.reminderId = reminderId;
        this.vehicleId = vehicleId;
        this.maintenanceItemId = maintenanceItemId;
        this.title = title;
        this.message = message;
        this.triggerOdometerKm = triggerOdometerKm;
        this.triggerAt = triggerAt;
        this.status = status;
        this.snoozedUntil = snoozedUntil;
        this.createdAt = createdAt;
    }

    /** Transitions the reminder status to {@code SENT} after notification dispatch. */
    public void markSent() {
        this.status = "SENT";
    }

    /** Snoozes the reminder for the specified number of days from the current time. */
    public void snooze(int days) {
        this.status = "SNOOZED";
        this.snoozedUntil = System.currentTimeMillis() + (days * 86_400_000L);
    }

    public long getReminderId() { return reminderId; }
    public long getVehicleId() { return vehicleId; }
    public long getMaintenanceItemId() { return maintenanceItemId; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public double getTriggerOdometerKm() { return triggerOdometerKm; }
    public Long getTriggerAt() { return triggerAt; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getSnoozedUntil() { return snoozedUntil; }
    public long getCreatedAt() { return createdAt; }
}
