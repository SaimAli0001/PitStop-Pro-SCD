package com.example.pitstoppro.data.local.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.math.BigDecimal;

@Entity(
        tableName = "expenses",
        foreignKeys = {
                @ForeignKey(
                        entity = VehicleEntity.class,
                        parentColumns = "vehicle_id",
                        childColumns = "vehicle_id",
                        onDelete = ForeignKey.CASCADE
                ),
                @ForeignKey(
                        entity = ReceiptDataEntity.class,
                        parentColumns = "receipt_id",
                        childColumns = "receipt_id",
                        onDelete = ForeignKey.SET_NULL
                )
        },
        indices = {
                @Index(value = {"vehicle_id", "incurred_at"}),
                @Index(value = {"vehicle_id", "category"}),
                @Index(value = {"receipt_id"})
        }
)
public class ExpenseEntity {
    public static final String TYPE_FUEL = "FUEL";
    public static final String TYPE_SERVICE = "SERVICE";
    public static final String TYPE_GENERAL = "GENERAL";

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "expense_id")
    public long expenseId;

    @ColumnInfo(name = "vehicle_id")
    public long vehicleId;

    @ColumnInfo(name = "expense_type")
    public String expenseType;

    @ColumnInfo(name = "category")
    public String category;

    @ColumnInfo(name = "amount_pkr")
    public BigDecimal amountPkr;

    @ColumnInfo(name = "description")
    public String description;

    @ColumnInfo(name = "date_label")
    public String dateLabel;

    @ColumnInfo(name = "incurred_at")
    public long incurredAt;

    @ColumnInfo(name = "receipt_id")
    public Long receiptId;

    @ColumnInfo(name = "receipt_uri")
    public String receiptUri;
}
