package com.example.pitstoppro.entity;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/** Refuelling record entity extending Expense so fuel and expense totals stay unified. */
public class FuelRecord extends Expense {
    private double odometerKm;
    private double litres;
    private BigDecimal pricePerLitre;
    private boolean isFullTank;
    private String stationName;
    private String fuelGrade;
    private double cycleEconomyKmL;
    private double cycleDistanceKm;
    private double cycleTotalLitres;
    private boolean baselineFullTank;

    public FuelRecord(long expenseId, long vehicleId, LocalDateTime date,
                      BigDecimal amountPKR, String stationName, String dateLabel,
                      double odometerKm, double litres, BigDecimal pricePerLitre,
                      boolean isFullTank, String fuelGrade, double cycleEconomyKmL) {
        super(expenseId, vehicleId, date, amountPKR, "Fuel • " + stationName,
                dateLabel, dateLabel + " • Linked to Fuel Record");
        this.odometerKm = odometerKm;
        this.litres = litres;
        this.pricePerLitre = pricePerLitre;
        this.isFullTank = isFullTank;
        this.stationName = stationName;
        this.fuelGrade = fuelGrade;
        this.cycleEconomyKmL = cycleEconomyKmL;
    }

    /** Computes fuel volume in litres from {@code amountPKR / pricePerLitre}, or {@code 0.0} when invalid. */
    public double calculateLitres() {
        if (getAmountPKR() == null || pricePerLitre == null
                || pricePerLitre.compareTo(BigDecimal.ZERO) <= 0) {
            return 0.0;
        }
        return getAmountPKR().divide(pricePerLitre, 2, RoundingMode.HALF_UP).doubleValue();
    }

    @Override
    public String getCategory() {
        return "Fuel";
    }

    @Override
    /** Validates fuel-record constraints (parent expense invariants, positive litres, and valid odometer). */
    public boolean validate() {
        return super.validate() && odometerKm >= 0 && litres > 0
                && pricePerLitre != null && pricePerLitre.compareTo(BigDecimal.ZERO) > 0;
    }

    public double getOdometerKm() { return odometerKm; }
    public void setOdometerKm(double odometerKm) { this.odometerKm = odometerKm; }
    public double getLitres() { return litres; }
    public void setLitres(double litres) { this.litres = litres; }
    public BigDecimal getPricePerLitre() { return pricePerLitre; }
    public boolean isFullTank() { return isFullTank; }
    public void setFullTank(boolean fullTank) { isFullTank = fullTank; }
    public String getStationName() { return stationName; }
    public String getFuelGrade() { return fuelGrade; }
    public double getCycleEconomyKmL() { return cycleEconomyKmL; }
    public void setCycleEconomyKmL(double cycleEconomyKmL) { this.cycleEconomyKmL = cycleEconomyKmL; }
    public double getCycleDistanceKm() { return cycleDistanceKm; }
    public void setCycleDistanceKm(double cycleDistanceKm) { this.cycleDistanceKm = cycleDistanceKm; }
    public double getCycleTotalLitres() { return cycleTotalLitres; }
    public void setCycleTotalLitres(double cycleTotalLitres) { this.cycleTotalLitres = cycleTotalLitres; }
    public boolean isBaselineFullTank() { return baselineFullTank; }
    public void setBaselineFullTank(boolean baselineFullTank) { this.baselineFullTank = baselineFullTank; }
}
