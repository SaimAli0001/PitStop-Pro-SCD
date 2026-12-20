package com.example.pitstoppro.data.remote;

import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/**
 * Immutable fuel price quote returned by a FuelPriceProvider.
 * Never holds a zero or hardcoded fallback when price data is unavailable or unsettled.
 */
public final class FuelPriceQuote {
    private static final DateTimeFormatter DISPLAY_DATE_FMT =
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US);

    public final FuelPriceProductType productType;
    @Nullable
    public final Double pricePerLitrePkr;
    @Nullable
    public final String effectiveDate;
    public final String sourceName;
    public final long fetchedAtMs;
    public final String verificationStatus;
    public final boolean unsettled;
    public final boolean fromCache;
    public final boolean staleCache;
    @Nullable
    public final String errorMessage;

    public FuelPriceQuote(FuelPriceProductType productType,
                          @Nullable Double pricePerLitrePkr,
                          @Nullable String effectiveDate,
                          String sourceName,
                          long fetchedAtMs,
                          String verificationStatus,
                          boolean unsettled,
                          boolean fromCache,
                          boolean staleCache,
                          @Nullable String errorMessage) {
        this.productType = productType != null ? productType : FuelPriceProductType.UNSUPPORTED;
        this.pricePerLitrePkr = pricePerLitrePkr;
        this.effectiveDate = effectiveDate;
        this.sourceName = sourceName == null || sourceName.trim().isEmpty() ? "ek litre" : sourceName.trim();
        this.fetchedAtMs = fetchedAtMs;
        this.verificationStatus = verificationStatus == null ? "" : verificationStatus;
        this.unsettled = unsettled;
        this.fromCache = fromCache;
        this.staleCache = staleCache;
        this.errorMessage = errorMessage;
    }

    public boolean hasValidPrice() {
        return productType.isSupported()
                && !unsettled
                && pricePerLitrePkr != null
                && Double.isFinite(pricePerLitrePkr)
                && pricePerLitrePkr > 0.0;
    }

    public String formatEffectiveDateDisplay() {
        if (effectiveDate == null || effectiveDate.trim().isEmpty()) {
            return "";
        }
        String raw = effectiveDate.trim();
        try {
            return LocalDate.parse(raw).format(DISPLAY_DATE_FMT);
        } catch (DateTimeParseException ex) {
            return raw;
        }
    }

    public static FuelPriceQuote unsupported(long nowMs, String rawFuelType) {
        return new FuelPriceQuote(
                FuelPriceProductType.UNSUPPORTED,
                null,
                null,
                "ek litre",
                nowMs,
                "unsupported",
                false,
                false,
                false,
                rawFuelType == null || rawFuelType.trim().isEmpty()
                        ? "Manual fuel rate entry required."
                        : "Automatic rate not applicable for " + rawFuelType.trim() + ".");
    }

    public static FuelPriceQuote unavailable(FuelPriceProductType type,
                                             long nowMs,
                                             @Nullable String effectiveDate,
                                             boolean unsettled,
                                             String status,
                                             String errorMessage) {
        return new FuelPriceQuote(
                type,
                null,
                effectiveDate,
                "ek litre",
                nowMs,
                status == null ? (unsettled ? "unsettled" : "unavailable") : status,
                unsettled,
                false,
                false,
                errorMessage);
    }
}
