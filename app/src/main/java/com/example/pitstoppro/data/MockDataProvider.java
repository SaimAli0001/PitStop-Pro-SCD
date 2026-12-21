package com.example.pitstoppro.data;

import com.example.pitstoppro.control.FuelEconomyCalculator;
import com.example.pitstoppro.entity.ActivityFeedItem;
import com.example.pitstoppro.entity.Expense;
import com.example.pitstoppro.entity.FuelEconomySummary;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.GeneralExpense;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.entity.ServiceRecord;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.FormatUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Temporary in-memory data store for the frontend-only stage.
 * Starts completely empty on every fresh launch and holds only user-created session data.
 */
public final class MockDataProvider {
    private static MockDataProvider instance;

    private final List<Vehicle> vehicles = new ArrayList<>();
    private final List<Trip> trips = new ArrayList<>();
    private final List<FuelRecord> fuelRecords = new ArrayList<>();
    private final List<MaintenanceItem> maintenanceItems = new ArrayList<>();
    private final List<Expense> expenses = new ArrayList<>();
    private final AppPreferencesState preferences = new AppPreferencesState();

    private long nextId = 1L;

    private MockDataProvider() {
        // Intentionally empty: freshly launched app has zero vehicles and zero sample records.
    }

    /** Returns the lazily initialized singleton {@link MockDataProvider} instance. */
    public static synchronized MockDataProvider getInstance() {
        if (instance == null) {
            instance = new MockDataProvider();
        }
        return instance;
    }

    /** Clears all in-memory records, resets preferences to defaults, and restarts the ID sequence at {@code 1}. */
    public void resetAllData() {
        vehicles.clear();
        trips.clear();
        fuelRecords.clear();
        maintenanceItems.clear();
        expenses.clear();
        preferences.reset();
        nextId = 1L;
    }

    /** Returns the in-memory settings presentation state. */
    public AppPreferencesState getPreferences() {
        return preferences;
    }

    /** Returns a new list containing all non-archived vehicles. */
    public List<Vehicle> getVehicles() {
        List<Vehicle> activeList = new ArrayList<>();
        for (Vehicle v : vehicles) {
            if (!v.isArchived()) activeList.add(v);
        }
        return activeList;
    }

    /** Returns a new list containing all archived vehicles. */
    public List<Vehicle> getArchivedVehicles() {
        List<Vehicle> archivedList = new ArrayList<>();
        for (Vehicle v : vehicles) {
            if (v.isArchived()) archivedList.add(v);
        }
        return archivedList;
    }

    /**
     * Returns the currently active non-archived vehicle, promoting the first non-archived
     * vehicle as active when none is marked active.
     *
     * @return the active vehicle, or {@code null} if no non-archived vehicles exist
     */
    public Vehicle getActiveVehicle() {
        Vehicle fallback = null;
        for (Vehicle v : vehicles) {
            if (v.isArchived()) continue;
            if (v.isActive()) return v;
            if (fallback == null) fallback = v;
        }
        if (fallback != null) {
            fallback.setActive(true);
        }
        return fallback;
    }

    /**
     * Finds a non-archived vehicle by its identifier.
     *
     * @param id vehicle identifier
     * @return matching non-archived vehicle, or {@code null} if not found
     */
    public Vehicle getVehicleById(long id) {
        for (Vehicle v : vehicles) {
            if (!v.isArchived() && v.getVehicleId() == id) return v;
        }
        return null;
    }

    /**
     * Finds a vehicle by its identifier, including archived vehicles.
     *
     * @param id vehicle identifier
     * @return matching vehicle, or {@code null} if not found
     */
    public Vehicle getVehicleByIdIncludingArchived(long id) {
        for (Vehicle v : vehicles) {
            if (v.getVehicleId() == id) return v;
        }
        return null;
    }

    /**
     * Marks the non-archived vehicle matching {@code vehicleId} as active and deactivates all others.
     *
     * @param vehicleId identifier of the vehicle to activate
     */
    public void setActiveVehicle(long vehicleId) {
        for (Vehicle v : vehicles) {
            v.setActive(!v.isArchived() && v.getVehicleId() == vehicleId);
        }
    }

    /**
     * Archives a vehicle out of the active Garage list while retaining its historical
     * trips, fuel records, maintenance schedules, and expenses in memory.
     */
    public boolean archiveVehicle(long vehicleId) {
        Vehicle target = getVehicleById(vehicleId);
        if (target == null) return false;
        boolean wasActive = target.isActive();
        target.setArchived(true);
        target.setActive(false);

        if (wasActive) {
            for (Vehicle candidate : vehicles) {
                if (!candidate.isArchived()) {
                    candidate.setActive(true);
                    break;
                }
            }
        }
        return true;
    }

