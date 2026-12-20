package com.example.pitstoppro.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** General vehicle expense (Repairs, Detailing/Wash, Tolls, Parking) extending Expense. */
public class GeneralExpense extends Expense {
    private String category;
    private String receiptUri;

    public GeneralExpense(long expenseId, long vehicleId, LocalDateTime date,
                          BigDecimal amountPKR, String description, String dateLabel,
                          String category, String receiptUri) {
        super(expenseId, vehicleId, date, amountPKR, description, dateLabel,
                dateLabel + " • " + category);
        this.category = category;
        this.receiptUri = receiptUri;
    }

    @Override
    public String getCategory() {
        return category;
    }

    @Override
    public boolean validate() {
        return super.validate() && category != null && !category.trim().isEmpty();
    }

    public String getReceiptUri() { return receiptUri; }
}
