package com.example.pitstoppro.boundary;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.adapter.ExpenseAdapter;
import com.example.pitstoppro.boundary.view.MonthlySpendingChartView;
import com.example.pitstoppro.control.ExpenseController;
import com.example.pitstoppro.entity.Expense;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.FormatUtils;

import java.util.List;
import java.util.Map;

/** Screen 12 - Records: Expenses &amp; Analytics Tab fragment backed by Room ExpenseRepository. */
public class ExpensesTabFragment extends Fragment {
    private final ExpenseController controller = new ExpenseController();

    private TextView tvTotalSpending;
    private TextView tvCostPerKm;
    private TextView tvCatFuel;
    private TextView tvCatMaint;
    private TextView tvCatRepairs;
    private TextView tvCatOther;
    private TextView tvExpensesEmptyChart;
    private MonthlySpendingChartView monthlySpendingChart;
    private EditText etExpenseSearch;
    private TextView filterAll;
    private TextView filterFuel;
    private TextView filterMaint;
    private TextView filterOther;
    private TextView tvExpensesEmptyList;
    private RecyclerView rvExpenses;

    private String selectedFilter = "All";
    private String searchQuery = "";

    /**
     * Inflates the Expenses &amp; Analytics tab fragment layout.
     *
     * @param inflater           the inflater used to inflate views in the fragment
     * @param container          the optional parent view that the fragment UI will attach to
     * @param savedInstanceState previously saved state, if any
     * @return the inflated root view
     */
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_records_expenses, container, false);
    }

    /**
     * Binds summary views, filter chips, chart, search text watcher, and loads initial expense data.
     *
     * @param view               the root view returned by {@link #onCreateView}
     * @param savedInstanceState previously saved state, if any
     */
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvTotalSpending = view.findViewById(R.id.tvExpensesTotalSpending);
        tvCostPerKm = view.findViewById(R.id.tvExpensesCostPerKm);
        tvCatFuel = view.findViewById(R.id.tvCatFuel);
        tvCatMaint = view.findViewById(R.id.tvCatMaintenance);
        tvCatRepairs = view.findViewById(R.id.tvCatRepairs);
        tvCatOther = view.findViewById(R.id.tvCatOther);
        tvExpensesEmptyChart = view.findViewById(R.id.tvExpensesEmptyChart);
        monthlySpendingChart = view.findViewById(R.id.monthlySpendingChart);
        etExpenseSearch = view.findViewById(R.id.etExpenseSearch);
        tvExpensesEmptyList = view.findViewById(R.id.tvExpensesEmptyList);

        filterAll = view.findViewById(R.id.filterExpAll);
        filterFuel = view.findViewById(R.id.filterExpFuel);
        filterMaint = view.findViewById(R.id.filterExpMaint);
        filterOther = view.findViewById(R.id.filterExpOther);

        rvExpenses = view.findViewById(R.id.rvExpenses);
        rvExpenses.setLayoutManager(new LinearLayoutManager(requireContext()));

        filterAll.setOnClickListener(v -> { selectedFilter = "All"; bindData(); });
        filterFuel.setOnClickListener(v -> { selectedFilter = "Fuel"; bindData(); });
        filterMaint.setOnClickListener(v -> { selectedFilter = "Maintenance"; bindData(); });
        filterOther.setOnClickListener(v -> { selectedFilter = "Other"; bindData(); });

        if (etExpenseSearch != null) {
            etExpenseSearch.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {}

                @Override
                public void afterTextChanged(Editable s) {
                    searchQuery = s == null ? "" : s.toString().trim();
                    bindData();
                }
            });
        }

        bindData();
    }

    /** Reloads expense totals, chart data, and filtered list items whenever the fragment resumes. */
    @Override
    public void onResume() {
        super.onResume();
        bindData();
    }

    /**
     * Updates the search filter string and rebinds the expense list.
     *
     * @param query search text to filter expenses by (null treated as empty)
     */
    public void setSearchQuery(String query) {
        this.searchQuery = query == null ? "" : query.trim();
        bindData();
    }

    /** Loads category totals, monthly chart bars, and filtered expenses into the tab UI. */
    public void bindData() {
        if (!isAdded() || rvExpenses == null) return;
        controller.getExpensesTabBundleAsync(selectedFilter, searchQuery, bundle -> {
            if (!isAdded() || rvExpenses == null || bundle == null) return;
            Vehicle v = bundle.activeVehicle;
            Map<String, Double> sums = bundle.categoryTotals;

            double fuelSum = sums.getOrDefault("Fuel", 0.0);
            double maintSum = sums.getOrDefault("Maintenance", 0.0);
            double repairSum = sums.getOrDefault("Repairs", 0.0);
            double otherSum = sums.getOrDefault("Other", 0.0);
            double total = fuelSum + maintSum + repairSum + otherSum;

            tvTotalSpending.setText(FormatUtils.formatPkr(total));
            if (v != null && v.getTrackedDistanceKm() > 0 && total > 0) {
                tvCostPerKm.setText("PKR " + FormatUtils.formatDecimal1(total / v.getTrackedDistanceKm()) + "/km");
                tvCostPerKm.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_lime));
            } else {
                tvCostPerKm.setText("—");
                tvCostPerKm.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            }

            tvCatFuel.setText(FormatUtils.formatPkr(fuelSum));
            tvCatMaint.setText(FormatUtils.formatPkr(maintSum));
            tvCatRepairs.setText(FormatUtils.formatPkr(repairSum));
            tvCatOther.setText(FormatUtils.formatPkr(otherSum));

            List<MonthlySpendingChartView.BarDatum> chartBars = MonthlySpendingChartView.buildBarData(bundle.monthlyTotals);
            if (chartBars.isEmpty()) {
                tvExpensesEmptyChart.setVisibility(View.VISIBLE);
                monthlySpendingChart.setVisibility(View.GONE);
            } else {
                tvExpensesEmptyChart.setVisibility(View.GONE);
                monthlySpendingChart.setVisibility(View.VISIBLE);
                monthlySpendingChart.setMonthlyData(bundle.monthlyTotals);
            }

            styleFilter(filterAll, "All".equals(selectedFilter));
            styleFilter(filterFuel, "Fuel".equals(selectedFilter));
            styleFilter(filterMaint, "Maintenance".equals(selectedFilter));
            styleFilter(filterOther, "Other".equals(selectedFilter));

            List<Expense> list = bundle.expenses;
            if (list.isEmpty()) {
                tvExpensesEmptyList.setVisibility(View.VISIBLE);
                rvExpenses.setVisibility(View.GONE);
            } else {
                tvExpensesEmptyList.setVisibility(View.GONE);
                rvExpenses.setVisibility(View.VISIBLE);
                rvExpenses.setAdapter(new ExpenseAdapter(list));
            }
        });
    }

    private void styleFilter(TextView tv, boolean active) {
        tv.setBackgroundResource(active ? R.drawable.bg_pill_lime : R.drawable.bg_pill_dark);
        tv.setTextColor(ContextCompat.getColor(requireContext(),
                active ? R.color.accent_lime_text_on : R.color.text_secondary));
    }
}