    /**
     * Creates, activates, and prepends a new vehicle while deactivating existing vehicles.
     *
     * @param make manufacturer name
     * @param model model name
     * @param year model year
     * @param fuelType vehicle fuel type
     * @param regNo registration number, trimmed or defaulted to empty string if {@code null}
     * @param engine engine capacity label, trimmed or defaulted to empty string if {@code null}
     * @param bodyStyle body style description
     * @param odometerKm initial starting and current odometer reading (km)
     * @param photoPath optional local photo path
     * @return the newly created active {@link Vehicle}
     */
    public Vehicle addVehicle(String make, String model, int year, String fuelType,
                              String regNo, String engine, String bodyStyle,
                              double odometerKm, String photoPath) {
        long id = ++nextId;
        for (Vehicle v : vehicles) {
            v.setActive(false);
        }
        Vehicle created = new Vehicle(
                id, make, model, year,
                regNo == null ? "" : regNo.trim(),
                fuelType,
                engine == null ? "" : engine.trim(),
                bodyStyle, odometerKm, odometerKm, photoPath, true);
        vehicles.add(0, created);
        return created;
    }

    /**
     * Returns all trips belonging to the specified vehicle.
     *
     * @param vehicleId vehicle identifier
     * @return list of matching trips
     */
    public List<Trip> getTripsForVehicle(long vehicleId) {
        List<Trip> list = new ArrayList<>();
        for (Trip t : trips) {
            if (t.getVehicleId() == vehicleId) list.add(t);
        }
        return list;
    }

    /**
     * Finds a trip by its identifier.
     *
     * @param tripId trip identifier
     * @return matching trip, or {@code null} if not found
     */
    public Trip getTripById(long tripId) {
        for (Trip t : trips) {
            if (t.getTripId() == tripId) return t;
        }
        return null;
    }

    /**
     * Returns all fuel records belonging to the specified vehicle.
     *
     * @param vehicleId vehicle identifier
     * @return list of matching fuel records
     */
    public List<FuelRecord> getFuelRecordsForVehicle(long vehicleId) {
        List<FuelRecord> list = new ArrayList<>();
        for (FuelRecord f : fuelRecords) {
            if (f.getVehicleId() == vehicleId) list.add(f);
        }
        return list;
    }

    /**
     * Prepends a fuel record (ignoring duplicates by {@code expenseId}), advances the vehicle
     * odometer and maintenance statuses if higher, and recalculates fuel statistics.
     *
     * @param record fuel record to add; ignored if {@code null} or already present
     */
    public void addFuelRecord(FuelRecord record) {
        if (record == null) return;
        for (FuelRecord existing : fuelRecords) {
            if (existing.getExpenseId() == record.getExpenseId()) {
                return;
            }
        }
        fuelRecords.add(0, record);
        expenses.add(0, record);
        Vehicle v = getVehicleByIdIncludingArchived(record.getVehicleId());
        if (v != null && record.getOdometerKm() > v.getCurrentOdometerKm()) {
            v.updateOdometer(record.getOdometerKm());
            refreshMaintenanceStatuses(v);
        }
        recalculateFuelStats(record.getVehicleId());
    }

    /**
     * Removes the fuel record and corresponding expense entry matching {@code expenseId} and
     * recalculates fuel statistics for its vehicle.
     *
     * @param expenseId expense identifier of the fuel record to remove
     * @return {@code true} if a matching record was found and removed
     */
    public boolean removeFuelRecord(long expenseId) {
        FuelRecord removed = null;
        for (int i = 0; i < fuelRecords.size(); i++) {
            if (fuelRecords.get(i).getExpenseId() == expenseId) {
                removed = fuelRecords.remove(i);
                break;
            }
        }
        if (removed == null) return false;
        for (int i = 0; i < expenses.size(); i++) {
            if (expenses.get(i).getExpenseId() == expenseId) {
                expenses.remove(i);
                break;
            }
        }
        recalculateFuelStats(removed.getVehicleId());
        return true;
    }

    /**
     * Replaces an existing fuel record with the same {@code expenseId} and recalculates fuel
     * statistics for its vehicle.
     *
     * @param updated updated fuel record; ignored if {@code null}
     */
    public void updateFuelRecord(FuelRecord updated) {
        if (updated == null) return;
        for (int i = 0; i < fuelRecords.size(); i++) {
            if (fuelRecords.get(i).getExpenseId() == updated.getExpenseId()) {
                fuelRecords.set(i, updated);
                break;
            }
        }
        recalculateFuelStats(updated.getVehicleId());
    }

