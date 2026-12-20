package com.example.pitstoppro.entity;

/**
 * Domain value object representing a single month's aggregated expense total (PKR)
 * for presentation in analytics views without exposing Room query row types to Boundary classes.
 */
public class MonthlySpendingPoint {
    public final String monthKey;
    public final double totalAmount;

    public MonthlySpendingPoint(String monthKey, double totalAmount) {
        this.monthKey = monthKey;
        this.totalAmount = totalAmount;
    }
}
