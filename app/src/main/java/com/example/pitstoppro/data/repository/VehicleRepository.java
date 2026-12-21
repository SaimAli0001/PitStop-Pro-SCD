package com.example.pitstoppro.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.example.pitstoppro.control.FuelEconomyCalculator;
import com.example.pitstoppro.control.VehicleAssociationPolicy;
import com.example.pitstoppro.data.dao.ExpenseDao;
import com.example.pitstoppro.data.dao.FuelDao;
import com.example.pitstoppro.data.dao.MaintenanceDao;
import com.example.pitstoppro.data.dao.ReceiptDao;
import com.example.pitstoppro.data.dao.TripDao;
import com.example.pitstoppro.data.dao.VehicleDao;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.local.entity.FuelRecordWithExpense;
import com.example.pitstoppro.data.local.entity.MaintenanceItemEntity;
import com.example.pitstoppro.data.local.entity.OdometerAdjustmentEntity;
import com.example.pitstoppro.data.local.entity.TripEntity;
import com.example.pitstoppro.data.local.entity.VehicleEntity;
import com.example.pitstoppro.data.local.entity.VehicleRecordCounts;
import com.example.pitstoppro.data.mapper.EntityMapper;
import com.example.pitstoppro.entity.ActivityFeedItem;
import com.example.pitstoppro.entity.FuelEconomySummary;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.entity.ServiceRecord;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.service.TripTrackingService;
import com.example.pitstoppro.utils.FormatUtils;
import com.example.pitstoppro.utils.ImageLoadUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Room-backed repository owning active and archived Vehicle persistence,
 * active vehicle selection in SettingsRepository, permanent internal photos, and derived KPIs.
 */
public class VehicleRepository {
    private final Context appContext;
    private final VehicleDao vehicleDao;
    private final FuelDao fuelDao;
    private final ExpenseDao expenseDao;
    private final MaintenanceDao maintenanceDao;
    private final TripDao tripDao;
    private final ReceiptDao receiptDao;
    private final SettingsRepository settings;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    /**
     * Creates a vehicle repository backed by the given Room database and settings repository.
     *
     * @param context application or activity context; its application context is retained
     * @param db Room database providing vehicle, fuel, expense, maintenance, trip, and receipt DAOs
     * @param settings preferences store tracking the selected vehicle ID
     */
    public VehicleRepository(Context context, PitStopDatabase db, SettingsRepository settings) {
        this.appContext = context.getApplicationContext();
        this.vehicleDao = db.vehicleDao();
        this.fuelDao = db.fuelDao();
        this.expenseDao = db.expenseDao();
        this.maintenanceDao = db.maintenanceDao();
        this.tripDao = db.tripDao();
        this.receiptDao = db.receiptDao();
        this.settings = settings;
    }

    /** Aggregated fuel expenditure and litre totals for a vehicle. */
    public static final class FuelTotals {
        public final double totalLitres;
        public final double totalSpendPkr;
        public final double monthlyLitres;
        public final double monthlySpendPkr;

        /**
         * Creates an immutable fuel totals snapshot.
         *
         * @param totalLitres cumulative fuel litres across all records
         * @param totalSpendPkr cumulative fuel spend in PKR across all records
         * @param monthlyLitres fuel litres for the reference calendar month
         * @param monthlySpendPkr fuel spend in PKR for the reference calendar month
         */
        public FuelTotals(double totalLitres, double totalSpendPkr,
                          double monthlyLitres, double monthlySpendPkr) {
            this.totalLitres = totalLitres;
            this.totalSpendPkr = totalSpendPkr;
            this.monthlyLitres = monthlyLitres;
            this.monthlySpendPkr = monthlySpendPkr;
        }
    }

