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

    public ExpenseRepository(PitStopDatabase db) {
        this.expenseDao = db.expenseDao();
        this.receiptDao = db.receiptDao();
    }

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

    public List<MonthTotalRow> getMonthlyTotalsSync(long vehicleId) {
        return expenseDao.getMonthlyTotalsSync(vehicleId);
    }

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

        public ExpenseAnalyticsBundle(List<Expense> expenses,
                                      Map<String, Double> categoryTotals,
                                      List<MonthTotalRow> monthlyTotals) {
            this.expenses = expenses;
            this.categoryTotals = categoryTotals;
            this.monthlyTotals = monthlyTotals;
        }
    }
}
