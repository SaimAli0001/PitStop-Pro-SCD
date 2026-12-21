package com.example.pitstoppro.data.local.entity;

/** Summary of preserved record counts for an archived vehicle. */
public class VehicleRecordCounts {
    public final int tripCount;
    public final int fuelCount;
    public final int maintenanceCount;
    public final int expenseCount;
    public final int serviceCount;

    /**
     * Creates a count summary for an archived vehicle's related records.
     *
     * @param tripCount number of preserved trips
     * @param fuelCount number of preserved fuel records
     * @param maintenanceCount number of preserved maintenance items
     * @param expenseCount number of preserved expenses
     * @param serviceCount number of preserved service records
     */
    public VehicleRecordCounts(int tripCount, int fuelCount, int maintenanceCount,
                               int expenseCount, int serviceCount) {
        this.tripCount = tripCount;
        this.fuelCount = fuelCount;
        this.maintenanceCount = maintenanceCount;
        this.expenseCount = expenseCount;
        this.serviceCount = serviceCount;
    }
}