    /** Computes both all-time and current-calendar-month fuel litres/spend in one pass. */
    public static FuelTotals computeFuelTotals(List<FuelRecord> records, LocalDateTime referenceNow) {
        LocalDateTime ref = referenceNow != null ? referenceNow : LocalDateTime.now();
        int targetYear = ref.getYear();
        int targetMonth = ref.getMonthValue();

        double totalLitres = 0.0;
        double totalSpend = 0.0;
        double monthlyLitres = 0.0;
        double monthlySpend = 0.0;

        if (records != null) {
            for (FuelRecord mapped : records) {
                if (mapped == null) continue;
                double litres = Math.max(0.0, mapped.getLitres());
                double amount = mapped.getAmountPKR() != null ? Math.max(0.0, mapped.getAmountPKR().doubleValue()) : 0.0;
                totalLitres += litres;
                totalSpend += amount;

                LocalDateTime dt = mapped.getDate();
                if (dt != null && dt.getYear() == targetYear && dt.getMonthValue() == targetMonth) {
                    monthlyLitres += litres;
                    monthlySpend += amount;
                }
            }
        }
        return new FuelTotals(totalLitres, totalSpend, monthlyLitres, monthlySpend);
    }

    /** Hydrates derived KPI stats from authoritative Room tables (never stale cached columns). */
    public Vehicle hydrateVehicleSync(VehicleEntity e) {
        if (e == null) return null;
        Vehicle v = EntityMapper.toDomain(e);
        if (v == null) return null;

        v.setTrackedDistanceKm(tripDao.getTotalCompletedDistanceForVehicleSync(e.vehicleId));

        List<FuelRecordWithExpense> joinedFuel = fuelDao.getFuelWithExpenseForVehicleSync(e.vehicleId);
        List<FuelRecord> domainFuel = joinedFuel.stream()
                .map(EntityMapper::toDomain)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        FuelTotals totals = computeFuelTotals(domainFuel, LocalDateTime.now());
        FuelEconomySummary summary = FuelEconomyCalculator.recalculateForVehicle(domainFuel);
        v.setTotalFuelLitres(totals.totalLitres);
        v.setTotalFuelSpendPkr(totals.totalSpendPkr);
        v.setMonthlyFuelLitres(totals.monthlyLitres);
        v.setMonthlyFuelSpendPkr(totals.monthlySpendPkr);
        v.setFuelEconomyKmL(summary.getAverageEconomyKmL());
        v.setFuelCyclesCount(summary.getCompletedCyclesCount());

        refreshMaintenanceBadgeOnDomain(v, e.vehicleId);
        return v;
    }

    private void refreshMaintenanceBadgeOnDomain(Vehicle v, long vehicleId) {
        List<MaintenanceItemEntity> items = maintenanceDao.getItemsForVehicleSync(vehicleId);
        if (items.isEmpty()) {
            v.setGarageStatusType(MaintenanceStatus.NOT_CONFIGURED);
            v.setGarageStatusSummary("No schedule configured");
            return;
        }
        long now = System.currentTimeMillis();
        MaintenanceStatus worst = MaintenanceStatus.ON_TRACK;
        String summary = "All services up to date";
        for (MaintenanceItemEntity me : items) {
            MaintenanceItem m = EntityMapper.toDomain(me);
            MaintenanceStatus st = m.updateStatus(v.getCurrentOdometerKm(), now);
            if (st == MaintenanceStatus.OVERDUE) {
                worst = MaintenanceStatus.OVERDUE;
                summary = m.getComponentName() + " overdue";
            } else if (st == MaintenanceStatus.DUE_SOON && worst != MaintenanceStatus.OVERDUE) {
                worst = MaintenanceStatus.DUE_SOON;
                if (m.getIntervalKm() > 0) {
                    long rem = Math.max(0, Math.round(m.remainingKm(v.getCurrentOdometerKm())));
                    summary = m.getComponentName() + " due in " + rem + " km";
                } else {
                    summary = m.getComponentName() + " due soon";
                }
            }
        }
        v.setGarageStatusType(worst);
        v.setGarageStatusSummary(summary);
    }

    /**
     * Synchronously returns all non-archived garage vehicles hydrated with derived KPIs.
     *
     * @return list of hydrated active-garage {@link Vehicle} domain objects
     */
    public List<Vehicle> getGarageVehiclesSync() {
        List<VehicleEntity> entities = vehicleDao.getActiveGarageVehiclesSync();
        List<Vehicle> result = new ArrayList<>();
        for (VehicleEntity e : entities) {
            result.add(hydrateVehicleSync(e));
        }
        return result;
    }

