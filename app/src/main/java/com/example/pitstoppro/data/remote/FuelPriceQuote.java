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

    /**
     * Creates an immutable fuel price quote, defaulting {@code productType} to
     * {@link FuelPriceProductType#UNSUPPORTED} and blank {@code sourceName} to {@code "ek litre"}.
     *
     * @param productType mapped fuel product category
     * @param pricePerLitrePkr pump price in PKR per litre, or {@code null} when unavailable
     * @param effectiveDate ISO date string indicating when the price took effect, or {@code null}
     * @param sourceName attribution label for the price source
     * @param fetchedAtMs epoch timestamp (ms) when the quote was retrieved or created
     * @param verificationStatus status label such as {@code "verified"}, {@code "unsettled"}, or {@code "unavailable"}
     * @param unsettled whether the published price is flagged as unsettled
     * @param fromCache whether the quote originated from local cache
     * @param staleCache whether the cached quote is past its fresh TTL or used as a fallback
     * @param errorMessage optional explanation when the quote is unavailable or stale
     */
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

    /** Returns {@code true} when the product is supported, settled, and carries a finite positive price. */
    public boolean hasValidPrice() {
        return productType.isSupported()
                && !unsettled
                && pricePerLitrePkr != null
                && Double.isFinite(pricePerLitrePkr)
                && pricePerLitrePkr > 0.0;
    }

    /**
     * Formats {@link #effectiveDate} as {@code d MMM yyyy}, returning the trimmed raw text if it
     * cannot be parsed as an ISO local date or {@code ""} when blank.
     */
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

    /**
     * Creates an unsupported quote for fuel types without automatic lookup coverage.
     *
     * @param nowMs current epoch timestamp (ms)
     * @param rawFuelType original fuel type label entered by the user
     * @return unsupported {@link FuelPriceQuote} with {@code null} price
     */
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

    /**
     * Creates an unavailable or unsettled quote carrying no price value.
     *
     * @param type mapped fuel product type
     * @param nowMs current epoch timestamp (ms)
     * @param effectiveDate last known effective date, or {@code null}
     * @param unsettled whether the rate is unavailable because it is marked unsettled
     * @param status status string; defaults to {@code "unsettled"} or {@code "unavailable"} when {@code null}
     * @param errorMessage human-readable reason for unavailability
     * @return unavailable {@link FuelPriceQuote} with {@code null} price
     */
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
