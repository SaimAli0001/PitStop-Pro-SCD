package com.example.pitstoppro.data.local.entity;

import androidx.room.ColumnInfo;

/** Aggregate projection returned by ExpenseDao for category sums. */
public class CategoryTotalRow {
    @ColumnInfo(name = "category")
    public String category;

    @ColumnInfo(name = "total_amount")
    public double totalAmount;
}
