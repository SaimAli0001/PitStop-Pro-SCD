package com.example.pitstoppro.data.repository;

import android.os.Handler;
import android.os.Looper;

import com.example.pitstoppro.data.dao.ExpenseDao;
import com.example.pitstoppro.data.dao.ReceiptDao;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.local.entity.CategoryTotalRow;
import com.example.pitstoppro.data.local.entity.ExpenseEntity;
import com.example.pitstoppro.data.local.entity.MonthTotalRow;
import com.example.pitstoppro.data.mapper.EntityMapper;
import com.example.pitstoppro.entity.Expense;
import com.example.pitstoppro.entity.MonthlySpendingPoint;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Room-backed repository owning the single authoritative expenses ledger,
 * category totals, monthly analytics, and search/filtering.
 */
public class ExpenseRepository {
    private final ExpenseDao expenseDao;
    private final ReceiptDao receiptDao;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    /**
     * Creates an expense repository backed by the given Room database.
     *
     * @param db Room database providing {@link ExpenseDao} and {@link ReceiptDao}
     */
    public ExpenseRepository(PitStopDatabase db) {
        this.expenseDao = db.expenseDao();
        this.receiptDao = db.receiptDao();
    }

    /**
     * Synchronously queries expenses for a vehicle filtered by category and search text.
     * A {@code null} or blank {@code categoryFilter} defaults to {@code "All"}.
     *
     * @param vehicleId target vehicle ID
     * @param categoryFilter category name to match, or {@code "All"} / blank for all categories
     * @param query substring search filter; {@code null} is treated as empty
     * @return matching {@link Expense} domain objects, or an empty list if none exist
     */
    public List<Expense> searchExpensesSync(long vehicleId, String categoryFilter, String query) {
        String cat = (categoryFilter == null || categoryFilter.trim().isEmpty()) ? "All" : categoryFilter.trim();
        String q = query == null ? "" : query.trim();
        List<ExpenseEntity> rows = expenseDao.searchExpensesSync(vehicleId, cat, q);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        return rows.stream()
                .map(EntityMapper::toDomain)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    /**
     * Synchronously aggregates total expense amounts grouped by category for one vehicle.
     *
     * @param vehicleId target vehicle ID
     * @return map of category name to summed PKR amount, or an empty map if no rows exist
     */
    public Map<String, Double> getCategoryTotalsSync(long vehicleId) {
        List<CategoryTotalRow> rows = expenseDao.getCategoryTotalsSync(vehicleId);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyMap();
        }
        return rows.stream()
                .filter(row -> row != null && row.category != null)
                .collect(Collectors.toMap(
                        row -> row.category,
                        row -> row.totalAmount,
                        Double::sum));
    }

    /**
     * Synchronously returns raw monthly expense total rows for one vehicle.
     *
     * @param vehicleId target vehicle ID
     * @return list of {@link MonthTotalRow} aggregates from {@link ExpenseDao}
     */
    public List<MonthTotalRow> getMonthlyTotalsSync(long vehicleId) {
        return expenseDao.getMonthlyTotalsSync(vehicleId);
    }

    /**
     * Synchronously converts monthly expense total rows into domain {@link MonthlySpendingPoint} items.
     *
     * @param vehicleId target vehicle ID
     * @return list of spending points, or an empty list if no monthly rows exist
     */
    public List<MonthlySpendingPoint> getMonthlySpendingPointsSync(long vehicleId) {
        List<MonthTotalRow> rows = getMonthlyTotalsSync(vehicleId);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        return rows.stream()
                .filter(Objects::nonNull)
                .map(row -> new MonthlySpendingPoint(row.monthKey, row.totalAmount))
                .collect(Collectors.toList());
    }

