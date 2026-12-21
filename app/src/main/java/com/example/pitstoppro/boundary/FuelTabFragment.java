package com.example.pitstoppro.boundary;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.adapter.FuelRecordAdapter;
import com.example.pitstoppro.boundary.view.FuelEconomyChartView;
import com.example.pitstoppro.control.FuelController;
import com.example.pitstoppro.entity.FuelEconomySummary;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.utils.FormatUtils;

import java.util.ArrayList;
import java.util.List;

/** Screen 08 - Records: Fuel Tab fragment backed by Room FuelRepository. */
public class FuelTabFragment extends Fragment {
    private final FuelController controller = new FuelController();

    private TextView tvAvgEconomy;
    private TextView tvTotalLitres;
    private TextView tvTotalSpend;
    private FuelEconomyChartView fuelEconomyChart;
    private TextView tvFuelEmptyChartHint;
    private TextView tvFuelEmptyRecords;
    private RecyclerView rvFuelHistory;

    /**
     * Inflates the Fuel tab fragment layout.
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
        return inflater.inflate(R.layout.fragment_records_fuel, container, false);
    }

    /**
     * Binds summary text views, economy chart, history list, and loads fuel data.
     *
     * @param view               the root view returned by {@link #onCreateView}
     * @param savedInstanceState previously saved state, if any
     */
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvAvgEconomy = view.findViewById(R.id.tvFuelAvgEconomy);
        tvTotalLitres = view.findViewById(R.id.tvFuelTotalLitres);
        tvTotalSpend = view.findViewById(R.id.tvFuelTotalSpend);
        fuelEconomyChart = view.findViewById(R.id.fuelEconomyChart);
        tvFuelEmptyChartHint = view.findViewById(R.id.tvFuelEmptyChartHint);
        tvFuelEmptyRecords = view.findViewById(R.id.tvFuelEmptyRecords);
        rvFuelHistory = view.findViewById(R.id.rvFuelHistory);
        rvFuelHistory.setLayoutManager(new LinearLayoutManager(requireContext()));

        bindData();
    }

    /** Reloads fuel summary metrics, economy chart, and history cards whenever the fragment resumes. */
    @Override
    public void onResume() {
        super.onResume();
        bindData();
    }

    /** Loads fuel records and economy summary asynchronously and updates the tab UI. */
    public void bindData() {
        if (!isAdded() || rvFuelHistory == null) return;
        controller.getFuelHistoryAndSummaryAsync(bundle -> {
            if (!isAdded() || rvFuelHistory == null || bundle == null) return;
            List<FuelRecord> records = bundle.records;
            FuelEconomySummary summary = bundle.summary;

            double litresSum = 0;
            double spendSum = 0;
            for (FuelRecord f : records) {
                litresSum += f.getLitres();
                if (f.getAmountPKR() != null) {
                    spendSum += f.getAmountPKR().doubleValue();
                }
            }

            tvAvgEconomy.setText(summary.hasCompletedCycle()
                    ? FormatUtils.formatDecimal2(summary.getAverageEconomyKmL()) + " km/L"
                    : "Pending");
            tvTotalLitres.setText(FormatUtils.formatDecimal1(litresSum) + " L");
            tvTotalSpend.setText(spendSum >= 1000 ? FormatUtils.formatPkrCompact(spendSum) : FormatUtils.formatPkr(spendSum));

            List<Float> chartValues = new ArrayList<>();
            List<String> chartLabels = new ArrayList<>();
            for (int i = records.size() - 1; i >= 0; i--) {
                FuelRecord f = records.get(i);
                if (f.isFullTank() && f.getCycleEconomyKmL() > 0) {
                    float val = (float) f.getCycleEconomyKmL();
                    chartValues.add(val);
                    chartLabels.add(f.getDateLabel() + " (" + FormatUtils.formatDecimal2(val) + ")");
                }
            }
            if (chartValues.isEmpty()) {
                fuelEconomyChart.setVisibility(View.GONE);
                tvFuelEmptyChartHint.setVisibility(View.VISIBLE);
            } else {
                fuelEconomyChart.setVisibility(View.VISIBLE);
                tvFuelEmptyChartHint.setVisibility(View.GONE);
                fuelEconomyChart.setCycleData(chartValues, chartLabels);
            }

            if (records.isEmpty()) {
                tvFuelEmptyRecords.setVisibility(View.VISIBLE);
                rvFuelHistory.setVisibility(View.GONE);
            } else {
                tvFuelEmptyRecords.setVisibility(View.GONE);
                rvFuelHistory.setVisibility(View.VISIBLE);
                rvFuelHistory.setAdapter(new FuelRecordAdapter(records, this::confirmDeleteFuelRecord));
            }
        });
    }

    /**
     * Shows a confirmation dialog before deleting the specified fuel record and its linked expense.
     *
     * @param record the fuel record to confirm deletion for
     * @return the displayed {@link AlertDialog}, or {@code null} if the record is null or fragment
     *         is detached
     */
    public AlertDialog confirmDeleteFuelRecord(FuelRecord record) {
        if (record == null || !isAdded()) return null;
        String station = record.getStationName() == null || record.getStationName().trim().isEmpty()
                ? "Fuel Refill" : record.getStationName().trim();
        String litresText = FormatUtils.formatDecimal1(record.getLitres()) + " L";
        String amountText = record.getAmountPKR() != null
                ? FormatUtils.formatPkr(record.getAmountPKR()) : "PKR 0";
        String dateText = record.getDateLabel() != null ? record.getDateLabel() : "";

        String message = "Are you sure you want to delete this fuel record?\n\n"
                + station + "\n"
                + litresText + "\n"
                + amountText + "\n"
                + dateText + "\n\n"
                + "This will also remove its associated fuel expense from your expense history.";

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle("Delete Fuel Record?")
                .setMessage(message)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, which) -> executeDeleteFuelRecord(record.getExpenseId()))
                .create();
        dialog.show();
        return dialog;
    }

    private void executeDeleteFuelRecord(long fuelRecordId) {
        controller.removeFuelRecordAsync(fuelRecordId, deleted -> {
            if (!isAdded()) return;
            if (Boolean.TRUE.equals(deleted)) {
                bindData();
                if (getActivity() instanceof DashboardActivity) {
                    ((DashboardActivity) getActivity()).notifyVehicleListChanged();
                }
                Toast.makeText(requireContext(), "Fuel record deleted", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(requireContext(), "Could not delete fuel record", Toast.LENGTH_SHORT).show();
            }
        });
    }
}
