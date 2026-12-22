package com.example.pitstoppro.boundary;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.adapter.RecentActivityAdapter;
import com.example.pitstoppro.control.DashboardController;
import com.example.pitstoppro.entity.ActivityFeedItem;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.service.TripTrackingService;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.FormatUtils;
import com.example.pitstoppro.utils.ImageLoadUtils;

import java.util.List;

/** Screen 02 - Main Dashboard boundary fragment with first-launch empty state. */
public class HomeFragment extends Fragment {
    private final DashboardController controller = new DashboardController();

    private View homeEmptyStateContainer;
    private View dashboardContentContainer;
    private TextView tvHeaderVehicleName;
    private ImageView ivHeaderSwitchChevron;
    private ImageView ivDashboardCarPhoto;
    private View layoutDashboardCarPlaceholder;
    private TextView tvDashboardPlaceholderBody;
    private TextView tvGpsStatusLabel;
    private TextView tvDashboardRegNo;
    private TextView tvDashboardOdometer;
    private TextView tvKpiTrackedDistance;
    private TextView tvKpiTrackedSub;
    private TextView tvKpiFuelEconomy;
    private TextView tvKpiFuelCycles;
    private TextView tvKpiMonthlySpend;
    private TextView tvKpiMonthlyLitres;
    private TextView tvKpiNextServiceDist;
    private TextView tvKpiNextServiceLabel;
    private TextView tvMaintCardTitle;
    private TextView tvMaintCardSub;
    private TextView tvMaintCardBadge;
    private ProgressBar progressHomeMaint;
    private TextView tvMaintCardUsage;
    private TextView tvHomeEmptyActivity;
    private RecyclerView rvRecentActivity;
    private Vehicle currentActiveVehicle;

    /**
     * Inflates the Home dashboard fragment layout.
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
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    /**
     * Binds dashboard views, empty-state CTA, quick actions, KPI card navigation, and loads initial
     * dashboard data.
     *
     * @param view               the root view returned by {@link #onCreateView}
     * @param savedInstanceState previously saved state, if any
     */
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        homeEmptyStateContainer = view.findViewById(R.id.homeEmptyStateContainer);
        dashboardContentContainer = view.findViewById(R.id.dashboardContentContainer);
        tvHeaderVehicleName = view.findViewById(R.id.tvHeaderVehicleName);
        ivHeaderSwitchChevron = view.findViewById(R.id.ivHeaderSwitchChevron);
        ivDashboardCarPhoto = view.findViewById(R.id.ivDashboardCarPhoto);
        layoutDashboardCarPlaceholder = view.findViewById(R.id.layoutDashboardCarPlaceholder);
        tvDashboardPlaceholderBody = view.findViewById(R.id.tvDashboardPlaceholderBody);
        tvGpsStatusLabel = view.findViewById(R.id.tvGpsStatusLabel);
        tvDashboardRegNo = view.findViewById(R.id.tvDashboardRegNo);
        tvDashboardOdometer = view.findViewById(R.id.tvDashboardOdometer);
        tvKpiTrackedDistance = view.findViewById(R.id.tvKpiTrackedDistance);
        tvKpiTrackedSub = view.findViewById(R.id.tvKpiTrackedSub);
        tvKpiFuelEconomy = view.findViewById(R.id.tvKpiFuelEconomy);
        tvKpiFuelCycles = view.findViewById(R.id.tvKpiFuelCycles);
        tvKpiMonthlySpend = view.findViewById(R.id.tvKpiMonthlySpend);
        tvKpiMonthlyLitres = view.findViewById(R.id.tvKpiMonthlyLitres);
        tvKpiNextServiceDist = view.findViewById(R.id.tvKpiNextServiceDist);
        tvKpiNextServiceLabel = view.findViewById(R.id.tvKpiNextServiceLabel);
        tvMaintCardTitle = view.findViewById(R.id.tvMaintCardTitle);
        tvMaintCardSub = view.findViewById(R.id.tvMaintCardSub);
        tvMaintCardBadge = view.findViewById(R.id.tvMaintCardBadge);
        progressHomeMaint = view.findViewById(R.id.progressHomeMaint);
        tvMaintCardUsage = view.findViewById(R.id.tvMaintCardUsage);
        tvHomeEmptyActivity = view.findViewById(R.id.tvHomeEmptyActivity);
        rvRecentActivity = view.findViewById(R.id.rvRecentActivity);
        rvRecentActivity.setLayoutManager(new LinearLayoutManager(requireContext()));