    /**
     * Synchronously returns all archived vehicles paired with archive timestamps and dependent
     * table record counts.
     *
     * @return list of {@link ArchivedVehicleSummary} entries
     */
    public List<ArchivedVehicleSummary> getArchivedVehiclesSync() {
        List<VehicleEntity> archived = vehicleDao.getArchivedVehiclesSync();
        List<ArchivedVehicleSummary> result = new ArrayList<>();
        for (VehicleEntity e : archived) {
            Vehicle domain = hydrateVehicleSync(e);
            VehicleRecordCounts counts = new VehicleRecordCounts(
                    vehicleDao.countTripsForVehicle(e.vehicleId),
                    vehicleDao.countFuelForVehicle(e.vehicleId),
                    vehicleDao.countMaintenanceForVehicle(e.vehicleId),
                    vehicleDao.countExpensesForVehicle(e.vehicleId),
                    vehicleDao.countServicesForVehicle(e.vehicleId));
            result.add(new ArchivedVehicleSummary(domain, e.archivedAt, counts));
        }
        return result;
    }

    /**
     * Synchronously returns the count of archived vehicles.
     *
     * @return number of archived vehicles
     */
    public int countArchivedVehiclesSync() {
        return vehicleDao.countArchivedVehiclesSync();
    }

    /** Minimal active-vehicle summary without KPI or history hydration for low-latency tracking paths. */
    public static final class LightweightVehicleSummary {
        public final long activeVehicleId;
        public final String activeVehicleName;
        public final int nonArchivedCount;

        /**
         * Creates a lightweight active-vehicle summary.
         *
         * @param activeVehicleId selected active vehicle ID, or {@code -1L} when none exist
         * @param activeVehicleName display name combining make and model
         * @param nonArchivedCount total count of non-archived vehicles in the garage
         */
        public LightweightVehicleSummary(long activeVehicleId, String activeVehicleName, int nonArchivedCount) {
            this.activeVehicleId = activeVehicleId;
            this.activeVehicleName = activeVehicleName == null ? "" : activeVehicleName;
            this.nonArchivedCount = nonArchivedCount;
        }
    }

    /**
     * Resolves active vehicle selection and active-garage count with a single lightweight SQL query
     * (no KPI/fuel/maintenance hydration) for low-latency candidate detection &amp; notifications.
     */
    public LightweightVehicleSummary getLightweightActiveVehicleSummarySync() {
        List<VehicleEntity> entities = vehicleDao.getActiveGarageVehiclesSync();
        if (entities == null || entities.isEmpty()) {
            return new LightweightVehicleSummary(-1L, "", 0);
        }
        long preferredId = settings.getSelectedVehicleId();
        VehicleEntity selected = null;
        if (preferredId > 0) {
            for (VehicleEntity e : entities) {
                if (e.vehicleId == preferredId) {
                    selected = e;
                    break;
                }
            }
        }
        if (selected == null) {
            for (VehicleEntity e : entities) {
                if (e.active) {
                    selected = e;
                    break;
                }
            }
        }
        if (selected == null) {
            selected = entities.get(0);
        }
        String displayName = ((selected.make == null ? "" : selected.make) + " "
                + (selected.model == null ? "" : selected.model)).trim();
        return new LightweightVehicleSummary(selected.vehicleId, displayName, entities.size());
    }

    /**
     * Synchronously counts non-archived vehicles in the garage.
     *
     * @return count of non-archived vehicles
     */
    public int countNonArchivedVehiclesSync() {
        List<VehicleEntity> entities = vehicleDao.getActiveGarageVehiclesSync();
        return entities == null ? 0 : entities.size();
    }

