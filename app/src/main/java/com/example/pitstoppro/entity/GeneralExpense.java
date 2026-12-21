package com.example.pitstoppro.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** General vehicle expense (Repairs, Detailing/Wash, Tolls, Parking) extending Expense. */
public class GeneralExpense extends Expense {
    private String category;
    private String receiptUri;

    /**
     * Creates a general vehicle expense entry.
     *
     * @param expenseId expense identifier
     * @param vehicleId associated vehicle identifier
     * @param date expense timestamp
     * @param amountPKR expense amount in PKR
     * @param description expense description
     * @param dateLabel formatted display date label
     * @param category expense category label
     * @param receiptUri optional path or URI of an attached receipt image
     */
    public GeneralExpense(long expenseId, long vehicleId, LocalDateTime date,
                          BigDecimal amountPKR, String description, String dateLabel,
                          String category, String receiptUri) {
        super(expenseId, vehicleId, date, amountPKR, description, dateLabel,
                dateLabel + " • " + category);
        this.category = category;
        this.receiptUri = receiptUri;
    }

    /** Returns the configured category label for this general expense. */
    @Override
    public String getCategory() {
        return category;
    }

    /** Validates base expense invariants and ensures {@code category} is non-blank. */
    @Override
    public boolean validate() {
        return super.validate() && category != null && !category.trim().isEmpty();
    }

    /** Returns the optional receipt image URI or path. */
    public String getReceiptUri() { return receiptUri; }
}
