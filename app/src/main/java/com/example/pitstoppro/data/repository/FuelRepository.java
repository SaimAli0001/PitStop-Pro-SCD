package com.example.pitstoppro.data.repository;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.VisibleForTesting;

import com.example.pitstoppro.control.FuelEconomyCalculator;
import com.example.pitstoppro.control.OdometerRecalculationEngine;
import com.example.pitstoppro.data.dao.FuelDao;
import com.example.pitstoppro.data.dao.MaintenanceDao;
import com.example.pitstoppro.data.dao.PetrolStationDao;
import com.example.pitstoppro.data.dao.ReceiptDao;
import com.example.pitstoppro.data.dao.TripDao;
import com.example.pitstoppro.data.dao.VehicleDao;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.database.PitStopTypeConverters;
import com.example.pitstoppro.data.local.entity.ExpenseEntity;
import com.example.pitstoppro.data.local.entity.FuelRecordEntity;
import com.example.pitstoppro.data.local.entity.FuelRecordWithExpense;
import com.example.pitstoppro.data.local.entity.OdometerAdjustmentEntity;
import com.example.pitstoppro.data.local.entity.PetrolStationEntity;
import com.example.pitstoppro.data.local.entity.ServiceRecordEntity;
import com.example.pitstoppro.data.local.entity.TripEntity;
import com.example.pitstoppro.data.local.entity.VehicleEntity;
import com.example.pitstoppro.data.mapper.EntityMapper;
import com.example.pitstoppro.entity.FuelEconomySummary;
import com.example.pitstoppro.entity.FuelRecord;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Room-backed repository owning fuel records and linked 1:1 ExpenseEntity persistence.
 */
public class FuelRepository {
    private final PitStopDatabase db;
    private final FuelDao fuelDao;
    private final VehicleDao vehicleDao;
    private final TripDao tripDao;
    private final MaintenanceDao maintenanceDao;
    private final ReceiptDao receiptDao;
    private final PetrolStationDao petrolStationDao;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public FuelRepository(PitStopDatabase db) {
        this.db = db;
        this.fuelDao = db.fuelDao();
        this.vehicleDao = db.vehicleDao();
        this.tripDao = db.tripDao();
        this.maintenanceDao = db.maintenanceDao();
        this.receiptDao = db.receiptDao();
        this.petrolStationDao = db.petrolStationDao();
    }

    public List<FuelRecord> getFuelHistorySync(long vehicleId) {
        List<FuelRecordWithExpense> joined = fuelDao.getFuelWithExpenseForVehicleSync(vehicleId);
        List<FuelRecord> records = joined.stream()
                .map(EntityMapper::toDomain)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        FuelEconomyCalculator.recalculateForVehicle(records);
        return records;
    }

    public FuelEconomySummary getFuelEconomySummarySync(long vehicleId) {
        List<FuelRecord> records = getFuelHistorySync(vehicleId);
        return FuelEconomyCalculator.recalculateForVehicle(records);
    }

    public FuelRecord saveFuelEntrySync(long vehicleId, double amountPkr, double pricePerLitre,
                                        double litres, double odometerKm, boolean isFullTank,
                                        String fuelGrade, String stationName, String dateLabel,
                                        Long stationId, Long receiptId, String receiptPath) {
        VehicleEntity veh = vehicleDao.getVehicleByIdIncludingArchivedSync(vehicleId);
        if (veh == null || veh.archived) {
            return null;
        }
        Long validatedStationId = null;
        if (stationId != null && stationId > 0) {
            PetrolStationEntity existingStation = petrolStationDao.getByIdSync(stationId);
            if (existingStation != null) {
                validatedStationId = existingStation.stationId;
            }
        }

        long now = System.currentTimeMillis();
        ExpenseEntity expense = new ExpenseEntity();
        expense.vehicleId = vehicleId;
        expense.expenseType = ExpenseEntity.TYPE_FUEL;
        expense.category = "Fuel";
        expense.amountPkr = BigDecimal.valueOf(amountPkr);
        expense.description = "Fuel • " + stationName;
        expense.dateLabel = dateLabel;
        expense.incurredAt = now;
        expense.receiptId = receiptId;
        expense.receiptUri = receiptPath;

        FuelRecordEntity fuel = new FuelRecordEntity();
        fuel.vehicleId = vehicleId;
        fuel.stationId = validatedStationId;
        fuel.odometerKm = odometerKm;
        fuel.litres = litres;
        fuel.pricePerLitre = BigDecimal.valueOf(pricePerLitre);
        fuel.fullTank = isFullTank;
        fuel.stationName = stationName;
        fuel.fuelGrade = fuelGrade;
        fuel.cycleEconomyKmL = 0.0;

        long expenseId = fuelDao.insertFuelTransaction(expense, fuel);
        if (receiptId != null && receiptId > 0) {
            receiptDao.updateStatus(receiptId, "CONFIRMED");
        }

        if (odometerKm > veh.currentOdometerKm) {
            vehicleDao.updateOdometer(vehicleId, odometerKm, now);
        }

        recalculateAndPersistCyclesSync(vehicleId);

        LocalDateTime ldt = PitStopTypeConverters.toLocalDateTime(now);
        return new FuelRecord(
                expenseId, vehicleId, ldt, BigDecimal.valueOf(amountPkr),
                stationName, dateLabel, odometerKm, litres,
                BigDecimal.valueOf(pricePerLitre), isFullTank, fuelGrade, 0.0);
    }

