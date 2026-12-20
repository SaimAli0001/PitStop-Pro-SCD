package com.example.pitstoppro.entity;

/**
 * Aggregated full-tank-to-full-tank fuel economy result for a single vehicle.
 */
public class FuelEconomySummary {
    private final double averageEconomyKmL;
    private final int completedCyclesCount;
    private final double totalCompletedDistanceKm;
    private final double totalCompletedLitres;
    private final double pendingPartialLitres;
    private final boolean hasBaselineFullTank;
    private final double lastFullTankOdometerKm;

    public FuelEconomySummary(double averageEconomyKmL,
                              int completedCyclesCount,
                              double totalCompletedDistanceKm,
                              double totalCompletedLitres,
                              double pendingPartialLitres,
                              boolean hasBaselineFullTank,
                              double lastFullTankOdometerKm) {
        this.averageEconomyKmL = averageEconomyKmL;
        this.completedCyclesCount = completedCyclesCount;
        this.totalCompletedDistanceKm = totalCompletedDistanceKm;
        this.totalCompletedLitres = totalCompletedLitres;
        this.pendingPartialLitres = pendingPartialLitres;
        this.hasBaselineFullTank = hasBaselineFullTank;
        this.lastFullTankOdometerKm = lastFullTankOdometerKm;
    }

    public boolean hasCompletedCycle() {
        return completedCyclesCount > 0 && averageEconomyKmL > 0;
    }

    public double getAverageEconomyKmL() {
        return averageEconomyKmL;
    }

    public int getCompletedCyclesCount() {
        return completedCyclesCount;
    }

    public double getTotalCompletedDistanceKm() {
        return totalCompletedDistanceKm;
    }

    public double getTotalCompletedLitres() {
        return totalCompletedLitres;
    }

    public double getPendingPartialLitres() {
        return pendingPartialLitres;
    }

    public boolean hasBaselineFullTank() {
        return hasBaselineFullTank;
    }

    public double getLastFullTankOdometerKm() {
        return lastFullTankOdometerKm;
    }
}