    /**
     * Calculates the fuel economy summary for the given vehicle from its stored fuel records.
     *
     * @param vehicleId vehicle identifier
     * @return computed {@link FuelEconomySummary}
     */
    public FuelEconomySummary getFuelEconomySummary(long vehicleId) {
        return FuelEconomyCalculator.recalculateForVehicle(getFuelRecordsForVehicle(vehicleId));
    }

    /**
     * Recomputes total fuel volume, spend, average economy, and completed cycle count for the
     * specified vehicle and writes them onto the vehicle object if found.
     *
     * @param vehicleId vehicle identifier
     * @return recomputed {@link FuelEconomySummary}
     */
    public FuelEconomySummary recalculateFuelStats(long vehicleId) {
        List<FuelRecord> vehicleFuel = getFuelRecordsForVehicle(vehicleId);
        FuelEconomySummary summary = FuelEconomyCalculator.recalculateForVehicle(vehicleFuel);
        double totalLitres = 0.0;
        double totalSpend = 0.0;
        for (FuelRecord f : vehicleFuel) {
            totalLitres += f.getLitres();
            if (f.getAmountPKR() != null) {
                totalSpend += f.getAmountPKR().doubleValue();
            }
        }
        Vehicle v = getVehicleByIdIncludingArchived(vehicleId);
        if (v != null) {
            v.setMonthlyFuelLitres(totalLitres);
            v.setMonthlyFuelSpendPkr(totalSpend);
            v.setTotalFuelLitres(totalLitres);
            v.setTotalFuelSpendPkr(totalSpend);
            v.setFuelEconomyKmL(summary.getAverageEconomyKmL());
            v.setFuelCyclesCount(summary.getCompletedCyclesCount());
        }
        return summary;
    }

    /**
     * Returns all maintenance items belonging to the specified vehicle.
     *
     * @param vehicleId vehicle identifier
     * @return list of matching maintenance items
     */
    public List<MaintenanceItem> getMaintenanceItemsForVehicle(long vehicleId) {
        List<MaintenanceItem> list = new ArrayList<>();
        for (MaintenanceItem m : maintenanceItems) {
            if (m.getVehicleId() == vehicleId) list.add(m);
        }
        return list;
    }

    /**
     * Finds a maintenance item by its identifier.
     *
     * @param itemId maintenance item identifier
     * @return matching item, or {@code null} if not found
     */
    public MaintenanceItem getMaintenanceItemById(long itemId) {
        for (MaintenanceItem m : maintenanceItems) {
            if (m.getItemId() == itemId) return m;
        }
        return null;
    }

    /**
     * Returns the first maintenance item configured for the vehicle for dashboard display.
     *
     * @param vehicleId vehicle identifier
     * @return first matching maintenance item, or {@code null} if none exist
     */
    public MaintenanceItem getPrimaryDashboardMaintenance(long vehicleId) {
        List<MaintenanceItem> items = getMaintenanceItemsForVehicle(vehicleId);
        return items.isEmpty() ? null : items.get(0);
    }

    /**
     * Re-evaluates all maintenance items for {@code vehicle} against its current odometer and
     * updates the vehicle's worst-case garage status and summary text.
     *
     * @param vehicle vehicle to refresh; ignored if {@code null}
     */
    public void refreshMaintenanceStatuses(Vehicle vehicle) {
        if (vehicle == null) return;
        List<MaintenanceItem> items = getMaintenanceItemsForVehicle(vehicle.getVehicleId());
        if (items.isEmpty()) {
            vehicle.setGarageStatusType(MaintenanceStatus.NOT_CONFIGURED);
            vehicle.setGarageStatusSummary("No schedule configured");
            return;
        }
        double odo = vehicle.getCurrentOdometerKm();
        MaintenanceStatus worst = MaintenanceStatus.ON_TRACK;
        String summary = "All services up to date";
        for (MaintenanceItem m : items) {
            MaintenanceStatus s = m.updateStatus(odo);
            if (s == MaintenanceStatus.OVERDUE) {
                worst = MaintenanceStatus.OVERDUE;
                summary = m.getComponentName() + " overdue";
            } else if (s == MaintenanceStatus.DUE_SOON && worst != MaintenanceStatus.OVERDUE) {
                worst = MaintenanceStatus.DUE_SOON;
                long rem = Math.round(m.remainingKm(odo));
                summary = m.getComponentName() + " due in " + rem + " km";
            }
        }
        vehicle.setGarageStatusType(worst);
        vehicle.setGarageStatusSummary(summary);
    }

