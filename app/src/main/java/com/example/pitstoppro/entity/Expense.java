package com.example.pitstoppro.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Abstract base entity for all vehicle financial entries (Fuel, Service, General). */
public abstract class Expense {
    private long expenseId;
    private long vehicleId;
    private LocalDateTime date;
    private BigDecimal amountPKR;
    private String description;
    private String dateLabel;
    private String subtitleLabel;

    protected Expense(long expenseId, long vehicleId, LocalDateTime date,
                      BigDecimal amountPKR, String description,
                      String dateLabel, String subtitleLabel) {
        this.expenseId = expenseId;
        this.vehicleId = vehicleId;
        this.date = date;
        this.amountPKR = amountPKR;
        this.description = description;
        this.dateLabel = dateLabel;
        this.subtitleLabel = subtitleLabel;
    }

    /** Returns {@code true} when base expense invariants (such as non-negative amount) are satisfied. */
    public boolean validate() {
        return amountPKR != null && amountPKR.compareTo(BigDecimal.ZERO) >= 0
                && description != null && !description.trim().isEmpty();
    }

    /** Returns the display category name for this expense subtype. */
    public abstract String getCategory();

    /** Returns the expense identifier. */
    public long getExpenseId() { return expenseId; }
    /** Returns the identifier of the vehicle that incurred this expense. */
    public long getVehicleId() { return vehicleId; }
    /** Returns the date and time of the expense. */
    public LocalDateTime getDate() { return date; }
    /** Returns the expense amount in PKR. */
    public BigDecimal getAmountPKR() { return amountPKR; }
    /** Returns the expense description text. */
    public String getDescription() { return description; }
    /** Returns the formatted date display label. */
    public String getDateLabel() { return dateLabel; }
    /** Returns the formatted secondary subtitle label. */
    public String getSubtitleLabel() { return subtitleLabel; }
}