    /**
     * Synchronously resolves and hydrates the active vehicle, preferring the saved selection in
     * {@link SettingsRepository}, then the active DB flag, then the first non-archived vehicle,
     * and keeps persisted selection flags synchronized.
     *
     * @return hydrated active {@link Vehicle}, or {@code null} if the garage is empty
     */
    public Vehicle getActiveVehicleSync() {
        long preferredId = settings.getSelectedVehicleId();
        VehicleEntity active = null;
        if (preferredId > 0) {
            VehicleEntity byPref = vehicleDao.getActiveGarageVehicleByIdSync(preferredId);
            if (byPref != null) {
                if (!byPref.active) {
                    vehicleDao.selectActiveVehicle(byPref.vehicleId, System.currentTimeMillis());
                    byPref.active = true;
                }
                active = byPref;
            }
        }
        if (active == null) {
            active = vehicleDao.getActiveVehicleSync();
        }
        if (active == null) {
            active = vehicleDao.getFirstNonArchivedVehicleSync();
            if (active != null) {
                vehicleDao.selectActiveVehicle(active.vehicleId, System.currentTimeMillis());
                active.active = true;
            }
        }
        if (active != null) {
            settings.setSelectedVehicleId(active.vehicleId);
        } else {
            settings.setSelectedVehicleId(-1L);
        }
        return hydrateVehicleSync(active);
    }

    /**
     * Synchronously fetches and hydrates a non-archived garage vehicle by ID.
     *
     * @param vehicleId target vehicle ID
     * @return hydrated {@link Vehicle}, or {@code null} if missing or archived
     */
    public Vehicle getVehicleByIdSync(long vehicleId) {
        return hydrateVehicleSync(vehicleDao.getActiveGarageVehicleByIdSync(vehicleId));
    }

    /**
     * Resolves a vehicle ID explicitly without silent fallback to another active vehicle.
     * Distinguishes VALID, ARCHIVED, NOT_FOUND, and USER_SELECTION_REQUIRED cleanly.
     */
    public VehicleAssociationPolicy.VehicleResolutionResult resolveVehicleExplicitlySync(long requestedVehicleId) {
        if (requestedVehicleId <= 0) {
            return VehicleAssociationPolicy.VehicleResolutionResult.selectionRequired("Please select a vehicle.");
        }
        VehicleEntity row = vehicleDao.getVehicleByIdIncludingArchivedSync(requestedVehicleId);
        if (row == null) {
            return VehicleAssociationPolicy.VehicleResolutionResult.notFound(requestedVehicleId);
        }
        if (row.archived) {
            String archivedName = ((row.make == null ? "" : row.make) + " "
                    + (row.model == null ? "" : row.model)).trim();
            return VehicleAssociationPolicy.VehicleResolutionResult.archived(requestedVehicleId, archivedName);
        }
        return VehicleAssociationPolicy.VehicleResolutionResult.valid(hydrateVehicleSync(row));
    }

    /**
     * Synchronously loads all vehicles (both active and archived) into a map keyed by ID without
     * KPI hydration.
     *
     * @return map of vehicle ID to domain {@link Vehicle}
     */
    public Map<Long, Vehicle> getAllVehiclesIncludingArchivedMapSync() {
        Map<Long, Vehicle> map = new HashMap<>();
        for (VehicleEntity row : vehicleDao.getAllVehiclesIncludingArchivedSync()) {
            Vehicle domain = EntityMapper.toDomain(row);
            if (domain != null) {
                map.put(domain.getVehicleId(), domain);
            }
        }
        return map;
    }

    /**
     * Synchronously marks {@code vehicleId} as the active vehicle in Room and
     * {@link SettingsRepository}, and notifies {@link TripTrackingService} if monitoring or
     * tracking is active.
     *
     * @param vehicleId vehicle ID to select as active
     */
    public void selectActiveVehicleSync(long vehicleId) {
        vehicleDao.selectActiveVehicle(vehicleId, System.currentTimeMillis());
        settings.setSelectedVehicleId(vehicleId);
        settings.setMonitoringVehicleId(vehicleId);
        if (appContext != null && TripTrackingService.isMonitoringOrTracking()) {
            TripTrackingService.notifySelectedVehicleChanged(appContext, vehicleId);
        }
    }