    /**
     * Marks a maintenance item as serviced, prepends a {@link ServiceRecord} to its history
     * (and to expenses when {@code costPkr > 0}), and refreshes the vehicle's maintenance statuses.
     *
     * @param item maintenance item that was serviced; ignored if {@code null}
     * @param odoKm odometer reading at service completion (km)
     * @param workshop workshop name, defaulting to {@code "Workshop"} when blank
     * @param costPkr total service cost in PKR
     * @param notes service notes, defaulting to {@code "Standard Service"} when blank
     * @param dateLabel display label for the service date
     */
    public void logCompletedService(MaintenanceItem item, double odoKm, String workshop,
                                    double costPkr, String notes, String dateLabel) {
        if (item == null) return;
        item.markServiced(odoKm);
        item.setLastServiceDateLabel(dateLabel);
        ServiceRecord sr = new ServiceRecord(
                ++nextId, item.getVehicleId(), LocalDateTime.now(),
                BigDecimal.valueOf(costPkr), item.getComponentName() + " Service",
                dateLabel, item.getItemId(), odoKm, item.getComponentName(),
                notes == null || notes.trim().isEmpty() ? "Standard Service" : notes.trim(),
                workshop == null || workshop.trim().isEmpty() ? "Workshop" : workshop.trim());
        item.getServiceHistory().add(0, sr);
        if (costPkr > 0) {
            expenses.add(0, sr);
        }
        Vehicle v = getVehicleById(item.getVehicleId());
        refreshMaintenanceStatuses(v);
    }

    /**
     * Returns all expenses (fuel, service, and general) belonging to the specified vehicle.
     *
     * @param vehicleId vehicle identifier
     * @return list of matching expenses
     */
    public List<Expense> getExpensesForVehicle(long vehicleId) {
        List<Expense> list = new ArrayList<>();
        for (Expense e : expenses) {
            if (e.getVehicleId() == vehicleId) list.add(e);
        }
        return list;
    }

    /**
     * Creates and prepends a {@link GeneralExpense} entry for the specified vehicle.
     *
     * @param vehicleId vehicle identifier
     * @param category expense category label
     * @param description expense description
     * @param amountPkr expense amount in PKR
     * @param dateLabel display label for the expense date
     */
    public void addGeneralExpense(long vehicleId, String category, String description,
                                  double amountPkr, String dateLabel) {
        GeneralExpense ge = new GeneralExpense(
                ++nextId, vehicleId, LocalDateTime.now(),
                BigDecimal.valueOf(amountPkr), description, dateLabel, category, null);
        expenses.add(0, ge);
    }

    /**
     * Builds a mixed recent activity feed containing up to three trips and additional fuel
     * records up to five total items for the specified vehicle.
     *
     * @param vehicleId vehicle identifier
     * @return list of recent {@link ActivityFeedItem} entries
     */
    public List<ActivityFeedItem> getRecentActivityForVehicle(long vehicleId) {
        List<ActivityFeedItem> items = new ArrayList<>();
        for (Trip t : getTripsForVehicle(vehicleId)) {
            items.add(new ActivityFeedItem(
                    ActivityFeedItem.Type.TRIP,
                    t.getRouteLabel(),
                    t.getDateLabel() + " • " + FormatUtils.formatKmOneDecimal(t.getDistanceKm()) + " • " + t.getDurationLabel(),
                    "",
                    t.getTripId()));
            if (items.size() >= 3) break;
        }
        for (FuelRecord f : getFuelRecordsForVehicle(vehicleId)) {
            String tankTag = f.isFullTank() ? "Full Tank" : "Partial Fill";
            items.add(new ActivityFeedItem(
                    ActivityFeedItem.Type.FUEL,
                    f.getStationName(),
                    f.getDateLabel() + " • " + FormatUtils.formatDecimal2(f.getLitres()) + " L • " + tankTag,
                    FormatUtils.formatPkr(f.getAmountPKR()),
                    f.getExpenseId()));
            if (items.size() >= 5) break;
        }
        return items;
    }

    /**
     * Returns the recent activity items displayed on a vehicle's profile screen.
     *
     * @param vehicleId vehicle identifier
     * @return list of {@link ActivityFeedItem} entries
     */
    public List<ActivityFeedItem> getVehicleProfileLogs(long vehicleId) {
        return getRecentActivityForVehicle(vehicleId);
    }

    /** Increments and returns the next unique in-memory record identifier. */
    public long allocateId() {
        return ++nextId;
    }
}
