package com.example.pitstoppro.boundary;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.example.pitstoppro.R;
import com.example.pitstoppro.control.DashboardController;
import com.example.pitstoppro.control.SettingsController;
import com.example.pitstoppro.service.ActivityTransitionManager;
import com.example.pitstoppro.service.TripTrackingService;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.UiInsetsHelper;

/**
 * SCD Dashboard Boundary Activity implementing the primary five-tab navigation shell
 * (Home, Garage, Trips, Records, AI), summary rendering, and active vehicle coordination
 * via {@link DashboardController}. {@link com.example.pitstoppro.MainActivity} is its launcher entry subclass.
 */
public class DashboardActivity extends AppCompatActivity {
    private static final String KEY_CURRENT_TAB = "key_current_tab";
    private final DashboardController dashboardController = new DashboardController();
    private final SettingsController settingsController = new SettingsController();
    private int currentTab = Constants.TAB_HOME;
    private View rootView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        rootView = findViewById(R.id.main);
        UiInsetsHelper.setupEdgeToEdge(this, rootView, findViewById(R.id.bottomNavRoot));

        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt(KEY_CURRENT_TAB, Constants.TAB_HOME);
        }

        int targetTab = getIntent().getIntExtra(Constants.EXTRA_TARGET_TAB, currentTab);
        int recordsSubTab = getIntent().getIntExtra(Constants.EXTRA_RECORDS_SUBTAB, -1);
        navigateToTab(targetTab, recordsSubTab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (settingsController.isAutoTripTrackingEnabled()) {
            ActivityTransitionManager.registerIfPermitted(this);
            TripTrackingService.startAutoMonitorIfEligible(this);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        int targetTab = intent.getIntExtra(Constants.EXTRA_TARGET_TAB, currentTab);
        int recordsSubTab = intent.getIntExtra(Constants.EXTRA_RECORDS_SUBTAB, -1);
        navigateToTab(targetTab, recordsSubTab);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(KEY_CURRENT_TAB, currentTab);
    }

    /**
     * Returns the controller backing dashboard summary and vehicle selection actions.
     *
     * @return the {@link DashboardController} instance
     */
    public DashboardController getDashboardController() {
        return dashboardController;
    }

    /** Rebinds the currently attached {@link HomeFragment} summary if the activity is active. */
    public void displaySummary() {
        if (isFinishing() || isDestroyed()) return;
        for (Fragment f : getSupportFragmentManager().getFragments()) {
            if (f instanceof HomeFragment && f.isAdded()) {
                ((HomeFragment) f).bindData();
            }
        }
    }

    /**
     * Sets the active vehicle asynchronously and refreshes attached tab fragments on completion.
     *
     * @param vehicleId the ID of the vehicle to select
     */
    public void selectVehicle(long vehicleId) {
        dashboardController.selectVehicleAsync(vehicleId, () -> {
            if (!isFinishing() && !isDestroyed()) {
                notifyVehicleListChanged();
            }
        });
    }

    /**
     * Switches the main fragment container and bottom navigation highlight to {@code tabIndex},
     * optionally selecting a sub-tab when navigating to {@link RecordsFragment}.
     *
     * @param tabIndex      the target top-level tab constant from {@link Constants}
     * @param recordsSubTab sub-tab index to activate for Records, or a negative value to keep the
     *                      current sub-tab
     */
    public void navigateToTab(int tabIndex, int recordsSubTab) {
        currentTab = tabIndex;
        BottomNavHelper.setup(rootView, currentTab, selected -> navigateToTab(selected, -1));

        String tag = "TAB_" + tabIndex;
        Fragment existing = getSupportFragmentManager().findFragmentByTag(tag);
        Fragment fragment = existing;
        if (fragment == null) {
            if (tabIndex == Constants.TAB_GARAGE) fragment = new GarageFragment();
            else if (tabIndex == Constants.TAB_TRIPS) fragment = new TripsFragment();
            else if (tabIndex == Constants.TAB_RECORDS) fragment = new RecordsFragment();
            else if (tabIndex == Constants.TAB_AI) fragment = new AssistantFragment();
            else fragment = new HomeFragment();
        }

        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment, tag)
                .commitNowAllowingStateLoss();

        if (tabIndex == Constants.TAB_RECORDS && fragment instanceof RecordsFragment) {
            RecordsFragment rf = (RecordsFragment) fragment;
            if (recordsSubTab >= 0) {
                rf.selectSubTab(recordsSubTab);
            } else {
                rf.refreshActiveChild();
            }
        }
    }

    /** Refreshes any currently attached tab fragments when vehicles are added, switched, or archived. */
    public void notifyVehicleListChanged() {
        for (Fragment f : getSupportFragmentManager().getFragments()) {
            if (!f.isAdded()) continue;
            if (f instanceof HomeFragment) {
                ((HomeFragment) f).bindData();
            } else if (f instanceof GarageFragment) {
                ((GarageFragment) f).bindData();
            } else if (f instanceof TripsFragment) {
                ((TripsFragment) f).bindData();
            } else if (f instanceof RecordsFragment) {
                ((RecordsFragment) f).refreshActiveChild();
            } else if (f instanceof AssistantFragment) {
                ((AssistantFragment) f).bindVehicleContext();
            }
        }
    }
}
