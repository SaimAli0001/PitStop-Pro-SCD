package com.example.pitstoppro.data.local.entity;

import androidx.room.Embedded;
import androidx.room.Relation;

/** Joined projection combining an authoritative ExpenseEntity with its 1:1 FuelRecordEntity. */
public class FuelRecordWithExpense {
    @Embedded
    public ExpenseEntity expense;

    @Relation(
            parentColumn = "expense_id",
            entityColumn = "expense_id"
    )
    public FuelRecordEntity fuelRecord;
}