    public void saveFuelEntryAsync(long vehicleId, double amountPkr, double pricePerLitre,
                                   double litres, double odometerKm, boolean isFullTank,
                                   String fuelGrade, String stationName, String dateLabel,
                                   Long stationId, Long receiptId, String receiptPath,
                                   ResultCallback<FuelRecord> callback) {
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            FuelRecord saved = saveFuelEntrySync(
                    vehicleId, amountPkr, pricePerLitre, litres, odometerKm,
                    isFullTank, fuelGrade, stationName, dateLabel,
                    stationId, receiptId, receiptPath);
            if (callback != null) {
                mainHandler.post(() -> callback.onResult(saved));
            }
        });
    }

    public boolean deleteFuelRecordSync(long fuelRecordId) {
        return deleteFuelRecordInternal(fuelRecordId, null);
    }

    @VisibleForTesting
    public boolean deleteFuelRecordInternal(long fuelRecordId, Runnable postDeleteHookInTransaction) {
        if (fuelRecordId <= 0) return false;
        final boolean[] deletedFlag = {false};
        db.runInTransaction(() -> {
            FuelRecordEntity existing = fuelDao.getFuelByExpenseIdSync(fuelRecordId);
            if (existing == null) {
                deletedFlag[0] = false;
                return;
            }
            long vehicleId = existing.vehicleId;
            double deletedFuelOdometerKm = existing.odometerKm;

            // Delete the authoritative parent FUEL ExpenseEntity (FK ON DELETE CASCADE removes FuelRecordEntity).
            int deletedRows = fuelDao.deleteFuelExpenseById(fuelRecordId);
            if (deletedRows <= 0) {
                deletedFlag[0] = false;
                return;
            }

            if (postDeleteHookInTransaction != null) {
                postDeleteHookInTransaction.run();
            }

            recalculateAndPersistCyclesSync(vehicleId);
            recalculateVehicleOdometerAfterFuelDeleteInTransaction(
                    vehicleId, deletedFuelOdometerKm, System.currentTimeMillis());
            deletedFlag[0] = true;
        });
        return deletedFlag[0];
    }

    private void recalculateVehicleOdometerAfterFuelDeleteInTransaction(
            long vehicleId, double deletedFuelOdometerKm, long nowMs) {
        VehicleEntity veh = vehicleDao.getVehicleByIdIncludingArchivedSync(vehicleId);
        if (veh == null) return;

        // If the deleted fuel entry was below the current odometer, newer events already advanced it;
        // never subtract kilometres or roll back newer progress.
        if (!Double.isFinite(deletedFuelOdometerKm)
                || deletedFuelOdometerKm < veh.currentOdometerKm - 0.001) {
            return;
        }
        if (!Double.isFinite(veh.startingOdometerKm) || veh.startingOdometerKm < 0.0) {
            return;
        }

        List<TripEntity> remainingTrips = tripDao.getAppliedCompletedTripsChronologicalSync(vehicleId);
        List<OdometerAdjustmentEntity> adjustments = vehicleDao.getAdjustmentsForVehicleSync(vehicleId);
        List<FuelRecordWithExpense> remainingFuel = fuelDao.getFuelWithExpenseForVehicleSync(vehicleId);
        List<ServiceRecordEntity> remainingServices = maintenanceDao.getServiceHistoryForVehicleSync(vehicleId);

        List<OdometerEvent> timeline = new ArrayList<>();
        if (remainingTrips != null) {
            for (TripEntity t : remainingTrips) {
                if (t == null || !Double.isFinite(t.distanceKm) || t.distanceKm < 0.0) {
                    return;
                }
                long time = t.endedAt != null ? t.endedAt : t.startedAt;
                timeline.add(new OdometerEvent(time, 0, t.tripId, t.distanceKm, 0.0));
            }
        }
        if (remainingFuel != null) {
            for (FuelRecordWithExpense row : remainingFuel) {
                if (row == null || row.expense == null || row.fuelRecord == null) continue;
                double odo = row.fuelRecord.odometerKm;
                if (!Double.isFinite(odo) || odo < 0.0) continue;
                timeline.add(new OdometerEvent(row.expense.incurredAt, 1, row.expense.expenseId, 0.0, odo));
            }
        }
        if (remainingServices != null) {
            for (ServiceRecordEntity svc : remainingServices) {
                if (svc == null || !Double.isFinite(svc.odometerKm) || svc.odometerKm < 0.0) continue;
                timeline.add(new OdometerEvent(svc.servicedAt, 2, svc.serviceId, 0.0, svc.odometerKm));
            }
        }
        if (adjustments != null) {
            for (OdometerAdjustmentEntity adj : adjustments) {
                if (adj == null || OdometerRecalculationEngine.isTripDistanceCorrectionAdjustment(adj.reason)) {
                    continue;
                }
                if (!Double.isFinite(adj.newOdometerKm) || adj.newOdometerKm < 0.0) {
                    return;
                }
                timeline.add(new OdometerEvent(adj.recordedAt, 3, adj.adjustmentId, 0.0, adj.newOdometerKm));
            }
        }

        Collections.sort(timeline);

        double runningOdo = veh.startingOdometerKm;
        for (OdometerEvent ev : timeline) {
            if (ev.kindOrder == 0) {
                runningOdo += ev.tripDistanceKm;
            } else if (ev.kindOrder == 1 || ev.kindOrder == 2) {
                if (ev.absoluteOdometerKm > runningOdo) {
                    runningOdo = ev.absoluteOdometerKm;
                }
            } else if (ev.kindOrder == 3) {
                runningOdo = ev.absoluteOdometerKm;
            }
        }

        double safeTarget = Math.min(veh.currentOdometerKm, Math.max(0.0, runningOdo));
        if (Double.isFinite(safeTarget) && Math.abs(safeTarget - veh.currentOdometerKm) > 0.001) {
            vehicleDao.updateOdometer(vehicleId, safeTarget, nowMs);
        }
    }

    private static final class OdometerEvent implements Comparable<OdometerEvent> {
        final long timeMs;
        final int kindOrder; // 0=trip, 1=fuel, 2=service, 3=adjustment
        final long rowId;
        final double tripDistanceKm;
        final double absoluteOdometerKm;

        OdometerEvent(long timeMs, int kindOrder, long rowId, double tripDistanceKm, double absoluteOdometerKm) {
            this.timeMs = timeMs;
            this.kindOrder = kindOrder;
            this.rowId = rowId;
            this.tripDistanceKm = tripDistanceKm;
            this.absoluteOdometerKm = absoluteOdometerKm;
        }

        @Override
        public int compareTo(OdometerEvent other) {
            int cmp = Long.compare(this.timeMs, other.timeMs);
            if (cmp != 0) return cmp;
            cmp = Integer.compare(this.kindOrder, other.kindOrder);
            if (cmp != 0) return cmp;
            return Long.compare(this.rowId, other.rowId);
        }
    }

    public FuelEconomySummary recalculateAndPersistCyclesSync(long vehicleId) {
        List<FuelRecordWithExpense> joined = fuelDao.getFuelWithExpenseForVehicleSync(vehicleId);
        List<FuelRecord> domain = joined.stream()
                .map(EntityMapper::toDomain)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        FuelEconomySummary summary = FuelEconomyCalculator.recalculateForVehicle(domain);
        for (FuelRecord r : domain) {
            fuelDao.updateCycleEconomy(r.getExpenseId(), r.getCycleEconomyKmL());
        }
        return summary;
    }

    public void getHistoryAndSummaryAsync(long vehicleId, ResultCallback<FuelHistoryBundle> callback) {
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            List<FuelRecord> history = getFuelHistorySync(vehicleId);
            FuelEconomySummary summary = FuelEconomyCalculator.recalculateForVehicle(history);
            FuelHistoryBundle bundle = new FuelHistoryBundle(history, summary);
            if (callback != null) {
                mainHandler.post(() -> callback.onResult(bundle));
            }
        });
    }

    /** Fuel history rows paired with recalculated full-tank economy metrics for one vehicle. */
    public static class FuelHistoryBundle {
        public final List<FuelRecord> records;
        public final FuelEconomySummary summary;

        public FuelHistoryBundle(List<FuelRecord> records, FuelEconomySummary summary) {
            this.records = records;
            this.summary = summary;
        }
    }
}
