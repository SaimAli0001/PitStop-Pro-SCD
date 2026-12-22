package com.example.pitstoppro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Update;

import com.example.pitstoppro.data.local.entity.ExpenseEntity;
import com.example.pitstoppro.data.local.entity.FuelRecordEntity;
import com.example.pitstoppro.data.local.entity.FuelRecordWithExpense;

import java.util.List;

/**
 * Room DAO managing one-to-one fuel records ({@code fuel_records}) linked to parent {@code expenses} rows.
 * Use the transactional default helpers to guarantee both tables stay synchronized.
 */
@Dao
public interface FuelDao {
    /** Returns joined expense and fuel rows for {@code vehicleId}, ordered newest first. */
    @Transaction
    @Query("SELECT e.* FROM expenses e INNER JOIN fuel_records f ON e.expense_id = f.expense_id WHERE e.vehicle_id = :vehicleId ORDER BY e.incurred_at DESC, e.expense_id DESC")
    List<FuelRecordWithExpense> getFuelWithExpenseForVehicleSync(long vehicleId);

    /** Returns every row from {@code fuel_records} ordered by {@code expense_id} for backup export. */
    @Query("SELECT * FROM fuel_records ORDER BY expense_id ASC")
    List<FuelRecordEntity> getAllFuelRecordsSync();

    /** Looks up a single fuel record by its shared {@code expense_id}, or {@code null} if missing. */
    @Query("SELECT * FROM fuel_records WHERE expense_id = :expenseId LIMIT 1")
    FuelRecordEntity getFuelByExpenseIdSync(long expenseId);

    /** Inserts or replaces the parent {@code expenses} row and returns its ID. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertExpense(ExpenseEntity expense);

    /** Inserts or replaces a child {@code fuel_records} row. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertFuel(FuelRecordEntity fuel);

    /** Updates an existing parent {@code expenses} row. */
    @Update
    void updateExpense(ExpenseEntity expense);

    /** Updates an existing child {@code fuel_records} row. */
    @Update
    void updateFuel(FuelRecordEntity fuel);

    /** Updates the cached full-tank cycle fuel economy (km/L) for a fuel entry. */
    @Query("UPDATE fuel_records SET cycle_economy_km_l = :economyKmL WHERE expense_id = :expenseId")
    void updateCycleEconomy(long expenseId, double economyKmL);

    /** Deletes an expense row by ID (cascades to any linked fuel record). */
    @Query("DELETE FROM expenses WHERE expense_id = :expenseId")
    int deleteExpenseById(long expenseId);

    /** Deletes only an expense whose {@code expense_type} is {@code 'FUEL'}. */
    @Query("DELETE FROM expenses WHERE expense_id = :expenseId AND expense_type = 'FUEL'")
    int deleteFuelExpenseById(long expenseId);

    /** Deletes all rows from {@code fuel_records}. */
    @Query("DELETE FROM fuel_records")
    void deleteAllFuelRecords();

    /**
     * Atomically inserts a parent {@link ExpenseEntity} and its paired {@link FuelRecordEntity},
     * propagating the generated {@code expenseId} and {@code vehicleId}.
     *
     * @param expense parent expense entity
     * @param fuel paired fuel details entity
     * @return generated {@code expense_id} shared by both rows
     */
    @Transaction
    default long insertFuelTransaction(ExpenseEntity expense, FuelRecordEntity fuel) {
        long expenseId = insertExpense(expense);
        expense.expenseId = expenseId;
        fuel.expenseId = expenseId;
        fuel.vehicleId = expense.vehicleId;
        insertFuel(fuel);
        return expenseId;
    }

    /** Atomically updates both the parent expense row and its paired fuel record row. */
    @Transaction
    default void updateFuelTransaction(ExpenseEntity expense, FuelRecordEntity fuel) {
        updateExpense(expense);
        updateFuel(fuel);
    }
}
