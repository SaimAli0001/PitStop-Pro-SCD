package com.example.pitstoppro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.example.pitstoppro.data.local.entity.ReceiptDataEntity;

import java.util.List;

/**
 * Room DAO managing OCR receipt scan records in {@code receipt_data}.
 * Draft rows represent unconfirmed OCR scans; confirmed rows link to expenses.
 */
@Dao
public interface ReceiptDao {
    /** Returns all receipt scan rows for {@code vehicleId}, newest first. */
    @Query("SELECT * FROM receipt_data WHERE vehicle_id = :vehicleId ORDER BY created_at DESC, receipt_id DESC")
    List<ReceiptDataEntity> getReceiptsForVehicleSync(long vehicleId);

    /** Returns every receipt scan row ordered by {@code receipt_id} for backup export. */
    @Query("SELECT * FROM receipt_data ORDER BY receipt_id ASC")
    List<ReceiptDataEntity> getAllReceiptsSync();

    /** Looks up a receipt scan row by ID, or returns {@code null} if missing. */
    @Query("SELECT * FROM receipt_data WHERE receipt_id = :receiptId LIMIT 1")
    ReceiptDataEntity getByIdSync(long receiptId);

    /** Returns non-null stored image paths for receipts belonging to {@code vehicleId}. */
    @Query("SELECT image_path FROM receipt_data WHERE vehicle_id = :vehicleId AND image_path IS NOT NULL")
    List<String> getReceiptImagePathsForVehicleSync(long vehicleId);

    /** Inserts or replaces a receipt scan row and returns its {@code receipt_id}. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertReceipt(ReceiptDataEntity receipt);

    /** Updates an existing receipt scan row. */
    @Update
    void updateReceipt(ReceiptDataEntity receipt);

    /** Updates {@code review_status} (e.g., {@code DRAFT}, {@code CONFIRMED}) for a receipt row. */
    @Query("UPDATE receipt_data SET review_status = :status WHERE receipt_id = :receiptId")
    void updateStatus(long receiptId, String status);

    /** Deletes unconfirmed {@code DRAFT} receipts older than {@code olderThanMillis}. */
    @Query("DELETE FROM receipt_data WHERE review_status = 'DRAFT' AND created_at < :olderThanMillis")
    void deleteStaleDrafts(long olderThanMillis);

    /** Deletes all rows from {@code receipt_data}. */
    @Query("DELETE FROM receipt_data")
    void deleteAllReceipts();
}
