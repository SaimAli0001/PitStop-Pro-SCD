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

    /**
     * Returns the application {@link Context} retained by this provider.
     *
     * @return application context
     */
    public Context getAppContext() { return appContext; }

    /**
     * Thread-safely initializes the singleton provider, Room database, repositories, and default
     * {@link EklitreFuelPriceProvider} on first call; subsequent calls are no-ops.
     *
     * @param context application or activity context; its application context is retained
     */
    public static void init(Context context) {
        if (instance == null) {
            synchronized (RepositoryProvider.class) {
                if (instance == null) {
                    instance = new RepositoryProvider(context);
                }
            }
        }
    }

    /**
     * Returns whether {@link #init(Context)} has initialized the singleton provider.
     *
     * @return {@code true} if the singleton instance exists
     */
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

    /**
     * Returns the initialized singleton {@link RepositoryProvider}.
     *
     * @return singleton provider instance
     * @throws IllegalStateException if {@link #init(Context)} has not yet been called
     */
    public static RepositoryProvider get() {
        if (instance == null) {
            throw new IllegalStateException("RepositoryProvider.init(context) must be called in PitStopApplication.");
        }
        return instance;
    }

    /**
     * Returns the singleton Room database.
     *
     * @return {@link PitStopDatabase} instance
     */
    public PitStopDatabase getDatabase() { return database; }

    /**
     * Returns the preferences-backed settings repository.
     *
     * @return {@link SettingsRepository} instance
     */
    public SettingsRepository getSettings() { return settingsRepository; }

    /**
     * Returns the vehicle repository.
     *
     * @return {@link VehicleRepository} instance
     */
    public VehicleRepository getVehicles() { return vehicleRepository; }

    /**
     * Returns the fuel record repository.
     *
     * @return {@link FuelRepository} instance
     */
    public FuelRepository getFuel() { return fuelRepository; }

    /**
     * Returns the expense ledger repository.
     *
     * @return {@link ExpenseRepository} instance
     */
    public ExpenseRepository getExpenses() { return expenseRepository; }

    /**
     * Returns the maintenance and reminder repository.
     *
     * @return {@link MaintenanceRepository} instance
     */
    public MaintenanceRepository getMaintenance() { return maintenanceRepository; }

    /**
     * Returns the trip lifecycle and GPS sample repository.
     *
     * @return {@link TripRepository} instance
     */
    public TripRepository getTrips() { return tripRepository; }

    /**
     * Returns the receipt storage repository.
     *
     * @return {@link ReceiptRepository} instance
     */
    public ReceiptRepository getReceipts() { return receiptRepository; }

    /**
     * Returns the diagnostic session repository.
     *
     * @return {@link DiagnosticRepository} instance
     */
    public DiagnosticRepository getDiagnostics() { return diagnosticRepository; }

    /**
     * Returns the repository handling full data wipes, backups, and CSV exports.
     *
     * @return {@link AppDataRepository} instance
     */
    public AppDataRepository getAppData() { return appDataRepository; }

    /**
     * Submits a non-null task to {@link PitStopDatabase#DB_EXECUTOR}.
     *
     * @param task background task to execute; ignored if {@code null}
     */
    public static void executeAsync(Runnable task) {
        if (task != null) {
            PitStopDatabase.DB_EXECUTOR.execute(task);
        }
    }

    /**
     * Returns the currently configured {@link FuelPriceProvider}.
     *
     * @return active fuel price provider
     */
    public FuelPriceProvider getFuelPriceProvider() {
        return fuelPriceProvider;
    }

    /**
     * Replaces the active {@link FuelPriceProvider} for testing, or restores the default
     * {@link EklitreFuelPriceProvider} when {@code provider} is {@code null}.
     *
     * @param provider test provider instance, or {@code null} to restore the default
     */
    @VisibleForTesting
    public void setFuelPriceProviderForTesting(FuelPriceProvider provider) {
        this.fuelPriceProvider = provider != null ? provider : new EklitreFuelPriceProvider(appContext);
    }
}