    /**
     * Synchronously inserts a general expense record stamped with the current wall clock and, when
     * a valid {@code receiptId} is supplied, marks that receipt {@code "CONFIRMED"}.
     *
     * @param vehicleId target vehicle ID
     * @param category expense category label
     * @param description expense description
     * @param amountPkr expense amount in PKR
     * @param dateLabel formatted display date label
     * @param receiptId linked receipt ID, or {@code null} if unattached
     * @param receiptUri permanent receipt image path or URI, or {@code null}
     * @return generated expense row ID
     */
    public long addGeneralExpenseSync(long vehicleId, String category, String description,
                                      double amountPkr, String dateLabel,
                                      Long receiptId, String receiptUri) {
        ExpenseEntity e = new ExpenseEntity();
        e.vehicleId = vehicleId;
        e.expenseType = ExpenseEntity.TYPE_GENERAL;
        e.category = category;
        e.amountPkr = BigDecimal.valueOf(amountPkr);
        e.description = description;
        e.dateLabel = dateLabel;
        e.incurredAt = System.currentTimeMillis();
        e.receiptId = receiptId;
        e.receiptUri = receiptUri;
        long id = expenseDao.insertExpense(e);
        if (receiptId != null && receiptId > 0) {
            receiptDao.updateStatus(receiptId, "CONFIRMED");
        }
        return id;
    }

    /**
     * Inserts a general expense record on {@link PitStopDatabase#DB_EXECUTOR} and posts the
     * generated row ID to {@code callback} on the main thread.
     *
     * @param vehicleId target vehicle ID
     * @param category expense category label
     * @param description expense description
     * @param amountPkr expense amount in PKR
     * @param dateLabel formatted display date label
     * @param receiptId linked receipt ID, or {@code null} if unattached
     * @param receiptUri permanent receipt image path or URI, or {@code null}
     * @param callback main-thread callback receiving the new expense ID, or {@code null}
     */
    public void addGeneralExpenseAsync(long vehicleId, String category, String description,
                                       double amountPkr, String dateLabel,
                                       Long receiptId, String receiptUri,
                                       ResultCallback<Long> callback) {
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            long id = addGeneralExpenseSync(
                    vehicleId, category, description, amountPkr, dateLabel, receiptId, receiptUri);
            if (callback != null) {
                mainHandler.post(() -> callback.onResult(id));
            }
        });
    }

    /**
     * Loads filtered expenses together with category and monthly aggregates on
     * {@link PitStopDatabase#DB_EXECUTOR}, posting the bundle to {@code callback} on the main thread.
     *
     * @param vehicleId target vehicle ID
     * @param categoryFilter category filter passed to {@link #searchExpensesSync(long, String, String)}
     * @param query search text passed to {@link #searchExpensesSync(long, String, String)}
     * @param callback main-thread callback receiving the {@link ExpenseAnalyticsBundle}, or {@code null}
     */
    public void getAnalyticsBundleAsync(long vehicleId, String categoryFilter, String query,
                                        ResultCallback<ExpenseAnalyticsBundle> callback) {
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            List<Expense> list = searchExpensesSync(vehicleId, categoryFilter, query);
            Map<String, Double> cats = getCategoryTotalsSync(vehicleId);
            List<MonthTotalRow> months = getMonthlyTotalsSync(vehicleId);
            ExpenseAnalyticsBundle bundle = new ExpenseAnalyticsBundle(list, cats, months);
            if (callback != null) {
                mainHandler.post(() -> callback.onResult(bundle));
            }
        });
    }

    /** Aggregated expense ledger rows, category totals, monthly totals, and cost-per-km summary for one vehicle. */
    public static class ExpenseAnalyticsBundle {
        public final List<Expense> expenses;
        public final Map<String, Double> categoryTotals;
        public final List<MonthTotalRow> monthlyTotals;

        /**
         * Creates an expense analytics payload.
         *
         * @param expenses filtered expense rows
         * @param categoryTotals summed PKR amounts keyed by category
         * @param monthlyTotals monthly expense aggregate rows
         */
        public ExpenseAnalyticsBundle(List<Expense> expenses,
                                      Map<String, Double> categoryTotals,
                                      List<MonthTotalRow> monthlyTotals) {
            this.expenses = expenses;
            this.categoryTotals = categoryTotals;
            this.monthlyTotals = monthlyTotals;
        }
    }
}
