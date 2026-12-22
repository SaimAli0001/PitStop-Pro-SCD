package com.example.pitstoppro.data.local.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Room entity mapping table {@code receipt_data}, persisting on-device OCR receipt extractions,
 * stored image paths, and user-confirmation review status ({@code DRAFT}/{@code CONFIRMED}).
 * Cascades on delete of the owning {@link VehicleEntity}.
 */
@Entity(
        tableName = "receipt_data",
        foreignKeys = @ForeignKey(
                entity = VehicleEntity.class,
                parentColumns = "vehicle_id",
                childColumns = "vehicle_id",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {@Index(value = {"vehicle_id", "created_at"})}
)
public class ReceiptDataEntity {
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "receipt_id")
    public long receiptId;

    @ColumnInfo(name = "vehicle_id")
    public long vehicleId;

    @ColumnInfo(name = "image_path")
    public String imagePath;

    @ColumnInfo(name = "extracted_text")
    public String extractedText;

    @ColumnInfo(name = "merchant_text")
    public String merchantText;

    @ColumnInfo(name = "amount_text")
    public String amountText;

    @ColumnInfo(name = "price_per_litre_text")
    public String pricePerLitreText;

    @ColumnInfo(name = "litres_text")
    public String litresText;

    @ColumnInfo(name = "date_text")
    public String dateText;

    @ColumnInfo(name = "confidence")
    public float confidence;

    @ColumnInfo(name = "review_status")
    public String reviewStatus;

    @ColumnInfo(name = "created_at")
    public long createdAt;
}
