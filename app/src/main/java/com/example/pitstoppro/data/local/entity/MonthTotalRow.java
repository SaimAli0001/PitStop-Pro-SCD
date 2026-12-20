package com.example.pitstoppro.data.local.entity;

import androidx.room.ColumnInfo;

/** Aggregate projection returned by ExpenseDao for monthly spending bar analytics. */
public class MonthTotalRow {
    @ColumnInfo(name = "month_key")
    public String monthKey;

    @ColumnInfo(name = "total_amount")
    public double totalAmount;
}