    /**
     * Synchronously promotes any staged photo to permanent storage, inserts a new active vehicle
     * (clearing prior active flags), updates {@link SettingsRepository}, and returns the hydrated
     * vehicle.
     *
     * @param make vehicle manufacturer name
     * @param model vehicle model name
     * @param year model year
     * @param fuelType fuel type label
     * @param regNo registration plate number (null normalized to empty string)
     * @param engine engine capacity label (null normalized to empty string)
     * @param bodyStyle body style label (defaults to {@code "Sedan"} if blank)
     * @param odometerKm initial odometer reading in kilometres
     * @param stagedPhotoPath optional path to a staged vehicle photo in cache storage
     * @return hydrated newly registered {@link Vehicle}
     */
    public Vehicle registerVehicleSync(String make, String model, int year, String fuelType,
                                       String regNo, String engine, String bodyStyle,
                                       double odometerKm, String stagedPhotoPath) {
        long now = System.currentTimeMillis();
        String permanentPhoto = ImageLoadUtils.promoteVehiclePhotoToPermanent(appContext, stagedPhotoPath);

        VehicleEntity e = new VehicleEntity();
        e.make = make.trim();
        e.model = model.trim();
        e.modelYear = year;
        e.fuelType = fuelType.trim();
        e.registrationNo = regNo == null ? "" : regNo.trim();
        e.engineCapacity = engine == null ? "" : engine.trim();
        e.bodyStyle = bodyStyle == null || bodyStyle.trim().isEmpty() ? "Sedan" : bodyStyle.trim();
        e.startingOdometerKm = odometerKm;
        e.currentOdometerKm = odometerKm;
        e.photoPath = permanentPhoto;
        e.active = true;
        e.archived = false;
        e.archivedAt = null;
        e.createdAt = now;
        e.updatedAt = now;

        vehicleDao.clearAllActiveFlags();
        e.vehicleId = vehicleDao.insertVehicle(e);
        settings.setSelectedVehicleId(e.vehicleId);
        return hydrateVehicleSync(e);
    }

    /**
     * Synchronously updates a non-archived vehicle's metadata, photo (deleting the previous photo
     * file if replaced or cleared), and odometer, recording an odometer adjustment if the reading
     * changed by more than {@code 0.001} km.
     *
     * @param vehicleId target vehicle ID
     * @param make updated manufacturer name
     * @param model updated model name
     * @param year updated model year
     * @param fuelType updated fuel type label
     * @param regNo updated registration number
     * @param engine updated engine capacity label
     * @param bodyStyle updated body style (defaults to {@code "Sedan"} if blank)
     * @param newOdo updated odometer reading (must be finite and {@code >= 0})
     * @param stagedPhotoPath optional replacement photo path; {@code null} removes the photo
     * @return {@code true} if the vehicle existed and was updated
     */
    public boolean updateVehicleSync(long vehicleId, String make, String model, int year, String fuelType,
                                     String regNo, String engine, String bodyStyle,
                                     double newOdo, String stagedPhotoPath) {
        if (!Double.isFinite(newOdo) || newOdo < 0) return false;
        VehicleEntity e = vehicleDao.getActiveGarageVehicleByIdSync(vehicleId);
        if (e == null) return false;
        long now = System.currentTimeMillis();

        String oldPhoto = e.photoPath;
        String newPermanentPhoto = stagedPhotoPath != null
                ? ImageLoadUtils.promoteVehiclePhotoToPermanent(appContext, stagedPhotoPath)
                : null;
        if (oldPhoto != null && !oldPhoto.equals(newPermanentPhoto)) {
            ImageLoadUtils.deleteFileByPath(oldPhoto);
        }

        if (Math.abs(newOdo - e.currentOdometerKm) > 0.001) {
            OdometerAdjustmentEntity adj = new OdometerAdjustmentEntity();
            adj.vehicleId = vehicleId;
            adj.previousOdometerKm = e.currentOdometerKm;
            adj.newOdometerKm = newOdo;
            adj.reason = "Edited in vehicle form";
            adj.recordedAt = now;
            vehicleDao.insertOdometerAdjustment(adj);
        }

        e.make = make.trim();
        e.model = model.trim();
        e.modelYear = year;
        e.fuelType = fuelType.trim();
        e.registrationNo = regNo == null ? "" : regNo.trim();
        e.engineCapacity = engine == null ? "" : engine.trim();
        e.bodyStyle = bodyStyle == null || bodyStyle.trim().isEmpty() ? "Sedan" : bodyStyle.trim();
        e.currentOdometerKm = newOdo;
        e.photoPath = newPermanentPhoto;
        e.updatedAt = now;
        vehicleDao.updateVehicle(e);
        return true;
    }

