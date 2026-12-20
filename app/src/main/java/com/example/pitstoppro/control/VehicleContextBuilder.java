package com.example.pitstoppro.control;

import com.example.pitstoppro.data.remote.AiDiagnoseRequestDto;
import com.example.pitstoppro.entity.FuelEconomySummary;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.Vehicle;

import java.util.List;
import java.util.Locale;

/**
 * Pure-Java builder converting active vehicle telemetry into sanitized AI backend context.
 * Strictly excludes registration numbers, owner PII, and GPS location coordinates.
 */
public final class VehicleContextBuilder {
    private VehicleContextBuilder() {}

    public static AiDiagnoseRequestDto.VehicleContextDto build(Vehicle vehicle,
                                                               FuelEconomySummary fuelSummary,
                                                               List<MaintenanceItem> maintenanceItems,
                                                               List<FuelRecord> recentFuelRecords) {
        AiDiagnoseRequestDto.VehicleContextDto dto = new AiDiagnoseRequestDto.VehicleContextDto();
        if (vehicle == null) {
            dto.make = "Generic";
            dto.model = "Vehicle";
            dto.modelYear = 2020;
            dto.fuelType = "Petrol";
            return dto;
        }

        dto.make = nonEmptyOr(vehicle.getMake(), "Vehicle");
        dto.model = nonEmptyOr(vehicle.getModel(), "Model");
        dto.modelYear = clampYear(vehicle.getModelYear());
        dto.fuelType = nonEmptyOr(vehicle.getFuelType(), "Petrol");
        dto.bodyStyle = emptyToNull(vehicle.getBodyStyle(), 60);
        dto.engineCapacity = emptyToNull(vehicle.getEngineCapacity(), 40);
        dto.estimatedOdometerKm = Math.max(0.0, vehicle.getCurrentOdometerKm());

        if (fuelSummary != null) {
            dto.averageFuelEconomyKmL = fuelSummary.getAverageEconomyKmL() > 0
                    ? Math.round(fuelSummary.getAverageEconomyKmL() * 100.0) / 100.0
                    : null;
            dto.fuelCyclesCount = Math.max(0, fuelSummary.getCompletedCyclesCount());
        }

        dto.maintenanceSummary = summarizeMaintenance(maintenanceItems);
        dto.recentFuelSummary = summarizeFuel(recentFuelRecords);
        return dto;
    }

    public static String toCompactSnapshotString(AiDiagnoseRequestDto.VehicleContextDto ctx) {
        if (ctx == null) return "";
        return String.format(Locale.US, "%d %s %s (%s, %.0f km)",
                ctx.modelYear, ctx.make, ctx.model, ctx.fuelType,
                ctx.estimatedOdometerKm != null ? ctx.estimatedOdometerKm : 0.0);
    }

    private static String summarizeMaintenance(List<MaintenanceItem> items) {
        if (items == null || items.isEmpty()) return "No maintenance items configured.";
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(items.size(), 6);
        for (int i = 0; i < limit; i++) {
            MaintenanceItem m = items.get(i);
            if (m == null) continue;
            if (sb.length() > 0) sb.append("; ");
            sb.append(m.getComponentName()).append(": ").append(m.getStatus().name());
            if (m.getIntervalKm() > 0) {
                sb.append(" (due ").append(Math.round(m.getDueAtOdometerKm())).append(" km)");
            }
        }
        String res = sb.toString();
        return res.length() > 580 ? res.substring(0, 580) : res;
    }

    private static String summarizeFuel(List<FuelRecord> records) {
        if (records == null || records.isEmpty()) return "No fuel fill-ups recorded.";
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(records.size(), 3);
        for (int i = 0; i < limit; i++) {
            FuelRecord f = records.get(i);
            if (f == null) continue;
            if (sb.length() > 0) sb.append("; ");
            sb.append(String.format(Locale.US, "%.1fL @ %.0f km (%s)",
                    f.getLitres(), f.getOdometerKm(), f.isFullTank() ? "Full" : "Partial"));
        }
        String res = sb.toString();
        return res.length() > 580 ? res.substring(0, 580) : res;
    }

    private static int clampYear(int year) {
        if (year < 1900 || year > 2100) return 2020;
        return year;
    }

    private static String nonEmptyOr(String val, String fallback) {
        if (val == null || val.trim().isEmpty()) return fallback;
        String trimmed = val.trim();
        return trimmed.length() > 80 ? trimmed.substring(0, 80) : trimmed;
    }

    private static String emptyToNull(String val, int maxLen) {
        if (val == null || val.trim().isEmpty()) return null;
        String trimmed = val.trim();
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }
}
