package com.example.pitstoppro.data.local.entity;

/** Summary of preserved record counts for an archived vehicle. */
public class VehicleRecordCounts {
    public final int tripCount;
    public final int fuelCount;
    public final int maintenanceCount;
    public final int expenseCount;
    public final int serviceCount;

    public VehicleRecordCounts(int tripCount, int fuelCount, int maintenanceCount,
                               int expenseCount, int serviceCount) {
        this.tripCount = tripCount;
        this.fuelCount = fuelCount;
        this.maintenanceCount = maintenanceCount;
        this.expenseCount = expenseCount;
        this.serviceCount = serviceCount;
    }
}