    /**
     * Synchronously records a manual odometer adjustment and updates a non-archived vehicle's
     * current odometer reading.
     *
     * @param vehicleId target vehicle ID
     * @param newOdometerKm corrected odometer reading (must be finite and {@code >= 0})
     * @param reason adjustment reason (defaults to {@code "Manual correction"} if blank)
     * @return {@code true} if the vehicle existed and the adjustment was persisted
     */
    public boolean correctOdometerSync(long vehicleId, double newOdometerKm, String reason) {
        if (!Double.isFinite(newOdometerKm) || newOdometerKm < 0) return false;
        VehicleEntity e = vehicleDao.getActiveGarageVehicleByIdSync(vehicleId);
        if (e == null) return false;
        long now = System.currentTimeMillis();

        OdometerAdjustmentEntity adj = new OdometerAdjustmentEntity();
        adj.vehicleId = vehicleId;
        adj.previousOdometerKm = e.currentOdometerKm;
        adj.newOdometerKm = newOdometerKm;
        adj.reason = reason == null || reason.trim().isEmpty() ? "Manual correction" : reason.trim();
        adj.recordedAt = now;
        vehicleDao.insertOdometerAdjustment(adj);

        vehicleDao.updateOdometer(vehicleId, newOdometerKm, now);
        return true;
    }

    /** Archives vehicle out of Garage while preserving all child records and photos. */
    public boolean archiveVehicleSync(long vehicleId) {
        VehicleEntity existing = vehicleDao.getActiveGarageVehicleByIdSync(vehicleId);
        if (existing == null) return false;
        long now = System.currentTimeMillis();
        int rows = vehicleDao.archiveVehicleRow(vehicleId, now);
        if (rows <= 0) return false;

        if (existing.active || settings.getSelectedVehicleId() == vehicleId) {
            VehicleEntity replacement = vehicleDao.getFirstNonArchivedVehicleSync();
            if (replacement != null) {
                vehicleDao.selectActiveVehicle(replacement.vehicleId, now);
                settings.setSelectedVehicleId(replacement.vehicleId);
            } else {
                settings.setSelectedVehicleId(-1L);
            }
        }
        return true;
    }

    /** Restores an archived vehicle back to the active Garage. */
    public boolean restoreVehicleSync(long vehicleId) {
        long now = System.currentTimeMillis();
        int rows = vehicleDao.restoreVehicleRow(vehicleId, now);
        if (rows <= 0) return false;
        VehicleEntity active = vehicleDao.getActiveVehicleSync();
        if (active == null) {
            vehicleDao.selectActiveVehicle(vehicleId, now);
            settings.setSelectedVehicleId(vehicleId);
        }
        return true;
    }

    /**
     * Permanently deletes an archived vehicle via FK cascade AND cleans up its local photos/receipts
     * only after the database delete succeeds.
     */
    public boolean permanentlyDeleteArchivedVehicleSync(long vehicleId) {
        VehicleEntity target = vehicleDao.getVehicleByIdIncludingArchivedSync(vehicleId);
        if (target == null || !target.archived) return false;

        Set<String> filesToDelete = new HashSet<>();
        if (target.photoPath != null && !target.photoPath.trim().isEmpty()) {
            filesToDelete.add(target.photoPath);
        }
        List<String> expenseUris = expenseDao.getReceiptUrisForVehicleSync(vehicleId);
        if (expenseUris != null) filesToDelete.addAll(expenseUris);
        List<String> receiptPaths = receiptDao.getReceiptImagePathsForVehicleSync(vehicleId);
        if (receiptPaths != null) filesToDelete.addAll(receiptPaths);

        int deleted = vehicleDao.permanentlyDeleteArchivedVehicle(vehicleId);
        if (deleted > 0) {
            for (String path : filesToDelete) {
                ImageLoadUtils.deleteFileByPath(path);
            }
            return true;
        }
        return false;
    }

