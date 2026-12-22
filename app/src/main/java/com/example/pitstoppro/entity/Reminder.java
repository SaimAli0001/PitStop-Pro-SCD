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

    /**
     * Creates a minimal maintenance reminder initialized with the current creation timestamp.
     *
     * @param reminderId reminder identifier
     * @param title reminder title
     * @param triggerOdometerKm odometer threshold that triggers the reminder (km)
     * @param status initial reminder status string
     */
    public Reminder(long reminderId, String title, double triggerOdometerKm, String status) {
        this(reminderId, 0L, 0L, title, "", triggerOdometerKm, null, status, null, System.currentTimeMillis());
    }

    /**
     * Creates a maintenance reminder with full vehicle, item, schedule, and snooze metadata.
     *
     * @param reminderId reminder identifier
     * @param vehicleId associated vehicle identifier
     * @param maintenanceItemId associated maintenance item identifier
     * @param title reminder title
     * @param message reminder notification message body
     * @param triggerOdometerKm odometer threshold that triggers the reminder (km)
     * @param triggerAt optional epoch timestamp (ms) for date-based triggering
     * @param status current reminder status string
     * @param snoozedUntil optional epoch timestamp (ms) until which the reminder is snoozed
     * @param createdAt epoch timestamp (ms) when the reminder was created
     */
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

    /** Returns the reminder identifier. */
    public long getReminderId() { return reminderId; }
    /** Returns the associated vehicle identifier. */
    public long getVehicleId() { return vehicleId; }
    /** Returns the associated maintenance item identifier. */
    public long getMaintenanceItemId() { return maintenanceItemId; }
    /** Returns the reminder title. */
    public String getTitle() { return title; }
    /** Returns the reminder notification body text. */
    public String getMessage() { return message; }
    /** Returns the odometer trigger threshold (km). */
    public double getTriggerOdometerKm() { return triggerOdometerKm; }
    /** Returns the optional epoch timestamp (ms) trigger, or {@code null}. */
    public Long getTriggerAt() { return triggerAt; }
    /** Returns the current reminder status string. */
    public String getStatus() { return status; }
    /** Sets the current reminder status string. */
    public void setStatus(String status) { this.status = status; }
    /** Returns the epoch timestamp (ms) until which the reminder is snoozed, or {@code null}. */
    public Long getSnoozedUntil() { return snoozedUntil; }
    /** Returns the epoch timestamp (ms) when the reminder was created. */
    public long getCreatedAt() { return createdAt; }
}
