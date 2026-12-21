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

    /**
     * Creates a refuelling record linked to a vehicle expense entry.
     *
     * @param expenseId expense identifier
     * @param vehicleId associated vehicle identifier
     * @param date fill-up timestamp
     * @param amountPKR total fuel cost in PKR
     * @param stationName petrol station name
     * @param dateLabel formatted display date label
     * @param odometerKm odometer reading at fill-up (km)
     * @param litres volume of fuel purchased (L)
     * @param pricePerLitre unit price in PKR per litre
     * @param isFullTank whether the tank was filled completely
     * @param fuelGrade fuel grade label
     * @param cycleEconomyKmL calculated economy for the closed full-tank cycle (km/L)
     */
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

    /** Returns {@code "Fuel"} as the expense category. */
    @Override
    public String getCategory() {
        return "Fuel";
    }

    /** Validates fuel-record constraints (parent expense invariants, positive litres, and valid odometer). */
    @Override
    public boolean validate() {
        return super.validate() && odometerKm >= 0 && litres > 0
                && pricePerLitre != null && pricePerLitre.compareTo(BigDecimal.ZERO) > 0;
    }

    /** Returns the odometer reading recorded at fill-up (km). */
    public double getOdometerKm() { return odometerKm; }
    /** Sets the odometer reading recorded at fill-up (km). */
    public void setOdometerKm(double odometerKm) { this.odometerKm = odometerKm; }
    /** Returns the fuel volume purchased (L). */
    public double getLitres() { return litres; }
    /** Sets the fuel volume purchased (L). */
    public void setLitres(double litres) { this.litres = litres; }
    /** Returns the fuel price per litre in PKR. */
    public BigDecimal getPricePerLitre() { return pricePerLitre; }
    /** Returns whether this fill-up topped off the tank. */
    public boolean isFullTank() { return isFullTank; }
    /** Sets whether this fill-up topped off the tank. */
    public void setFullTank(boolean fullTank) { isFullTank = fullTank; }
    /** Returns the petrol station name. */
    public String getStationName() { return stationName; }
    /** Returns the fuel grade label. */
    public String getFuelGrade() { return fuelGrade; }
    /** Returns the calculated full-tank cycle fuel economy (km/L). */
    public double getCycleEconomyKmL() { return cycleEconomyKmL; }
    /** Sets the calculated full-tank cycle fuel economy (km/L). */
    public void setCycleEconomyKmL(double cycleEconomyKmL) { this.cycleEconomyKmL = cycleEconomyKmL; }
    /** Returns the distance covered in the completed fuel cycle (km). */
    public double getCycleDistanceKm() { return cycleDistanceKm; }
    /** Sets the distance covered in the completed fuel cycle (km). */
    public void setCycleDistanceKm(double cycleDistanceKm) { this.cycleDistanceKm = cycleDistanceKm; }
    /** Returns the total litres consumed across the completed fuel cycle (L). */
    public double getCycleTotalLitres() { return cycleTotalLitres; }
    /** Sets the total litres consumed across the completed fuel cycle (L). */
    public void setCycleTotalLitres(double cycleTotalLitres) { this.cycleTotalLitres = cycleTotalLitres; }
    /** Returns whether this record serves as the initial full-tank baseline for economy tracking. */
    public boolean isBaselineFullTank() { return baselineFullTank; }
    /** Sets whether this record serves as the initial full-tank baseline for economy tracking. */
    public void setBaselineFullTank(boolean baselineFullTank) { this.baselineFullTank = baselineFullTank; }
}
