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

/**
 * Room DAO managing {@code maintenance_items}, {@code service_records}, and {@code reminders}.
 * Synchronous methods must execute off the Android main thread.
 */
@Dao
public interface MaintenanceDao {
    /** Returns configured maintenance items for {@code vehicleId} ordered by due odometer ascending. */
    @Query("SELECT * FROM maintenance_items WHERE vehicle_id = :vehicleId ORDER BY due_at_odometer_km ASC, item_id ASC")
    List<MaintenanceItemEntity> getItemsForVehicleSync(long vehicleId);

    /** Returns all enabled maintenance items across all vehicles for alert evaluation. */
    @Query("SELECT * FROM maintenance_items WHERE enabled = 1")
    List<MaintenanceItemEntity> getAllEnabledItemsSync();

    /** Returns every maintenance item row ordered by {@code item_id} for backup export. */
    @Query("SELECT * FROM maintenance_items ORDER BY item_id ASC")
    List<MaintenanceItemEntity> getAllItemsSync();

    /** Looks up a maintenance item by ID, or returns {@code null} if absent. */
    @Query("SELECT * FROM maintenance_items WHERE item_id = :itemId LIMIT 1")
    MaintenanceItemEntity getItemByIdSync(long itemId);

    /** Inserts or replaces a maintenance item row and returns its {@code item_id}. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertItem(MaintenanceItemEntity item);

    /** Updates an existing maintenance item row. */
    @Update
    void updateItem(MaintenanceItemEntity item);

    /** Deletes a maintenance item by ID (cascades to reminders; sets service record links to NULL). */
    @Query("DELETE FROM maintenance_items WHERE item_id = :itemId")
    int deleteItem(long itemId);

    /** Returns service history rows linked to {@code itemId}, newest first. */
    @Query("SELECT * FROM service_records WHERE maintenance_item_id = :itemId ORDER BY serviced_at DESC, service_id DESC")
    List<ServiceRecordEntity> getServiceHistoryForItemSync(long itemId);

    /** Returns all service history rows for {@code vehicleId}, newest first. */
    @Query("SELECT * FROM service_records WHERE vehicle_id = :vehicleId ORDER BY serviced_at DESC, service_id DESC")
    List<ServiceRecordEntity> getServiceHistoryForVehicleSync(long vehicleId);

    /** Returns every service record row ordered by {@code service_id} for backup export. */
    @Query("SELECT * FROM service_records ORDER BY service_id ASC")
    List<ServiceRecordEntity> getAllServiceRecordsSync();

    /** Inserts or replaces a service record row and returns its {@code service_id}. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertServiceRecord(ServiceRecordEntity service);

    /** Inserts or replaces an expense row linked to a logged service. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertExpense(ExpenseEntity expense);

    /**
     * Atomically updates a maintenance item baseline, optionally inserts its linked expense,
     * and saves the completed service record.
     *
     * @param updatedItem maintenance item carrying the refreshed baseline and due targets
     * @param service completed service history row
     * @param optionalExpense optional expense entry to insert and link, or {@code null}
     * @return generated {@code service_id}
     */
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

    /** Returns all reminders for {@code vehicleId}, newest first. */
    @Query("SELECT * FROM reminders WHERE vehicle_id = :vehicleId ORDER BY created_at DESC, reminder_id DESC")
    List<ReminderEntity> getRemindersForVehicleSync(long vehicleId);

    /** Returns all reminders across all vehicles, newest first. */
    @Query("SELECT * FROM reminders ORDER BY created_at DESC, reminder_id DESC")
    List<ReminderEntity> getAllRemindersSync();

    /** Returns the latest {@code PENDING}, {@code SENT}, or {@code SNOOZED} reminder for {@code itemId}. */
    @Query("SELECT * FROM reminders WHERE maintenance_item_id = :itemId AND status IN ('PENDING', 'SENT', 'SNOOZED') ORDER BY created_at DESC LIMIT 1")
    ReminderEntity getLatestActiveReminderForItemSync(long itemId);

    /** Inserts or replaces a reminder row and returns its {@code reminder_id}. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertReminder(ReminderEntity reminder);

    /** Updates an existing reminder row. */
    @Update
    void updateReminder(ReminderEntity reminder);

    /** Updates reminder status and optional snooze expiry epoch milliseconds. */
    @Query("UPDATE reminders SET status = :status, snoozed_until = :snoozedUntil WHERE reminder_id = :reminderId")
    void updateReminderStatus(long reminderId, String status, Long snoozedUntil);

    /** Deletes all rows from {@code service_records}. */
    @Query("DELETE FROM service_records")
    void deleteAllServiceRecords();

    /** Deletes all rows from {@code reminders}. */
    @Query("DELETE FROM reminders")
    void deleteAllReminders();

    /** Deletes all rows from {@code maintenance_items}. */
    @Query("DELETE FROM maintenance_items")
    void deleteAllItems();
}
