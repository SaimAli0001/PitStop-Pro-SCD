package com.example.pitstoppro;

import com.example.pitstoppro.boundary.DashboardActivity;

/**
 * Launcher entry Activity inheriting the complete five-tab dashboard shell from {@link DashboardActivity}
 * so the application manifest launcher contract remains unchanged while all dashboard logic lives in the SCD Boundary class.
 */
public class MainActivity extends DashboardActivity {
}
