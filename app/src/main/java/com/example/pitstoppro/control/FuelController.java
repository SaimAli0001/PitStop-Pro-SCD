package com.example.pitstoppro.control;

import com.example.pitstoppro.utils.MainThreadHelper;

import android.content.Context;

import com.example.pitstoppro.data.MockDataProvider;
import com.example.pitstoppro.data.remote.FuelPriceProductType;
import com.example.pitstoppro.data.remote.FuelPriceProvider;
import com.example.pitstoppro.data.remote.FuelPriceQuote;
import com.example.pitstoppro.data.repository.FuelRepository;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.ResultCallback;
import com.example.pitstoppro.data.repository.SettingsRepository;
import com.example.pitstoppro.entity.FuelEconomySummary;
import com.example.pitstoppro.entity.FuelPriceInfo;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.PendingStationEvent;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.exception.ValidationException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

/** Orchestrates fuel entry calculations, baseline validation, station prompt hydration, fuel price lookup, and fuel history retrieval. */
public class FuelController {
    private final MockDataProvider fallbackRepo = MockDataProvider.getInstance();

    /**
     * Ensures {@link RepositoryProvider} is initialized using the application context.
     *
     * @param context Android context, ignored if {@code null}
     */
    public void ensureInitialized(Context context) {
        if (context != null) {
            RepositoryProvider.init(context.getApplicationContext());
        }
    }

    /**
     * Resolves station prompt fields from navigation arguments and falls back to the persisted
     * {@link PendingStationEvent} when launched from a station prompt notification.
     *
     * @param stationArg        station name argument
     * @param promptPlaceId     provider place identifier argument
     * @param passedVehicleId   vehicle ID argument
     * @param stationDbId       local station database ID argument, if any
     * @param eventId           station event identifier used to match persisted state
     * @param fromStationPrompt whether the screen was launched from a station prompt notification
     * @return resolved {@link StationPromptContext}
     */
    public StationPromptContext resolveStationPromptContext(String stationArg,
                                                            String promptPlaceId,
                                                            long passedVehicleId,
                                                            Long stationDbId,
                                                            String eventId,
                                                            boolean fromStationPrompt) {
        String resolvedStation = stationArg;
        String resolvedPlaceId = promptPlaceId;
        long resolvedVehicleId = passedVehicleId;
        Long resolvedStationDbId = stationDbId;
        if (fromStationPrompt && RepositoryProvider.isInitialized()) {
            PendingStationEvent persisted = RepositoryProvider.get().getSettings().getPendingStationEvent();
            if (persisted != null && persisted.hasValidEvent()) {
                boolean matchesEvent = (eventId != null && !eventId.isEmpty() && eventId.equals(persisted.eventId))
                        || (resolvedPlaceId != null && !resolvedPlaceId.isEmpty() && resolvedPlaceId.equals(persisted.placeId))
                        || (resolvedPlaceId == null || resolvedPlaceId.isEmpty());
                if (matchesEvent) {
                    if (resolvedPlaceId == null || resolvedPlaceId.trim().isEmpty()) {
                        resolvedPlaceId = persisted.placeId;
                    }
                    if (resolvedStation == null || resolvedStation.trim().isEmpty()) {
                        resolvedStation = persisted.stationName;
                    }
                    if (resolvedVehicleId <= 0 && persisted.vehicleId > 0) {
                        resolvedVehicleId = persisted.vehicleId;
                    }
                    if (resolvedStationDbId == null && persisted.stationId != null && persisted.stationId > 0) {
                        resolvedStationDbId = persisted.stationId;
                    }
                }
            }
        }
        return new StationPromptContext(resolvedStation, resolvedPlaceId, resolvedVehicleId, resolvedStationDbId);
    }

    /**
     * Snoozes future petrol-station prompts for the specified place ID using {@link StationDwellDetector#COOLDOWN_MILLIS}.
     *
     * @param placeId provider place identifier to snooze
     */
    public void snoozeStationPrompt(String placeId) {
        if (!RepositoryProvider.isInitialized() || placeId == null || placeId.trim().isEmpty()) {
            return;
        }
        RepositoryProvider.get().getSettings().snoozeStationPrompt(placeId, StationDwellDetector.COOLDOWN_MILLIS);
    }