        view.findViewById(R.id.btnHomeAddFirstVehicle).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), VehicleActivity.class)));

        view.findViewById(R.id.btnSwitchVehicleHeader).setOnClickListener(v -> showVehicleSwitcher());
        view.findViewById(R.id.btnHomeNotifications).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), NotificationPreviewActivity.class)));
        view.findViewById(R.id.btnHomeSettings).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SettingsActivity.class)));

        view.findViewById(R.id.btnDashboardVehicleProfile).setOnClickListener(v -> {
            if (currentActiveVehicle == null) return;
            Intent intent = new Intent(requireContext(), VehicleProfileActivity.class);
            intent.putExtra(Constants.EXTRA_VEHICLE_ID, currentActiveVehicle.getVehicleId());
            startActivity(intent);
        });

        view.findViewById(R.id.cardKpiTracked).setOnClickListener(v -> switchMainTab(Constants.TAB_TRIPS, -1));
        view.findViewById(R.id.cardKpiFuelEconomy).setOnClickListener(v -> switchMainTab(Constants.TAB_RECORDS, Constants.RECORDS_SUBTAB_FUEL));
        view.findViewById(R.id.cardKpiMonthlyFuel).setOnClickListener(v -> switchMainTab(Constants.TAB_RECORDS, Constants.RECORDS_SUBTAB_EXPENSES));
        view.findViewById(R.id.cardKpiNextService).setOnClickListener(v -> switchMainTab(Constants.TAB_RECORDS, Constants.RECORDS_SUBTAB_MAINTENANCE));
        view.findViewById(R.id.btnHomeViewMaintenance).setOnClickListener(v -> switchMainTab(Constants.TAB_RECORDS, Constants.RECORDS_SUBTAB_MAINTENANCE));

        view.findViewById(R.id.qaAddFuel).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), FuelActivity.class)));
        view.findViewById(R.id.qaViewTrips).setOnClickListener(v ->
                switchMainTab(Constants.TAB_TRIPS, -1));
        view.findViewById(R.id.qaMaintenance).setOnClickListener(v ->
                switchMainTab(Constants.TAB_RECORDS, Constants.RECORDS_SUBTAB_MAINTENANCE));
        view.findViewById(R.id.qaAddExpense).setOnClickListener(v ->
                AddExpenseDialogHelper.show(requireContext(), currentActiveVehicle, this::bindData));
        view.findViewById(R.id.btnHomeSeeAllActivity).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), TripHistoryActivity.class)));

        bindData();
    }

    /** Reloads active vehicle KPIs, maintenance status, and recent activity whenever the fragment resumes. */
    @Override
    public void onResume() {
        super.onResume();
        bindData();
    }

    /** Loads the dashboard bundle asynchronously and renders the active vehicle summary or empty state. */
    public void bindData() {
        if (!isAdded() || tvHeaderVehicleName == null) return;
        controller.loadDashboardAsync(bundle -> {
            if (!isAdded() || tvHeaderVehicleName == null || bundle == null) return;
            List<Vehicle> allVehicles = bundle.allVehicles;
            Vehicle v = bundle.activeVehicle;
            currentActiveVehicle = v;

            if (v == null) {
                tvHeaderVehicleName.setText("No vehicle added");
                ivHeaderSwitchChevron.setVisibility(View.GONE);
                homeEmptyStateContainer.setVisibility(View.VISIBLE);
                dashboardContentContainer.setVisibility(View.GONE);
                return;
            }

            homeEmptyStateContainer.setVisibility(View.GONE);
            dashboardContentContainer.setVisibility(View.VISIBLE);
            tvHeaderVehicleName.setText(v.getDisplayNameWithYear());
            ivHeaderSwitchChevron.setVisibility(allVehicles.size() > 1 ? View.VISIBLE : View.GONE);

            boolean loadedPhoto = ImageLoadUtils.loadPhotoIntoImageView(ivDashboardCarPhoto, v.getPhotoPath());
            ivDashboardCarPhoto.setVisibility(loadedPhoto ? View.VISIBLE : View.GONE);
            layoutDashboardCarPlaceholder.setVisibility(loadedPhoto ? View.GONE : View.VISIBLE);
            tvDashboardPlaceholderBody.setText(v.getBodyStyle() + " • No photo uploaded");

            if (v.getRegistrationNo() != null && !v.getRegistrationNo().isEmpty()) {
                tvDashboardRegNo.setVisibility(View.VISIBLE);
                tvDashboardRegNo.setText(v.getRegistrationNo());
            } else {
                tvDashboardRegNo.setVisibility(View.GONE);
            }

            tvDashboardOdometer.setText(FormatUtils.formatNumberInt(v.getCurrentOdometerKm()));
            boolean trackingNow = TripTrackingService.isCurrentlyTracking();
            tvGpsStatusLabel.setText(trackingNow ? "GPS Tracking Active" : "GPS Tracking Inactive");
            tvGpsStatusLabel.setTextColor(ContextCompat.getColor(requireContext(),
                    trackingNow ? R.color.accent_green : R.color.text_secondary));

            tvKpiTrackedDistance.setText(FormatUtils.formatKmInt(v.getTrackedDistanceKm()));
            tvKpiTrackedSub.setText(v.getTrackedDistanceKm() > 0 ? v.getTrackedSinceLabel() : "No trips recorded yet");
            tvKpiFuelEconomy.setText(v.getFuelCyclesCount() > 0 && v.getFuelEconomyKmL() > 0
                    ? FormatUtils.formatDecimal2(v.getFuelEconomyKmL()) + " km/L"
                    : "Pending");
            tvKpiFuelCycles.setText(v.getFuelCyclesCount() > 0
                    ? v.getFuelCyclesCount() + (v.getFuelCyclesCount() == 1 ? " full-tank cycle" : " full-tank cycles")
                    : (v.getTotalFuelLitres() > 0 ? "Awaiting next full tank" : "No fuel records yet"));
            tvKpiMonthlySpend.setText(FormatUtils.formatPkr(v.getMonthlyFuelSpendPkr()));
            tvKpiMonthlyLitres.setText(FormatUtils.formatDecimal1(v.getMonthlyFuelLitres()) + " L this month");

            MaintenanceItem m = bundle.nextMaintenance;
            if (m == null) {
                tvKpiNextServiceDist.setText("Not set");
                tvKpiNextServiceDist.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
                tvKpiNextServiceLabel.setText("No schedule configured");
                tvMaintCardTitle.setText("Maintenance Schedule");
                tvMaintCardSub.setText("No maintenance schedule configured yet");
                tvMaintCardBadge.setText("Not Configured");
                tvMaintCardBadge.setBackgroundResource(R.drawable.bg_pill_dark);
                tvMaintCardBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
                progressHomeMaint.setVisibility(View.GONE);
                tvMaintCardUsage.setText("Awaiting maintenance items");
            } else {
                double rem = m.remainingKm(v.getCurrentOdometerKm());
                int usedPct = m.getUsedPercent(v.getCurrentOdometerKm());
                double driven = m.getDrivenSinceLastService(v.getCurrentOdometerKm());
                progressHomeMaint.setVisibility(View.VISIBLE);
                tvMaintCardTitle.setText(m.getDashboardTitle());
                tvMaintCardSub.setText("Interval: " + FormatUtils.formatKmInt(m.getIntervalKm())
                        + " • Due at " + FormatUtils.formatKmInt(m.getDueAtOdometerKm()));
                tvMaintCardUsage.setText(FormatUtils.formatNumberInt(driven) + " / "
                        + FormatUtils.formatKmInt(m.getIntervalKm()) + " used");
                progressHomeMaint.setProgress(usedPct);

                if (m.getStatus() == MaintenanceStatus.OVERDUE) {
                    String overdueStr = FormatUtils.formatKmInt(Math.abs(rem));
                    tvKpiNextServiceDist.setText(overdueStr);
                    tvKpiNextServiceDist.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_red));
                    tvKpiNextServiceLabel.setText(m.getComponentName() + " overdue");
                    tvMaintCardBadge.setText("Overdue " + overdueStr);
                    tvMaintCardBadge.setBackgroundResource(R.drawable.bg_pill_red);
                    tvMaintCardBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_red));
                    progressHomeMaint.setProgressDrawable(ContextCompat.getDrawable(requireContext(), R.drawable.progress_bar_red));
                } else if (m.getStatus() == MaintenanceStatus.DUE_SOON) {
                    String remStr = FormatUtils.formatKmInt(Math.max(0, rem));
                    tvKpiNextServiceDist.setText(remStr);
                    tvKpiNextServiceDist.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_orange));
                    tvKpiNextServiceLabel.setText(m.getComponentName() + " due");
                    tvMaintCardBadge.setText("Due in " + remStr);
                    tvMaintCardBadge.setBackgroundResource(R.drawable.bg_pill_orange);
                    tvMaintCardBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_orange));
                    progressHomeMaint.setProgressDrawable(ContextCompat.getDrawable(requireContext(), R.drawable.progress_bar_orange));
                } else {
                    String remStr = FormatUtils.formatKmInt(Math.max(0, rem));
                    tvKpiNextServiceDist.setText(remStr);
                    tvKpiNextServiceDist.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_green));
                    tvKpiNextServiceLabel.setText(m.getComponentName() + " on track");
                    tvMaintCardBadge.setText(remStr + " left");
                    tvMaintCardBadge.setBackgroundResource(R.drawable.bg_pill_green);
                    tvMaintCardBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_green));
                    progressHomeMaint.setProgressDrawable(ContextCompat.getDrawable(requireContext(), R.drawable.progress_bar_lime));
                }
            }

            List<ActivityFeedItem> feed = bundle.recentActivity;
            if (feed.isEmpty()) {
                tvHomeEmptyActivity.setVisibility(View.VISIBLE);
                rvRecentActivity.setVisibility(View.GONE);
            } else {
                tvHomeEmptyActivity.setVisibility(View.GONE);
                rvRecentActivity.setVisibility(View.VISIBLE);
                rvRecentActivity.setAdapter(new RecentActivityAdapter(feed, false, item -> {
                    if (item.getType() == ActivityFeedItem.Type.TRIP) {
                        Intent i = new Intent(requireContext(), TripActivity.class);
                        i.putExtra(Constants.EXTRA_TRIP_ID, item.getTargetId());
                        startActivity(i);
                    } else if (item.getType() == ActivityFeedItem.Type.FUEL) {
                        switchMainTab(Constants.TAB_RECORDS, Constants.RECORDS_SUBTAB_FUEL);
                    } else {
                        Intent i = new Intent(requireContext(), MaintenanceActivity.class);
                        i.putExtra(Constants.EXTRA_MAINTENANCE_ITEM_ID, item.getTargetId());
                        startActivity(i);
                    }
                }));
            }
        });
    }

    private void showVehicleSwitcher() {
        controller.loadDashboardAsync(bundle -> {
            if (!isAdded() || bundle == null || bundle.allVehicles.size() <= 1) return;
            List<Vehicle> list = bundle.allVehicles;
            String[] labels = new String[list.size()];
            int checked = 0;
            for (int i = 0; i < list.size(); i++) {
                Vehicle v = list.get(i);
                String regSuffix = v.getRegistrationNo().isEmpty() ? "" : " • " + v.getRegistrationNo();
                labels[i] = v.getDisplayNameWithYear() + regSuffix;
                if (v.isActive()) checked = i;
            }
            new AlertDialog.Builder(requireContext())
                    .setTitle("Select Active Vehicle")
                    .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                        dialog.dismiss();
                        controller.selectVehicleAsync(list.get(which).getVehicleId(), this::bindData);
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });
    }

    private void switchMainTab(int tab, int recordsSubTab) {
        if (getActivity() instanceof DashboardActivity) {
            ((DashboardActivity) getActivity()).navigateToTab(tab, recordsSubTab);
        }
    }
}
