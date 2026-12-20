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

@Dao
public interface FuelDao {
    @Transaction
    @Query("SELECT e.* FROM expenses e INNER JOIN fuel_records f ON e.expense_id = f.expense_id WHERE e.vehicle_id = :vehicleId ORDER BY e.incurred_at DESC, e.expense_id DESC")
    List<FuelRecordWithExpense> getFuelWithExpenseForVehicleSync(long vehicleId);

    @Query("SELECT * FROM fuel_records ORDER BY expense_id ASC")
    List<FuelRecordEntity> getAllFuelRecordsSync();

    @Query("SELECT * FROM fuel_records WHERE expense_id = :expenseId LIMIT 1")
    FuelRecordEntity getFuelByExpenseIdSync(long expenseId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertExpense(ExpenseEntity expense);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertFuel(FuelRecordEntity fuel);

    @Update
    void updateExpense(ExpenseEntity expense);

    @Update
    void updateFuel(FuelRecordEntity fuel);

    @Query("UPDATE fuel_records SET cycle_economy_km_l = :economyKmL WHERE expense_id = :expenseId")
    void updateCycleEconomy(long expenseId, double economyKmL);

    @Query("DELETE FROM expenses WHERE expense_id = :expenseId")
    int deleteExpenseById(long expenseId);

    @Query("DELETE FROM expenses WHERE expense_id = :expenseId AND expense_type = 'FUEL'")
    int deleteFuelExpenseById(long expenseId);

    @Query("DELETE FROM fuel_records")
    void deleteAllFuelRecords();

    @Transaction
    default long insertFuelTransaction(ExpenseEntity expense, FuelRecordEntity fuel) {
        long expenseId = insertExpense(expense);
        expense.expenseId = expenseId;
        fuel.expenseId = expenseId;
        fuel.vehicleId = expense.vehicleId;
        insertFuel(fuel);
        return expenseId;
    }

    @Transaction
    default void updateFuelTransaction(ExpenseEntity expense, FuelRecordEntity fuel) {
        updateExpense(expense);
        updateFuel(fuel);
    }
}
