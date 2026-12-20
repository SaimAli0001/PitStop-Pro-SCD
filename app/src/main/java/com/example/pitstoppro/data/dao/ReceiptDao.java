package com.example.pitstoppro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.example.pitstoppro.data.local.entity.ReceiptDataEntity;

import java.util.List;

@Dao
public interface ReceiptDao {
    @Query("SELECT * FROM receipt_data WHERE vehicle_id = :vehicleId ORDER BY created_at DESC, receipt_id DESC")
    List<ReceiptDataEntity> getReceiptsForVehicleSync(long vehicleId);

    @Query("SELECT * FROM receipt_data ORDER BY receipt_id ASC")
    List<ReceiptDataEntity> getAllReceiptsSync();

    @Query("SELECT * FROM receipt_data WHERE receipt_id = :receiptId LIMIT 1")
    ReceiptDataEntity getByIdSync(long receiptId);

    @Query("SELECT image_path FROM receipt_data WHERE vehicle_id = :vehicleId AND image_path IS NOT NULL")
    List<String> getReceiptImagePathsForVehicleSync(long vehicleId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertReceipt(ReceiptDataEntity receipt);

    @Update
    void updateReceipt(ReceiptDataEntity receipt);

    @Query("UPDATE receipt_data SET review_status = :status WHERE receipt_id = :receiptId")
    void updateStatus(long receiptId, String status);

    @Query("DELETE FROM receipt_data WHERE review_status = 'DRAFT' AND created_at < :olderThanMillis")
    void deleteStaleDrafts(long olderThanMillis);

    @Query("DELETE FROM receipt_data")
    void deleteAllReceipts();
}
