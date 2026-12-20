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

    public static synchronized MockDataProvider getInstance() {
        if (instance == null) {
            instance = new MockDataProvider();
        }
        return instance;
    }

    public void resetAllData() {
        vehicles.clear();
        trips.clear();
        fuelRecords.clear();
        maintenanceItems.clear();
        expenses.clear();
        preferences.reset();
        nextId = 1L;
    }

    public AppPreferencesState getPreferences() {
        return preferences;
    }

    public List<Vehicle> getVehicles() {
        List<Vehicle> activeList = new ArrayList<>();
        for (Vehicle v : vehicles) {
            if (!v.isArchived()) activeList.add(v);
        }
        return activeList;
    }

    public List<Vehicle> getArchivedVehicles() {
        List<Vehicle> archivedList = new ArrayList<>();
        for (Vehicle v : vehicles) {
            if (v.isArchived()) archivedList.add(v);
        }
        return archivedList;
    }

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

    public Vehicle getVehicleById(long id) {
        for (Vehicle v : vehicles) {
            if (!v.isArchived() && v.getVehicleId() == id) return v;
        }
        return null;
    }

    public Vehicle getVehicleByIdIncludingArchived(long id) {
        for (Vehicle v : vehicles) {
            if (v.getVehicleId() == id) return v;
        }
        return null;
    }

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

    public List<Trip> getTripsForVehicle(long vehicleId) {
        List<Trip> list = new ArrayList<>();
        for (Trip t : trips) {
            if (t.getVehicleId() == vehicleId) list.add(t);
        }
        return list;
    }

    public Trip getTripById(long tripId) {
        for (Trip t : trips) {
            if (t.getTripId() == tripId) return t;
        }
        return null;
    }

    public List<FuelRecord> getFuelRecordsForVehicle(long vehicleId) {
        List<FuelRecord> list = new ArrayList<>();
        for (FuelRecord f : fuelRecords) {
            if (f.getVehicleId() == vehicleId) list.add(f);
        }
        return list;
    }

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

    public FuelEconomySummary getFuelEconomySummary(long vehicleId) {
        return FuelEconomyCalculator.recalculateForVehicle(getFuelRecordsForVehicle(vehicleId));
    }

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

    public List<MaintenanceItem> getMaintenanceItemsForVehicle(long vehicleId) {
        List<MaintenanceItem> list = new ArrayList<>();
        for (MaintenanceItem m : maintenanceItems) {
            if (m.getVehicleId() == vehicleId) list.add(m);
        }
        return list;
    }

    public MaintenanceItem getMaintenanceItemById(long itemId) {
        for (MaintenanceItem m : maintenanceItems) {
            if (m.getItemId() == itemId) return m;
        }
        return null;
    }

    public MaintenanceItem getPrimaryDashboardMaintenance(long vehicleId) {
        List<MaintenanceItem> items = getMaintenanceItemsForVehicle(vehicleId);
        return items.isEmpty() ? null : items.get(0);
    }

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

    public List<Expense> getExpensesForVehicle(long vehicleId) {
        List<Expense> list = new ArrayList<>();
        for (Expense e : expenses) {
            if (e.getVehicleId() == vehicleId) list.add(e);
        }
        return list;
    }

    public void addGeneralExpense(long vehicleId, String category, String description,
                                  double amountPkr, String dateLabel) {
        GeneralExpense ge = new GeneralExpense(
                ++nextId, vehicleId, LocalDateTime.now(),
                BigDecimal.valueOf(amountPkr), description, dateLabel, category, null);
        expenses.add(0, ge);
    }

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

    public List<ActivityFeedItem> getVehicleProfileLogs(long vehicleId) {
        return getRecentActivityForVehicle(vehicleId);
    }

    public long allocateId() {
        return ++nextId;
    }
}
