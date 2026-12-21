package com.example.pitstoppro.control;

import com.example.pitstoppro.utils.MainThreadHelper;

import com.example.pitstoppro.data.MockDataProvider;
import com.example.pitstoppro.data.repository.ExpenseRepository;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.ResultCallback;
import com.example.pitstoppro.entity.Expense;
import com.example.pitstoppro.entity.MonthlySpendingPoint;
import com.example.pitstoppro.entity.ReceiptData;
import com.example.pitstoppro.entity.Vehicle;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Orchestrates expense aggregation, search/category filtering, monthly totals, and saving general expenses. */
public class ExpenseController {
    private final MockDataProvider fallbackRepo = MockDataProvider.getInstance();

    public List<Expense> getExpenses(long vehicleId, String categoryFilter) {
        if (RepositoryProvider.isInitialized()) {
            return RepositoryProvider.get().getExpenses().searchExpensesSync(vehicleId, categoryFilter, "");
        }
        List<Expense> all = fallbackRepo.getExpensesForVehicle(vehicleId);
        if (categoryFilter == null || "All".equalsIgnoreCase(categoryFilter)) {
            return all;
        }
        return all.stream()
                .filter(Objects::nonNull)
                .filter(e -> categoryFilter.equalsIgnoreCase(e.getCategory()))
                .collect(Collectors.toList());
    }

    public double sumByCategory(long vehicleId, String category) {
        if (RepositoryProvider.isInitialized()) {
            Double val = RepositoryProvider.get().getExpenses().getCategoryTotalsSync(vehicleId).get(category);
            return val != null ? val : 0.0;
        }
        if (category == null) return 0.0;
        return fallbackRepo.getExpensesForVehicle(vehicleId).stream()
                .filter(Objects::nonNull)
                .filter(e -> category.equalsIgnoreCase(e.getCategory()) && e.getAmountPKR() != null)
                .mapToDouble(e -> e.getAmountPKR().doubleValue())
                .sum();
    }

    /**
     * Groups and sums expenses by category in deterministic insertion order while ignoring null
     * entries or missing amounts.
     */
    public static Map<String, Double> aggregateTotalsByCategory(List<Expense> expenses) {
        if (expenses == null || expenses.isEmpty()) {
            return Collections.emptyMap();
        }
        return expenses.stream()
                .filter(Objects::nonNull)
                .filter(e -> e.getCategory() != null && !e.getCategory().trim().isEmpty() && e.getAmountPKR() != null)
                .collect(Collectors.groupingBy(
                        e -> e.getCategory().trim(),
                        LinkedHashMap::new,
                        Collectors.summingDouble(e -> e.getAmountPKR().doubleValue())));
    }

    public void getExpensesTabBundleAsync(String categoryFilter, String searchQuery,
                                          ResultCallback<ExpensesTabBundle> callback) {
        if (!RepositoryProvider.isInitialized()) {
            Vehicle active = fallbackRepo.getActiveVehicle();
            List<Expense> list = active == null ? Collections.emptyList()
                    : getExpenses(active.getVehicleId(), categoryFilter);
            Map<String, Double> sums = new HashMap<>();
            if (active != null) {
                for (String c : new String[]{"Fuel", "Maintenance", "Repairs", "Other"}) {
                    sums.put(c, sumByCategory(active.getVehicleId(), c));
                }
            }
            if (callback != null) {
                callback.onResult(new ExpensesTabBundle(active, list, sums, Collections.emptyList()));
            }
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            Vehicle active = RepositoryProvider.get().getVehicles().getActiveVehicleSync();
            if (active == null) {
                if (callback != null) {
                    MainThreadHelper.post(() -> callback.onResult(
                            new ExpensesTabBundle(null, Collections.emptyList(), new HashMap<>(), Collections.emptyList())));
                }
                return;
            }
            ExpenseRepository expRepo = RepositoryProvider.get().getExpenses();
            List<Expense> list = expRepo.searchExpensesSync(active.getVehicleId(), categoryFilter, searchQuery);
            Map<String, Double> sums = expRepo.getCategoryTotalsSync(active.getVehicleId());
            List<MonthlySpendingPoint> months = expRepo.getMonthlySpendingPointsSync(active.getVehicleId());
            ExpensesTabBundle bundle = new ExpensesTabBundle(active, list, sums, months);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(bundle));
        });
    }

    public void addGeneralExpense(long vehicleId, String category, String description,
                                  double amountPkr, String dateLabel) {
        if (RepositoryProvider.isInitialized()) {
            RepositoryProvider.get().getExpenses().addGeneralExpenseSync(
                    vehicleId, category, description, amountPkr, dateLabel, null, null);
        } else {
            fallbackRepo.addGeneralExpense(vehicleId, category, description, amountPkr, dateLabel);
        }
    }

    public void addGeneralExpenseAsync(long vehicleId, String category, String description,
                                       double amountPkr, String dateLabel,
                                       Long receiptId, String receiptUri,
                                       Runnable onDone) {
        if (!RepositoryProvider.isInitialized()) {
            fallbackRepo.addGeneralExpense(vehicleId, category, description, amountPkr, dateLabel);
            if (onDone != null) onDone.run();
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            RepositoryProvider.get().getExpenses().addGeneralExpenseSync(
                    vehicleId, category, description, amountPkr, dateLabel, receiptId, receiptUri);
            if (onDone != null) MainThreadHelper.post(onDone);
        });
    }

    public void saveDraftReceiptAsync(String imagePath, String rawText, String merchantName,
                                      String totalAmountPkr, String pricePerLitrePkr,
                                      String litres, String detectedDateText,
                                      float confidenceScore, ResultCallback<ReceiptData> callback) {
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(null);
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            Vehicle active = RepositoryProvider.get().getVehicles().getActiveVehicleSync();
            long vid = active != null ? active.getVehicleId() : -1L;
            if (vid <= 0) {
                if (callback != null) MainThreadHelper.post(() -> callback.onResult(null));
                return;
            }
            long id = RepositoryProvider.get().getReceipts().saveDraftReceiptSync(
                    vid, imagePath, rawText, merchantName, totalAmountPkr,
                    pricePerLitrePkr, litres, detectedDateText, confidenceScore);
            ReceiptData saved = RepositoryProvider.get().getReceipts().getByIdSync(id);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(saved));
        });
    }

    public void updateReviewedReceiptDraftAsync(long receiptId, String merchant, String amount,
                                                String price, String litres, String date,
                                                Runnable onDone) {
        if (!RepositoryProvider.isInitialized() || receiptId <= 0) {
            if (onDone != null) onDone.run();
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            RepositoryProvider.get().getReceipts().updateReviewedDraftSync(
                    receiptId, merchant, amount, price, litres, date);
            if (onDone != null) MainThreadHelper.post(onDone);
        });
    }

    /** Combined expenses tab payload with active vehicle, filtered rows, category totals, and monthly series. */
    public static class ExpensesTabBundle {
        public final Vehicle activeVehicle;
        public final List<Expense> expenses;
        public final Map<String, Double> categoryTotals;
        public final List<MonthlySpendingPoint> monthlyTotals;

        public ExpensesTabBundle(Vehicle activeVehicle, List<Expense> expenses,
                                 Map<String, Double> categoryTotals, List<MonthlySpendingPoint> monthlyTotals) {
            this.activeVehicle = activeVehicle;
            this.expenses = expenses;
            this.categoryTotals = categoryTotals;
            this.monthlyTotals = monthlyTotals;
        }
    }
}
