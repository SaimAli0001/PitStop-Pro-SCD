package com.example.pitstoppro.data.repository;

import android.content.Context;

import androidx.annotation.VisibleForTesting;

import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.remote.EklitreFuelPriceProvider;
import com.example.pitstoppro.data.remote.FuelPriceProvider;

/**
 * Central application service locator owning the singleton Room database and 8 repositories.
 * Safe in pure-JVM tests (`isInitialized()` returns false when Android Application has not booted).
 */
public final class RepositoryProvider {
    private static volatile RepositoryProvider instance;

    private final Context appContext;
    private final PitStopDatabase database;
    private final SettingsRepository settingsRepository;
    private final VehicleRepository vehicleRepository;
    private final FuelRepository fuelRepository;
    private final ExpenseRepository expenseRepository;
    private final MaintenanceRepository maintenanceRepository;
    private final TripRepository tripRepository;
    private final ReceiptRepository receiptRepository;
    private final DiagnosticRepository diagnosticRepository;
    private final AppDataRepository appDataRepository;
    private volatile FuelPriceProvider fuelPriceProvider;

    private RepositoryProvider(Context context) {
        Context appCtx = context.getApplicationContext();
        this.appContext = appCtx;
        this.database = PitStopDatabase.getInstance(appCtx);
        this.settingsRepository = new SettingsRepository(appCtx);
        this.maintenanceRepository = new MaintenanceRepository(appCtx, database);
        this.vehicleRepository = new VehicleRepository(appCtx, database, settingsRepository);
        this.fuelRepository = new FuelRepository(database);
        this.expenseRepository = new ExpenseRepository(database);
        this.tripRepository = new TripRepository(database, maintenanceRepository);
        this.receiptRepository = new ReceiptRepository(appCtx, database);
        this.diagnosticRepository = new DiagnosticRepository(database);
        this.appDataRepository = new AppDataRepository(
                appCtx, database, settingsRepository,
                vehicleRepository, fuelRepository, expenseRepository);
        this.fuelPriceProvider = new EklitreFuelPriceProvider(appCtx);
    }

    public Context getAppContext() { return appContext; }

    public static void init(Context context) {
        if (instance == null) {
            synchronized (RepositoryProvider.class) {
                if (instance == null) {
                    instance = new RepositoryProvider(context);
                }
            }
        }
    }

    public static boolean isInitialized() {
        return instance != null;
    }

    /** Resets singleton repository/database wiring for isolated Robolectric test cases. */
    public static void resetForTesting() {
        synchronized (RepositoryProvider.class) {
            instance = null;
        }
        PitStopDatabase.resetInstanceForTesting();
    }

    public static RepositoryProvider get() {
        if (instance == null) {
            throw new IllegalStateException("RepositoryProvider.init(context) must be called in PitStopApplication.");
        }
        return instance;
    }

    public PitStopDatabase getDatabase() { return database; }
    public SettingsRepository getSettings() { return settingsRepository; }
    public VehicleRepository getVehicles() { return vehicleRepository; }
    public FuelRepository getFuel() { return fuelRepository; }
    public ExpenseRepository getExpenses() { return expenseRepository; }
    public MaintenanceRepository getMaintenance() { return maintenanceRepository; }
    public TripRepository getTrips() { return tripRepository; }
    public ReceiptRepository getReceipts() { return receiptRepository; }
    public DiagnosticRepository getDiagnostics() { return diagnosticRepository; }
    public AppDataRepository getAppData() { return appDataRepository; }

    public static void executeAsync(Runnable task) {
        if (task != null) {
            PitStopDatabase.DB_EXECUTOR.execute(task);
        }
    }

    public FuelPriceProvider getFuelPriceProvider() {
        return fuelPriceProvider;
    }

    @VisibleForTesting
    public void setFuelPriceProviderForTesting(FuelPriceProvider provider) {
        this.fuelPriceProvider = provider != null ? provider : new EklitreFuelPriceProvider(appContext);
    }
}
