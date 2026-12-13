package com.example.pitstoppro.entity;

/**
 * Domain value object summarizing an archived vehicle and the counts of its preserved records,
 * decoupling Boundary adapters from repository-layer projection types.
 */
public class ArchivedVehicleSummary {
    public final Vehicle vehicle;
    public final Long archivedAtMillis;
    public final int tripCount;
    public final int fuelCount;
    public final int maintenanceCount;
    public final int expenseCount;

    public ArchivedVehicleSummary(Vehicle vehicle,
                                  Long archivedAtMillis,
                                  int tripCount,
                                  int fuelCount,
                                  int maintenanceCount,
                                  int expenseCount) {
        this.vehicle = vehicle;
        this.archivedAtMillis = archivedAtMillis;
        this.tripCount = tripCount;
        this.fuelCount = fuelCount;
        this.maintenanceCount = maintenanceCount;
        this.expenseCount = expenseCount;
    }
}
