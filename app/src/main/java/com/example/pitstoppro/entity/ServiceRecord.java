package com.example.pitstoppro.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Completed maintenance or workshop service record extending Expense. */
public class ServiceRecord extends Expense {
    private long maintenanceItemId;
    private double odometerKm;
    private String serviceType;
    private String notes;
    private String workshopName;

    /**
     * Creates a completed maintenance service record linked to a vehicle expense entry.
     *
     * @param expenseId expense identifier
     * @param vehicleId associated vehicle identifier
     * @param date service timestamp
     * @param amountPKR total service cost in PKR
     * @param description expense description
     * @param dateLabel formatted display date label
     * @param maintenanceItemId identifier of the serviced maintenance item
     * @param odometerKm odometer reading at service completion (km)
     * @param serviceType type or component name of the service
     * @param notes additional service notes
     * @param workshopName name of the workshop or mechanic
     */
    public ServiceRecord(long expenseId, long vehicleId, LocalDateTime date,
                         BigDecimal amountPKR, String description, String dateLabel,
                         long maintenanceItemId, double odometerKm, String serviceType,
                         String notes, String workshopName) {
        super(expenseId, vehicleId, date, amountPKR, description, dateLabel,
                dateLabel + " • Maintenance");
        this.maintenanceItemId = maintenanceItemId;
        this.odometerKm = odometerKm;
        this.serviceType = serviceType;
        this.notes = notes;
        this.workshopName = workshopName;
    }

    /** Returns {@code "Maintenance"} as the expense category. */
    @Override
    public String getCategory() {
        return "Maintenance";
    }

    /** Validates base expense invariants and ensures {@code odometerKm >= 0}. */
    @Override
    public boolean validate() {
        return super.validate() && odometerKm >= 0;
    }

    /** Returns the identifier of the associated maintenance item. */
    public long getMaintenanceItemId() { return maintenanceItemId; }
    /** Returns the odometer reading at service completion (km). */
    public double getOdometerKm() { return odometerKm; }
    /** Returns the service type or component label. */
    public String getServiceType() { return serviceType; }
    /** Returns the service notes. */
    public String getNotes() { return notes; }
    /** Returns the workshop name where the service was performed. */
    public String getWorkshopName() { return workshopName; }
}
