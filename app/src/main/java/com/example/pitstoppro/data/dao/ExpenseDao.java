package com.example.pitstoppro.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.example.pitstoppro.data.local.entity.CategoryTotalRow;
import com.example.pitstoppro.data.local.entity.ExpenseEntity;
import com.example.pitstoppro.data.local.entity.MonthTotalRow;

import java.util.List;

@Dao
public interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE vehicle_id = :vehicleId ORDER BY incurred_at DESC, expense_id DESC")
    List<ExpenseEntity> getExpensesForVehicleSync(long vehicleId);

    @Query("SELECT * FROM expenses WHERE vehicle_id = :vehicleId AND LOWER(category) = LOWER(:category) ORDER BY incurred_at DESC, expense_id DESC")
    List<ExpenseEntity> getExpensesByCategorySync(long vehicleId, String category);

    @Query("SELECT * FROM expenses WHERE vehicle_id = :vehicleId AND (:category = 'All' OR LOWER(category) = LOWER(:category)) AND (:query = '' OR LOWER(description) LIKE '%' || LOWER(:query) || '%' OR LOWER(category) LIKE '%' || LOWER(:query) || '%') ORDER BY incurred_at DESC, expense_id DESC")
    List<ExpenseEntity> searchExpensesSync(long vehicleId, String category, String query);

    @Query("SELECT * FROM expenses ORDER BY expense_id ASC")
    List<ExpenseEntity> getAllExpensesSync();

    @Query("SELECT category AS category, SUM(CAST(amount_pkr AS REAL)) AS total_amount FROM expenses WHERE vehicle_id = :vehicleId GROUP BY category")
    List<CategoryTotalRow> getCategoryTotalsSync(long vehicleId);

    @Query("SELECT strftime('%Y-%m', incurred_at / 1000, 'unixepoch', 'localtime') AS month_key, SUM(CAST(amount_pkr AS REAL)) AS total_amount FROM expenses WHERE vehicle_id = :vehicleId GROUP BY month_key ORDER BY month_key ASC")
    List<MonthTotalRow> getMonthlyTotalsSync(long vehicleId);

    @Query("SELECT receipt_uri FROM expenses WHERE vehicle_id = :vehicleId AND receipt_uri IS NOT NULL")
    List<String> getReceiptUrisForVehicleSync(long vehicleId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertExpense(ExpenseEntity expense);

    @Update
    void updateExpense(ExpenseEntity expense);

    @Query("DELETE FROM expenses WHERE expense_id = :expenseId")
    int deleteExpense(long expenseId);

    @Query("DELETE FROM expenses")
    void deleteAllExpenses();
}
