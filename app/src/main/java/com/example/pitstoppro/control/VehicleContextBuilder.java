package com.example.pitstoppro.control;

import com.example.pitstoppro.data.remote.AiDiagnoseRequestDto;
import com.example.pitstoppro.entity.FuelEconomySummary;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.Vehicle;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Pure-Java builder converting active vehicle telemetry into sanitized AI backend context.
 * Strictly excludes registration numbers, owner PII, and GPS location coordinates.
 */
public final class VehicleContextBuilder {
    private VehicleContextBuilder() {}

    /**
     * Builds a sanitized {@link AiDiagnoseRequestDto.VehicleContextDto} from vehicle specs, fuel economy,
     * maintenance statuses, and up to three recent fuel records without PII, plates, or GPS coordinates.
     *
     * @param vehicle           active vehicle, or {@code null} to populate generic defaults
     * @param fuelSummary       computed fuel economy summary, or {@code null}
     * @param maintenanceItems  configured maintenance items (up to 6 summarized)
     * @param recentFuelRecords recent fuel fill-ups (up to 3 summarized)
     * @return sanitized context DTO for the AI backend
     */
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

    /**
     * Formats a concise single-line summary string of the sanitized vehicle context for session persistence.
     *
     * @param ctx vehicle context DTO, or {@code null}
     * @return formatted snapshot string, or empty string if {@code ctx} is {@code null}
     */
    public static String toCompactSnapshotString(AiDiagnoseRequestDto.VehicleContextDto ctx) {
        if (ctx == null) return "";
        return String.format(Locale.US, "%d %s %s (%s, %.0f km)",
                ctx.modelYear, ctx.make, ctx.model, ctx.fuelType,
                ctx.estimatedOdometerKm != null ? ctx.estimatedOdometerKm : 0.0);
    }

    private static String summarizeMaintenance(List<MaintenanceItem> items) {
        if (items == null || items.isEmpty()) return "No maintenance items configured.";
        String res = items.stream()
                .filter(Objects::nonNull)
                .limit(6)
                .map(m -> m.getComponentName() + ": " + m.getStatus().name()
                        + (m.getIntervalKm() > 0 ? " (due " + Math.round(m.getDueAtOdometerKm()) + " km)" : ""))
                .collect(Collectors.joining("; "));
        return res.length() > 580 ? res.substring(0, 580) : res;
    }

    private static String summarizeFuel(List<FuelRecord> records) {
        if (records == null || records.isEmpty()) return "No fuel fill-ups recorded.";
        String res = records.stream()
                .filter(Objects::nonNull)
                .limit(3)
                .map(f -> String.format(Locale.US, "%.1fL @ %.0f km (%s)",
                        f.getLitres(), f.getOdometerKm(), f.isFullTank() ? "Full" : "Partial"))
                .collect(Collectors.joining("; "));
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
