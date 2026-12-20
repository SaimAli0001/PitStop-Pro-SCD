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

    @Override
    public String getCategory() {
        return "Maintenance";
    }

    @Override
    public boolean validate() {
        return super.validate() && odometerKm >= 0;
    }

    public long getMaintenanceItemId() { return maintenanceItemId; }
    public double getOdometerKm() { return odometerKm; }
    public String getServiceType() { return serviceType; }
    public String getNotes() { return notes; }
    public String getWorkshopName() { return workshopName; }
}
