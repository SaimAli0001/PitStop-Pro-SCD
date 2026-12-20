package com.example.pitstoppro.control;

import com.example.pitstoppro.entity.FuelEconomySummary;
import com.example.pitstoppro.entity.FuelRecord;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Stateless domain calculator implementing full-tank-to-full-tank fuel economy
 * with proper accumulation of intervening partial refuels.
 */
public final class FuelEconomyCalculator {

    private FuelEconomyCalculator() {}

    /**
     * Recomputes cycle economies and overall weighted average for one vehicle's fuel records.
     * Mutates transient calculation fields on each FuelRecord in chronological order.
     */
    public static FuelEconomySummary recalculateForVehicle(List<FuelRecord> records) {
        if (records == null || records.isEmpty()) {
            return new FuelEconomySummary(0.0, 0, 0.0, 0.0, 0.0, false, -1.0);
        }

        // Deduplicate records by expenseId and ignore invalid entries without touching input list order.
        Map<Long, FuelRecord> unique = new LinkedHashMap<>();
        for (FuelRecord record : records) {
            if (record == null) continue;
            if (record.getLitres() <= 0 || record.getOdometerKm() < 0) {
                resetComputedFields(record);
                continue;
            }
            unique.putIfAbsent(record.getExpenseId(), record);
        }

        List<FuelRecord> ordered = new ArrayList<>(unique.values());
        ordered.sort(Comparator
                .comparing((FuelRecord r) -> r.getDate() == null ? LocalDateTime.MIN : r.getDate())
                .thenComparingDouble(FuelRecord::getOdometerKm)
                .thenComparingLong(FuelRecord::getExpenseId));

        boolean hasBaseline = false;
        double baselineOdo = -1.0;
        double pendingPartialLitres = 0.0;
        int completedCycles = 0;
        double totalCompletedDistanceKm = 0.0;
        double totalCompletedLitres = 0.0;

        for (FuelRecord record : ordered) {
            resetComputedFields(record);

            if (!record.isFullTank()) {
                // Pre-baseline partial fills never compute economy or accumulate into cycles.
                if (hasBaseline && record.getOdometerKm() >= baselineOdo) {
                    pendingPartialLitres += record.getLitres();
                }
                continue;
            }

            if (!hasBaseline) {
                hasBaseline = true;
                baselineOdo = record.getOdometerKm();
                pendingPartialLitres = 0.0;
                record.setBaselineFullTank(true);
                continue;
            }

            double distanceKm = record.getOdometerKm() - baselineOdo;
            double cycleLitres = pendingPartialLitres + record.getLitres();
            if (distanceKm > 0 && cycleLitres > 0) {
                double economyKmL = distanceKm / cycleLitres;
                record.setCycleDistanceKm(distanceKm);
                record.setCycleTotalLitres(cycleLitres);
                record.setCycleEconomyKmL(economyKmL);

                totalCompletedDistanceKm += distanceKm;
                totalCompletedLitres += cycleLitres;
                completedCycles++;
                pendingPartialLitres = 0.0;
                baselineOdo = record.getOdometerKm();
            } else if (distanceKm == 0) {
                // Odometer unchanged from baseline; keep waiting for forward distance without crashing.
                pendingPartialLitres += record.getLitres();
            }
        }

        double averageEconomyKmL = (completedCycles > 0 && totalCompletedLitres > 0)
                ? (totalCompletedDistanceKm / totalCompletedLitres)
                : 0.0;

        return new FuelEconomySummary(
                averageEconomyKmL,
                completedCycles,
                totalCompletedDistanceKm,
                totalCompletedLitres,
                pendingPartialLitres,
                hasBaseline,
                baselineOdo);
    }

    private static void resetComputedFields(FuelRecord record) {
        record.setBaselineFullTank(false);
        record.setCycleEconomyKmL(0.0);
        record.setCycleDistanceKm(0.0);
        record.setCycleTotalLitres(0.0);
    }
}