    /**
     * Returns whether a persisted tracking source string represents automatic GPS tracking.
     *
     * @param trackingSource persisted tracking source value
     * @return {@code true} for {@code AUTO_GPS} or {@code "GPS Auto"} (case-insensitive)
     */
    public static boolean isAutoGpsTripSource(String trackingSource) {
        if (trackingSource == null) return false;
        String normalized = trackingSource.trim();
        return TripRepository.SOURCE_AUTO_GPS.equalsIgnoreCase(normalized)
                || "GPS Auto".equalsIgnoreCase(normalized);
    }

    /**
     * Synchronously builds a recent activity feed (trips, fuel, and services) for a vehicle using
     * full route labels for trip titles.
     *
     * @param vehicleId target vehicle ID
     * @return combined list of {@link ActivityFeedItem} entries
     */
    public List<ActivityFeedItem> getRecentActivitySync(long vehicleId) {
        return getRecentActivitySync(vehicleId, false);
    }

    /**
     * Synchronously builds a recent activity feed combining trips (up to 3), fuel records
     * (added while total size is below 6), and service records (added while total size is below 8).
     *
     * @param vehicleId target vehicle ID
     * @param forHomeDashboard when {@code true}, labels auto-GPS trips as {@code "GPS tracking"}
     * @return combined list of {@link ActivityFeedItem} entries
     */
    public List<ActivityFeedItem> getRecentActivitySync(long vehicleId, boolean forHomeDashboard) {
        List<ActivityFeedItem> items = new ArrayList<>();
        for (TripEntity te : tripDao.getTripsForVehicleSync(vehicleId)) {
            Trip t = EntityMapper.toDomain(te);
            String title = (forHomeDashboard && isAutoGpsTripSource(te.trackingSource))
                    ? "GPS tracking"
                    : t.getRouteLabel();
            items.add(new ActivityFeedItem(
                    ActivityFeedItem.Type.TRIP,
                    title,
                    t.getDateLabel() + " • " + FormatUtils.formatKmOneDecimal(t.getDistanceKm()) + " • " + t.getDurationLabel(),
                    "",
                    t.getTripId()));
            if (items.size() >= 3) break;
        }
        for (FuelRecordWithExpense joined : fuelDao.getFuelWithExpenseForVehicleSync(vehicleId)) {
            FuelRecord f = EntityMapper.toDomain(joined);
            if (f == null) continue;
            String tankTag = f.isFullTank() ? "Full Tank" : "Partial Fill";
            items.add(new ActivityFeedItem(
                    ActivityFeedItem.Type.FUEL,
                    f.getStationName(),
                    f.getDateLabel() + " • " + FormatUtils.formatDecimal2(f.getLitres()) + " L • " + tankTag,
                    FormatUtils.formatPkr(f.getAmountPKR()),
                    f.getExpenseId()));
            if (items.size() >= 6) break;
        }
        for (com.example.pitstoppro.data.local.entity.ServiceRecordEntity srEntity : maintenanceDao.getServiceHistoryForVehicleSync(vehicleId)) {
            ServiceRecord sr = EntityMapper.toDomain(srEntity);
            if (sr == null) continue;
            items.add(new ActivityFeedItem(
                    ActivityFeedItem.Type.SERVICE,
                    sr.getServiceType() + " Service",
                    sr.getDateLabel() + " • " + FormatUtils.formatKmInt(sr.getOdometerKm()),
                    FormatUtils.formatPkr(sr.getAmountPKR()),
                    sr.getMaintenanceItemId()));
            if (items.size() >= 8) break;
        }
        return items;
    }

