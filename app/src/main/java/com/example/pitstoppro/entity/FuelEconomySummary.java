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

    /**
     * Creates an aggregated fuel economy summary from full-tank-to-full-tank cycles.
     *
     * @param averageEconomyKmL overall average fuel economy in km/L across completed cycles
     * @param completedCyclesCount number of completed full-tank cycles
     * @param totalCompletedDistanceKm total distance covered across completed cycles (km)
     * @param totalCompletedLitres total fuel consumed across completed cycles (L)
     * @param pendingPartialLitres fuel added in partial fills not yet closed by a full tank (L)
     * @param hasBaselineFullTank whether an initial full-tank baseline record exists
     * @param lastFullTankOdometerKm odometer reading of the most recent full-tank fill (km)
     */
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

    /** Returns {@code true} when at least one cycle completed with a positive average economy. */
    public boolean hasCompletedCycle() {
        return completedCyclesCount > 0 && averageEconomyKmL > 0;
    }

    /** Returns the average fuel economy in km/L across completed full-tank cycles. */
    public double getAverageEconomyKmL() {
        return averageEconomyKmL;
    }

    /** Returns the number of completed full-tank-to-full-tank cycles. */
    public int getCompletedCyclesCount() {
        return completedCyclesCount;
    }

    /** Returns total distance (km) spanned by completed fuel cycles. */
    public double getTotalCompletedDistanceKm() {
        return totalCompletedDistanceKm;
    }

    /** Returns total fuel volume (L) consumed in completed fuel cycles. */
    public double getTotalCompletedLitres() {
        return totalCompletedLitres;
    }

    /** Returns litres logged in partial fills awaiting a subsequent full-tank fill. */
    public double getPendingPartialLitres() {
        return pendingPartialLitres;
    }

    /** Returns {@code true} if a baseline full-tank fill has been recorded. */
    public boolean hasBaselineFullTank() {
        return hasBaselineFullTank;
    }

    /** Returns the odometer reading (km) of the latest full-tank fill. */
    public double getLastFullTankOdometerKm() {
        return lastFullTankOdometerKm;
    }
}