    /**
     * Snoozes the given station place ID (if non-blank) and clears any persisted pending station event after saving fuel.
     *
     * @param placeId provider place identifier, or {@code null}/blank if none
     */
    public void completeStationPromptAfterSave(String placeId) {
        if (!RepositoryProvider.isInitialized()) return;
        SettingsRepository settings = RepositoryProvider.get().getSettings();
        if (placeId != null && !placeId.trim().isEmpty()) {
            settings.snoozeStationPrompt(placeId, StationDwellDetector.COOLDOWN_MILLIS);
        }
        settings.clearPendingStationEvent();
    }

    /**
     * Returns the attribution URL for the active fuel price provider, defaulting to {@code https://eklitre.pk/data/}.
     *
     * @return attribution URL string
     */
    public String getFuelPriceAttributionUrl() {
        if (RepositoryProvider.isInitialized()) {
            FuelPriceProvider provider = RepositoryProvider.get().getFuelPriceProvider();
            if (provider != null) {
                return provider.getAttributionUrl();
            }
        }
        return "https://eklitre.pk/data/";
    }

    /**
     * Checks whether the given fuel type maps to a supported fuel price product.
     *
     * @param rawFuelType vehicle fuel type label
     * @return {@code true} if live price lookup is supported
     */
    public boolean isSupportedFuelType(String rawFuelType) {
        return FuelPriceProductType.fromFuelType(rawFuelType).isSupported();
    }

    /**
     * Returns the display label of the fuel price product corresponding to the given fuel type.
     *
     * @param rawFuelType vehicle fuel type label
     * @return product display label
     */
    public String getFuelProductDisplayLabel(String rawFuelType) {
        return FuelPriceProductType.fromFuelType(rawFuelType).getDisplayLabel();
    }

    /**
     * Fetches the latest fuel price quote asynchronously for supported fuel types and maps it to {@link FuelPriceInfo}.
     *
     * @param rawFuelType  vehicle fuel type label
     * @param forceRefresh whether to bypass fresh cached prices
     * @param callback     receives the mapped {@link FuelPriceInfo}, an unsupported placeholder, or {@code null}
     */
    public void fetchLatestFuelPriceAsync(String rawFuelType, boolean forceRefresh,
                                          ResultCallback<FuelPriceInfo> callback) {
        FuelPriceProductType productType = FuelPriceProductType.fromFuelType(rawFuelType);
        if (!productType.isSupported()) {
            if (callback != null) callback.onResult(FuelPriceInfo.unsupported(rawFuelType));
            return;
        }
        if (!RepositoryProvider.isInitialized()) {
            if (callback != null) callback.onResult(null);
            return;
        }
        FuelPriceProvider provider = RepositoryProvider.get().getFuelPriceProvider();
        if (provider == null) {
            if (callback != null) callback.onResult(null);
            return;
        }
        provider.fetchLatestPriceAsync(rawFuelType, forceRefresh, quote -> {
            if (callback != null) callback.onResult(toFuelPriceInfo(quote));
        });
    }

    /**
     * Converts a remote {@link FuelPriceQuote} into the UI-facing {@link FuelPriceInfo} model.
     *
     * @param quote remote price quote, or {@code null}
     * @return converted {@link FuelPriceInfo}, or {@code null} if {@code quote} is {@code null}
     */
    public static FuelPriceInfo toFuelPriceInfo(FuelPriceQuote quote) {
        if (quote == null) return null;
        return new FuelPriceInfo(
                quote.productType.isSupported(),
                quote.productType.getDisplayLabel(),
                quote.pricePerLitrePkr != null ? quote.pricePerLitrePkr : 0.0,
                quote.formatEffectiveDateDisplay(),
                quote.sourceName,
                quote.hasValidPrice(),
                quote.staleCache,
                quote.unsettled
        );
    }

