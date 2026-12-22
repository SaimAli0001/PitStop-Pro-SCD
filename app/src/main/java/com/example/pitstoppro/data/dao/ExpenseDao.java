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

/**
 * Room DAO managing vehicle financial ledger entries in {@code expenses} and SQL aggregations.
 * Synchronous methods must be invoked off the Android main thread (e.g., via {@code DB_EXECUTOR}).
 */
@Dao
public interface ExpenseDao {
    /** Returns all expenses for {@code vehicleId}, newest first. */
    @Query("SELECT * FROM expenses WHERE vehicle_id = :vehicleId ORDER BY incurred_at DESC, expense_id DESC")
    List<ExpenseEntity> getExpensesForVehicleSync(long vehicleId);

    /** Returns expenses for {@code vehicleId} matching {@code category} (case-insensitive). */
    @Query("SELECT * FROM expenses WHERE vehicle_id = :vehicleId AND LOWER(category) = LOWER(:category) ORDER BY incurred_at DESC, expense_id DESC")
    List<ExpenseEntity> getExpensesByCategorySync(long vehicleId, String category);

    /**
     * Searches expenses for a vehicle filtered by optional category and substring query.
     *
     * @param vehicleId target vehicle ID
     * @param category category filter or {@code "All"} for all categories
     * @param query case-insensitive substring matched against description or category
     * @return matching expenses ordered newest first
     */
    @Query("SELECT * FROM expenses WHERE vehicle_id = :vehicleId AND (:category = 'All' OR LOWER(category) = LOWER(:category)) AND (:query = '' OR LOWER(description) LIKE '%' || LOWER(:query) || '%' OR LOWER(category) LIKE '%' || LOWER(:query) || '%') ORDER BY incurred_at DESC, expense_id DESC")
    List<ExpenseEntity> searchExpensesSync(long vehicleId, String category, String query);

    /** Returns all expenses across all vehicles ordered by {@code expense_id} for backup export. */
    @Query("SELECT * FROM expenses ORDER BY expense_id ASC")
    List<ExpenseEntity> getAllExpensesSync();

    /** Computes summed PKR totals grouped by expense category for {@code vehicleId}. */
    @Query("SELECT category AS category, SUM(CAST(amount_pkr AS REAL)) AS total_amount FROM expenses WHERE vehicle_id = :vehicleId GROUP BY category")
    List<CategoryTotalRow> getCategoryTotalsSync(long vehicleId);

    /** Computes summed PKR totals grouped by local {@code YYYY-MM} month key, ascending. */
    @Query("SELECT strftime('%Y-%m', incurred_at / 1000, 'unixepoch', 'localtime') AS month_key, SUM(CAST(amount_pkr AS REAL)) AS total_amount FROM expenses WHERE vehicle_id = :vehicleId GROUP BY month_key ORDER BY month_key ASC")
    List<MonthTotalRow> getMonthlyTotalsSync(long vehicleId);

    /** Returns non-null {@code receipt_uri} values attached to expenses of {@code vehicleId}. */
    @Query("SELECT receipt_uri FROM expenses WHERE vehicle_id = :vehicleId AND receipt_uri IS NOT NULL")
    List<String> getReceiptUrisForVehicleSync(long vehicleId);

    /** Inserts or replaces an expense row and returns its {@code expense_id}. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertExpense(ExpenseEntity expense);

    /** Updates an existing expense row. */
    @Update
    void updateExpense(ExpenseEntity expense);

    /**
     * Deletes the expense row with the given ID (cascades to linked fuel records).
     *
     * @param expenseId ID of the expense to remove
     * @return number of deleted rows (0 or 1)
     */
    @Query("DELETE FROM expenses WHERE expense_id = :expenseId")
    int deleteExpense(long expenseId);

    /** Deletes all rows from {@code expenses}. */
    @Query("DELETE FROM expenses")
    void deleteAllExpenses();
}
