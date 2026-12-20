package com.example.pitstoppro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Update;

import com.example.pitstoppro.data.local.entity.ExpenseEntity;
import com.example.pitstoppro.data.local.entity.MaintenanceItemEntity;
import com.example.pitstoppro.data.local.entity.ReminderEntity;
import com.example.pitstoppro.data.local.entity.ServiceRecordEntity;

import java.util.List;

@Dao
public interface MaintenanceDao {
    @Query("SELECT * FROM maintenance_items WHERE vehicle_id = :vehicleId ORDER BY due_at_odometer_km ASC, item_id ASC")
    List<MaintenanceItemEntity> getItemsForVehicleSync(long vehicleId);

    @Query("SELECT * FROM maintenance_items WHERE enabled = 1")
    List<MaintenanceItemEntity> getAllEnabledItemsSync();

    @Query("SELECT * FROM maintenance_items ORDER BY item_id ASC")
    List<MaintenanceItemEntity> getAllItemsSync();

    @Query("SELECT * FROM maintenance_items WHERE item_id = :itemId LIMIT 1")
    MaintenanceItemEntity getItemByIdSync(long itemId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertItem(MaintenanceItemEntity item);

    @Update
    void updateItem(MaintenanceItemEntity item);

    @Query("DELETE FROM maintenance_items WHERE item_id = :itemId")
    int deleteItem(long itemId);

    @Query("SELECT * FROM service_records WHERE maintenance_item_id = :itemId ORDER BY serviced_at DESC, service_id DESC")
    List<ServiceRecordEntity> getServiceHistoryForItemSync(long itemId);

    @Query("SELECT * FROM service_records WHERE vehicle_id = :vehicleId ORDER BY serviced_at DESC, service_id DESC")
    List<ServiceRecordEntity> getServiceHistoryForVehicleSync(long vehicleId);

    @Query("SELECT * FROM service_records ORDER BY service_id ASC")
    List<ServiceRecordEntity> getAllServiceRecordsSync();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertServiceRecord(ServiceRecordEntity service);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertExpense(ExpenseEntity expense);

    @Transaction
    default long logServiceTransaction(MaintenanceItemEntity updatedItem,
                                       ServiceRecordEntity service,
                                       ExpenseEntity optionalExpense) {
        updateItem(updatedItem);
        if (optionalExpense != null) {
            long expId = insertExpense(optionalExpense);
            service.expenseId = expId;
        }
        return insertServiceRecord(service);
    }

    @Query("SELECT * FROM reminders WHERE vehicle_id = :vehicleId ORDER BY created_at DESC, reminder_id DESC")
    List<ReminderEntity> getRemindersForVehicleSync(long vehicleId);

    @Query("SELECT * FROM reminders ORDER BY created_at DESC, reminder_id DESC")
    List<ReminderEntity> getAllRemindersSync();

    @Query("SELECT * FROM reminders WHERE maintenance_item_id = :itemId AND status IN ('PENDING', 'SENT', 'SNOOZED') ORDER BY created_at DESC LIMIT 1")
    ReminderEntity getLatestActiveReminderForItemSync(long itemId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertReminder(ReminderEntity reminder);

    @Update
    void updateReminder(ReminderEntity reminder);

    @Query("UPDATE reminders SET status = :status, snoozed_until = :snoozedUntil WHERE reminder_id = :reminderId")
    void updateReminderStatus(long reminderId, String status, Long snoozedUntil);

    @Query("DELETE FROM service_records")
    void deleteAllServiceRecords();

    @Query("DELETE FROM reminders")
    void deleteAllReminders();

    @Query("DELETE FROM maintenance_items")
    void deleteAllItems();
}
