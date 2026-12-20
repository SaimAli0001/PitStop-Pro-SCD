package com.example.pitstoppro.boundary;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.pitstoppro.R;
import com.example.pitstoppro.control.VehicleController;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.FormatUtils;

/** Container fragment for Records with 3 internal tabs: Fuel (08), Maintenance (10), Expenses (12). */
public class RecordsFragment extends Fragment {
    private final VehicleController vehicleController = new VehicleController();
    private Vehicle currentActiveVehicle;

    private TextView tvRecordsSubtitle;
    private TextView btnRecordsAction;
    private TextView tabFuel;
    private TextView tabMaintenance;
    private TextView tabExpenses;

    private int currentSubTab = Constants.RECORDS_SUBTAB_FUEL;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_records, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvRecordsSubtitle = view.findViewById(R.id.tvRecordsSubtitle);
        btnRecordsAction = view.findViewById(R.id.btnRecordsAction);
        tabFuel = view.findViewById(R.id.tabFuel);
        tabMaintenance = view.findViewById(R.id.tabMaintenance);
        tabExpenses = view.findViewById(R.id.tabExpenses);

        tabFuel.setOnClickListener(v -> selectSubTab(Constants.RECORDS_SUBTAB_FUEL));
        tabMaintenance.setOnClickListener(v -> selectSubTab(Constants.RECORDS_SUBTAB_MAINTENANCE));
        tabExpenses.setOnClickListener(v -> selectSubTab(Constants.RECORDS_SUBTAB_EXPENSES));

        btnRecordsAction.setOnClickListener(v -> handleHeaderAction());

        selectSubTab(currentSubTab);
    }

    @Override
    public void onResume() {
        super.onResume();
        updateHeaderForTab();
    }

    public void selectSubTab(int subTab) {
        currentSubTab = subTab;
        if (!isAdded()) return;
        updateHeaderForTab();

        Fragment child;
        if (subTab == Constants.RECORDS_SUBTAB_MAINTENANCE) {
            child = new MaintenanceTabFragment();
        } else if (subTab == Constants.RECORDS_SUBTAB_EXPENSES) {
            child = new ExpensesTabFragment();
        } else {
            child = new FuelTabFragment();
        }

        getChildFragmentManager()
                .beginTransaction()
                .replace(R.id.recordsTabContainer, child)
                .commitAllowingStateLoss();
    }

    public void refreshActiveChild() {
        if (!isAdded()) return;
        updateHeaderForTab();
        Fragment child = getChildFragmentManager().findFragmentById(R.id.recordsTabContainer);
        if (child instanceof FuelTabFragment) ((FuelTabFragment) child).bindData();
        else if (child instanceof MaintenanceTabFragment) ((MaintenanceTabFragment) child).bindData();
        else if (child instanceof ExpensesTabFragment) ((ExpensesTabFragment) child).bindData();
    }

    private void updateHeaderForTab() {
        if (tvRecordsSubtitle == null) return;
        styleTab(tabFuel, currentSubTab == Constants.RECORDS_SUBTAB_FUEL);
        styleTab(tabMaintenance, currentSubTab == Constants.RECORDS_SUBTAB_MAINTENANCE);
        styleTab(tabExpenses, currentSubTab == Constants.RECORDS_SUBTAB_EXPENSES);

        if (currentSubTab == Constants.RECORDS_SUBTAB_MAINTENANCE) {
            btnRecordsAction.setText(R.string.action_user_intervals);
            btnRecordsAction.setBackgroundResource(R.drawable.bg_btn_dark);
            btnRecordsAction.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
        } else if (currentSubTab == Constants.RECORDS_SUBTAB_EXPENSES) {
            btnRecordsAction.setText(R.string.action_add_expense);
            btnRecordsAction.setBackgroundResource(R.drawable.bg_btn_lime);
            btnRecordsAction.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_lime_text_on));
        } else {
            btnRecordsAction.setText(R.string.action_add_fuel);
            btnRecordsAction.setBackgroundResource(R.drawable.bg_btn_lime);
            btnRecordsAction.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_lime_text_on));
        }

        vehicleController.getActiveVehicleAsync(v -> {
            if (!isAdded() || tvRecordsSubtitle == null) return;
            currentActiveVehicle = v;
            if (v == null) {
                tvRecordsSubtitle.setText("No vehicle selected");
            } else if (currentSubTab == Constants.RECORDS_SUBTAB_MAINTENANCE) {
                tvRecordsSubtitle.setText(v.getDisplayName() + " • " + FormatUtils.formatKmInt(v.getCurrentOdometerKm()));
            } else if (currentSubTab == Constants.RECORDS_SUBTAB_EXPENSES) {
                tvRecordsSubtitle.setText(v.getDisplayName() + " • Stored Records");
            } else {
                String regSuffix = v.getRegistrationNo().isEmpty() ? "" : " • " + v.getRegistrationNo();
                tvRecordsSubtitle.setText(v.getDisplayName() + regSuffix);
            }
        });
    }

    private void styleTab(TextView tab, boolean selected) {
        if (selected) {
            tab.setBackgroundResource(R.drawable.bg_btn_lime);
            tab.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_lime_text_on));
        } else {
            tab.setBackground(null);
            tab.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        }
    }

    private void handleHeaderAction() {
        Vehicle v = currentActiveVehicle;
        if (v == null) {
            Toast.makeText(requireContext(), "Please add a vehicle first", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(requireContext(), VehicleActivity.class));
            return;
        }
        if (currentSubTab == Constants.RECORDS_SUBTAB_MAINTENANCE) {
            AddMaintenanceDialogHelper.show(requireContext(), v, this::refreshActiveChild);
            return;
        }
        if (currentSubTab == Constants.RECORDS_SUBTAB_FUEL) {
            startActivity(new Intent(requireContext(), FuelActivity.class));
        } else {
            AddExpenseDialogHelper.show(requireContext(), v, this::refreshActiveChild);
        }
    }
}