    /**
     * Returns the fuel record history for a vehicle synchronously.
     *
     * @param vehicleId identifier of the vehicle
     * @return list of {@link FuelRecord} entries
     */
    public List<FuelRecord> getFuelHistory(long vehicleId) {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getFuel().getFuelHistorySync(vehicleId)
                : fallbackRepo.getFuelRecordsForVehicle(vehicleId);
    }

    /**
     * Returns the fuel economy summary for a vehicle synchronously.
     *
     * @param vehicleId identifier of the vehicle
     * @return computed {@link FuelEconomySummary}
     */
    public FuelEconomySummary getFuelEconomySummary(long vehicleId) {
        return RepositoryProvider.isInitialized()
                ? RepositoryProvider.get().getFuel().getFuelEconomySummarySync(vehicleId)
                : fallbackRepo.getFuelEconomySummary(vehicleId);
    }

    /**
     * Loads the active vehicle, fuel history, and recalculated economy summary asynchronously.
     *
     * @param callback receives the {@link FuelTabBundle}, or may be {@code null}
     */
    public void getFuelHistoryAndSummaryAsync(ResultCallback<FuelTabBundle> callback) {
        if (!RepositoryProvider.isInitialized()) {
            Vehicle active = fallbackRepo.getActiveVehicle();
            List<FuelRecord> records = active == null ? Collections.emptyList()
                    : fallbackRepo.getFuelRecordsForVehicle(active.getVehicleId());
            FuelEconomySummary summary = active == null
                    ? new FuelEconomySummary(0.0, 0, 0.0, 0.0, 0.0, false, -1.0)
                    : fallbackRepo.getFuelEconomySummary(active.getVehicleId());
            if (callback != null) callback.onResult(new FuelTabBundle(active, records, summary));
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            Vehicle active = RepositoryProvider.get().getVehicles().getActiveVehicleSync();
            List<FuelRecord> records = active == null ? Collections.emptyList()
                    : RepositoryProvider.get().getFuel().getFuelHistorySync(active.getVehicleId());
            FuelEconomySummary summary = FuelEconomyCalculator.recalculateForVehicle(records);
            FuelTabBundle bundle = new FuelTabBundle(active, records, summary);
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(bundle));
        });
    }

    /**
     * Calculates fuel volume in litres rounded half-up to two decimal places.
     *
     * @param amountPkr     total amount paid in PKR
     * @param pricePerLitre price per litre in PKR
     * @return calculated litres, or {@code 0.0} if either input is non-finite or non-positive
     */
    public double calculateLitres(double amountPkr, double pricePerLitre) {
        if (!Double.isFinite(amountPkr) || !Double.isFinite(pricePerLitre)
                || amountPkr <= 0 || pricePerLitre <= 0) return 0.0;
        return BigDecimal.valueOf(amountPkr)
                .divide(BigDecimal.valueOf(pricePerLitre), 2, RoundingMode.HALF_UP)
                .doubleValue();
    }

    /**
     * Validates a candidate fuel entry against the vehicle's current fuel-economy summary synchronously.
     *
     * @param vehicleId     identifier of the vehicle
     * @param amountPkr     total amount paid in PKR
     * @param pricePerLitre price per litre in PKR
     * @param odometerKm    odometer reading in km
     * @param isFullTank    whether the fill-up is marked full tank
     * @return validation error message, or {@code null} if valid
     */
    public String validateFuelEntry(long vehicleId, double amountPkr, double pricePerLitre,
                                    double odometerKm, boolean isFullTank) {
        FuelEconomySummary summary = getFuelEconomySummary(vehicleId);
        return validateAgainstSummary(summary, amountPkr, pricePerLitre, odometerKm, isFullTank);
    }

    /**
     * Validates a candidate fuel entry against the vehicle's fuel-economy baseline.
     *
     * <p><strong>Contract:</strong></p>
     * <ul>
     *   <li><strong>Preconditions:</strong> {@code amountPkr} and {@code pricePerLitre} are finite and &gt; 0;
     *       {@code odometerKm} is finite and &ge; 0.</li>
     *   <li><strong>Baseline invariants:</strong> When {@code summary.hasBaselineFullTank()}, {@code odometerKm}
     *       must be &ge; baseline odometer (strictly &gt; for a new full-tank fill).</li>
     *   <li><strong>Postcondition:</strong> Returned litres value is strictly &gt; 0 and equals
     *       {@link #calculateLitres(double, double)}.</li>
     * </ul>
     *
     * @throws ValidationException if any precondition or baseline invariant is violated.
     */
    public double requireValidFuelEntry(FuelEconomySummary summary, double amountPkr,
                                        double pricePerLitre, double odometerKm, boolean isFullTank) {
        if (!Double.isFinite(amountPkr) || amountPkr <= 0
                || !Double.isFinite(pricePerLitre) || pricePerLitre <= 0) {
            throw new ValidationException("amountPkr", "Enter valid amount paid and price per litre");
        }
        double litres = calculateLitres(amountPkr, pricePerLitre);
        if (!Double.isFinite(litres) || litres <= 0) {
            throw new ValidationException("litres", "Calculated fuel volume must be greater than zero");
        }
        if (!Double.isFinite(odometerKm) || odometerKm < 0) {
            throw new ValidationException("odometerKm", "Odometer reading cannot be negative");
        }
        if (summary != null && summary.hasBaselineFullTank()) {
            double baselineOdo = summary.getLastFullTankOdometerKm();
            if (odometerKm < baselineOdo) {
                throw new ValidationException("odometerKm",
                        "Odometer cannot be lower than the previous full-tank baseline ("
                                + Math.round(baselineOdo) + " km)");
            }
            if (isFullTank && odometerKm <= baselineOdo) {
                throw new ValidationException("odometerKm",
                        "Full-tank odometer must be higher than the previous full-tank baseline ("
                                + Math.round(baselineOdo) + " km)");
            }
        }
        return litres;
    }

    /**
     * Validates a candidate fuel entry against the supplied economy summary without throwing.
     *
     * @param summary       vehicle fuel-economy summary baseline, or {@code null}
     * @param amountPkr     total amount paid in PKR
     * @param pricePerLitre price per litre in PKR
     * @param odometerKm    odometer reading in km
     * @param isFullTank    whether the fill-up is marked full tank
     * @return validation error message, or {@code null} if valid
     */
    public String validateAgainstSummary(FuelEconomySummary summary, double amountPkr,
                                         double pricePerLitre, double odometerKm, boolean isFullTank) {
        try {
            requireValidFuelEntry(summary, amountPkr, pricePerLitre, odometerKm, isFullTank);
            return null;
        } catch (ValidationException ex) {
            return ex.getMessage();
        }
    }

    /**
     * Validates and saves a fuel entry synchronously.
     *
     * @param vehicleId     identifier of the vehicle
     * @param amountPkr     total amount paid in PKR
     * @param pricePerLitre price per litre in PKR
     * @param odometerKm    odometer reading in km
     * @param isFullTank    whether the fill-up is marked full tank
     * @param fuelGrade     fuel grade label
     * @param stationName   petrol station name
     * @param dateLabel     formatted display date string
     * @return persisted {@link FuelRecord}, or {@code null} if validation failed
     */
    public FuelRecord saveFuelEntry(long vehicleId, double amountPkr, double pricePerLitre,
                                    double odometerKm, boolean isFullTank,
                                    String fuelGrade, String stationName, String dateLabel) {
        if (validateFuelEntry(vehicleId, amountPkr, pricePerLitre, odometerKm, isFullTank) != null) {
            return null;
        }
        double litres = calculateLitres(amountPkr, pricePerLitre);
        if (RepositoryProvider.isInitialized()) {
            return RepositoryProvider.get().getFuel().saveFuelEntrySync(
                    vehicleId, amountPkr, pricePerLitre, litres, odometerKm,
                    isFullTank, fuelGrade, stationName, dateLabel, null, null, null);
        }
        FuelRecord record = new FuelRecord(
                fallbackRepo.allocateId(), vehicleId, LocalDateTime.now(),
                BigDecimal.valueOf(amountPkr), stationName, dateLabel,
                odometerKm, litres, BigDecimal.valueOf(pricePerLitre),
                isFullTank, fuelGrade, 0.0);
        if (!record.validate()) return null;
        fallbackRepo.addFuelRecord(record);
        return record;
    }

    /**
     * Validates and saves a fuel entry asynchronously without a local station database ID.
     *
     * @param vehicleId     identifier of the vehicle
     * @param amountPkr     total amount paid in PKR
     * @param pricePerLitre price per litre in PKR
     * @param odometerKm    odometer reading in km
     * @param isFullTank    whether the fill-up is marked full tank
     * @param fuelGrade     fuel grade label
     * @param stationName   petrol station name
     * @param dateLabel     formatted display date string
     * @param receiptId     optional linked receipt draft ID
     * @param receiptPath   optional receipt image path or URI
     * @param callback      receives the {@link SaveFuelResult}, or may be {@code null}
     */
    public void validateAndSaveFuelEntryAsync(long vehicleId, double amountPkr, double pricePerLitre,
                                              double odometerKm, boolean isFullTank,
                                              String fuelGrade, String stationName, String dateLabel,
                                              Long receiptId, String receiptPath,
                                              ResultCallback<SaveFuelResult> callback) {
        validateAndSaveFuelEntryAsync(
                vehicleId, amountPkr, pricePerLitre, odometerKm, isFullTank,
                fuelGrade, stationName, dateLabel, null, receiptId, receiptPath, callback);
    }

    /**
     * Validates the target vehicle and fuel inputs, persists the entry asynchronously, and re-evaluates
     * due maintenance alerts on success.
     *
     * @param vehicleId     identifier of the vehicle
     * @param amountPkr     total amount paid in PKR
     * @param pricePerLitre price per litre in PKR
     * @param odometerKm    odometer reading in km
     * @param isFullTank    whether the fill-up is marked full tank
     * @param fuelGrade     fuel grade label
     * @param stationName   petrol station name
     * @param dateLabel     formatted display date string
     * @param stationId     optional local station database ID
     * @param receiptId     optional linked receipt draft ID
     * @param receiptPath   optional receipt image path or URI
     * @param callback      receives the {@link SaveFuelResult}, or may be {@code null}
     */
    public void validateAndSaveFuelEntryAsync(long vehicleId, double amountPkr, double pricePerLitre,
                                              double odometerKm, boolean isFullTank,
                                              String fuelGrade, String stationName, String dateLabel,
                                              Long stationId, Long receiptId, String receiptPath,
                                              ResultCallback<SaveFuelResult> callback) {
        if (!RepositoryProvider.isInitialized()) {
            String err = validateFuelEntry(vehicleId, amountPkr, pricePerLitre, odometerKm, isFullTank);
            if (err != null) {
                if (callback != null) callback.onResult(new SaveFuelResult(null, err));
                return;
            }
            FuelRecord saved = saveFuelEntry(vehicleId, amountPkr, pricePerLitre, odometerKm,
                    isFullTank, fuelGrade, stationName, dateLabel);
            if (callback != null) callback.onResult(new SaveFuelResult(saved, saved == null ? "Invalid fuel record fields" : null));
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            VehicleAssociationPolicy.VehicleResolutionResult vehRes =
                    RepositoryProvider.get().getVehicles().resolveVehicleExplicitlySync(vehicleId);
            if (!vehRes.isValid()) {
                if (callback != null) MainThreadHelper.post(() -> callback.onResult(new SaveFuelResult(null, vehRes.warningMessage)));
                return;
            }
            FuelRepository fuelRepo = RepositoryProvider.get().getFuel();
            FuelEconomySummary summary = fuelRepo.getFuelEconomySummarySync(vehicleId);
            String err = validateAgainstSummary(summary, amountPkr, pricePerLitre, odometerKm, isFullTank);
            if (err != null) {
                if (callback != null) MainThreadHelper.post(() -> callback.onResult(new SaveFuelResult(null, err)));
                return;
            }
            double litres = calculateLitres(amountPkr, pricePerLitre);
            FuelRecord saved = fuelRepo.saveFuelEntrySync(
                    vehicleId, amountPkr, pricePerLitre, litres, odometerKm,
                    isFullTank, fuelGrade, stationName, dateLabel, stationId, receiptId, receiptPath);
            if (saved == null) {
                if (callback != null) MainThreadHelper.post(() -> callback.onResult(new SaveFuelResult(null, "Unable to save fuel record for the selected vehicle")));
                return;
            }
            RepositoryProvider.get().getMaintenance().evaluateDueAlertsSync();
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(new SaveFuelResult(saved, null)));
        });
    }

    /**
     * Deletes a fuel record synchronously by expense ID.
     *
     * @param expenseId identifier of the fuel expense record
     * @return {@code true} if the record was deleted
     */
    public boolean removeFuelRecord(long expenseId) {
        if (RepositoryProvider.isInitialized()) {
            return RepositoryProvider.get().getFuel().deleteFuelRecordSync(expenseId);
        }
        return fallbackRepo.removeFuelRecord(expenseId);
    }

    /**
     * Deletes a fuel record asynchronously and re-evaluates due maintenance alerts if deletion succeeds.
     *
     * @param expenseId identifier of the fuel expense record
     * @param callback  receives {@code true} if deleted, or may be {@code null}
     */
    public void removeFuelRecordAsync(long expenseId, ResultCallback<Boolean> callback) {
        if (!RepositoryProvider.isInitialized()) {
            boolean ok = fallbackRepo.removeFuelRecord(expenseId);
            if (callback != null) callback.onResult(ok);
            return;
        }
        RepositoryProvider.executeAsync(() -> {
            boolean ok = RepositoryProvider.get().getFuel().deleteFuelRecordSync(expenseId);
            if (ok) {
                RepositoryProvider.get().getMaintenance().evaluateDueAlertsSync();
            }
            if (callback != null) MainThreadHelper.post(() -> callback.onResult(ok));
        });
    }

    /**
     * Updates a fuel record in the in-memory {@link MockDataProvider} fallback store.
     *
     * @param record updated fuel record
     */
    public void updateFuelRecord(FuelRecord record) {
        fallbackRepo.updateFuelRecord(record);
    }

    /** Combined fuel tab payload holding active vehicle context, fuel history, and economy summary. */
    public static class FuelTabBundle {
        public final Vehicle activeVehicle;
        public final List<FuelRecord> records;
        public final FuelEconomySummary summary;

        /**
         * Creates a fuel tab bundle.
         *
         * @param activeVehicle active vehicle, or {@code null}
         * @param records       fuel history records for the active vehicle
         * @param summary       recalculated fuel economy summary
         */
        public FuelTabBundle(Vehicle activeVehicle, List<FuelRecord> records, FuelEconomySummary summary) {
            this.activeVehicle = activeVehicle;
            this.records = records;
            this.summary = summary;
        }
    }

    /** Validation and persistence outcome returned when saving a fuel entry. */
    public static class SaveFuelResult {
        public final FuelRecord record;
        public final String errorMessage;

        /**
         * Creates a fuel save outcome.
         *
         * @param record       persisted fuel record on success, or {@code null} on failure
         * @param errorMessage validation or persistence error message, or {@code null} on success
         */
        public SaveFuelResult(FuelRecord record, String errorMessage) {
            this.record = record;
            this.errorMessage = errorMessage;
        }
    }

    /** Prefilled station context forwarded from a confirmed petrol-station prompt notification. */
    public static final class StationPromptContext {
        public final String stationName;
        public final String placeId;
        public final long vehicleId;
        public final Long stationDbId;

        /**
         * Creates a resolved station prompt context.
         *
         * @param stationName station display name
         * @param placeId     provider place identifier
         * @param vehicleId   associated vehicle identifier
         * @param stationDbId local station database identifier, if known
         */
        public StationPromptContext(String stationName, String placeId, long vehicleId, Long stationDbId) {
            this.stationName = stationName;
            this.placeId = placeId;
            this.vehicleId = vehicleId;
            this.stationDbId = stationDbId;
        }
    }
}