    /**
     * Synchronously selects the highest-priority maintenance item for the dashboard, preferring
     * {@link MaintenanceStatus#OVERDUE} over {@link MaintenanceStatus#DUE_SOON} over
     * {@link MaintenanceStatus#ON_TRACK}.
     *
     * @param vehicleId target vehicle ID
     * @return chosen {@link MaintenanceItem}, or {@code null} if none exist
     */
    public MaintenanceItem getPrimaryDashboardMaintenanceSync(long vehicleId) {
        List<MaintenanceItemEntity> items = maintenanceDao.getItemsForVehicleSync(vehicleId);
        if (items.isEmpty()) return null;
        VehicleEntity v = vehicleDao.getVehicleByIdIncludingArchivedSync(vehicleId);
        double odo = v != null ? v.currentOdometerKm : 0.0;
        long now = System.currentTimeMillis();

        MaintenanceItem chosen = null;
        for (MaintenanceItemEntity e : items) {
            MaintenanceItem m = EntityMapper.toDomain(e);
            MaintenanceStatus st = m.updateStatus(odo, now);
            if (chosen == null) {
                chosen = m;
            } else if (st == MaintenanceStatus.OVERDUE && chosen.getStatus() != MaintenanceStatus.OVERDUE) {
                chosen = m;
            } else if (st == MaintenanceStatus.DUE_SOON
                    && chosen.getStatus() == MaintenanceStatus.ON_TRACK) {
                chosen = m;
            }
        }
        return chosen;
    }

    /**
     * Loads the garage vehicles, active vehicle, primary maintenance item, and recent activity
     * feed on {@link PitStopDatabase#DB_EXECUTOR}, delivering the bundle on the main thread.
     *
     * @param callback main-thread callback receiving the {@link DashboardBundle}, or {@code null}
     */
    public void getDashboardBundleAsync(ResultCallback<DashboardBundle> callback) {
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            List<Vehicle> all = getGarageVehiclesSync();
            Vehicle active = getActiveVehicleSync();
            MaintenanceItem nextMaint = active != null ? getPrimaryDashboardMaintenanceSync(active.getVehicleId()) : null;
            List<ActivityFeedItem> feed = active != null ? getRecentActivitySync(active.getVehicleId(), true) : new ArrayList<>();
            DashboardBundle bundle = new DashboardBundle(all, active, nextMaint, feed);
            if (callback != null) {
                mainHandler.post(() -> callback.onResult(bundle));
            }
        });
    }

    /** Combined dashboard payload containing active vehicle KPIs, recent activity, and maintenance highlight. */
    public static class DashboardBundle {
        public final List<Vehicle> allVehicles;
        public final Vehicle activeVehicle;
        public final MaintenanceItem nextMaintenance;
        public final List<ActivityFeedItem> recentActivity;

        /**
         * Creates a dashboard bundle payload.
         *
         * @param allVehicles all non-archived garage vehicles
         * @param activeVehicle currently active vehicle, or {@code null}
         * @param nextMaintenance highlighted maintenance item, or {@code null}
         * @param recentActivity recent activity feed items
         */
        public DashboardBundle(List<Vehicle> allVehicles, Vehicle activeVehicle,
                               MaintenanceItem nextMaintenance, List<ActivityFeedItem> recentActivity) {
            this.allVehicles = allVehicles;
            this.activeVehicle = activeVehicle;
            this.nextMaintenance = nextMaintenance;
            this.recentActivity = recentActivity;
        }
    }

    /** Archived vehicle summary paired with preserved record counts across dependent tables. */
    public static class ArchivedVehicleSummary {
        public final Vehicle vehicle;
        public final Long archivedAtMillis;
        public final VehicleRecordCounts counts;

        /**
         * Creates an archived vehicle summary.
         *
         * @param vehicle hydrated archived vehicle domain object
         * @param archivedAtMillis archive timestamp in epoch milliseconds, or {@code null}
         * @param counts preserved record counts across dependent tables
         */
        public ArchivedVehicleSummary(Vehicle vehicle, Long archivedAtMillis, VehicleRecordCounts counts) {
            this.vehicle = vehicle;
            this.archivedAtMillis = archivedAtMillis;
            this.counts = counts;
        }
    }
}
