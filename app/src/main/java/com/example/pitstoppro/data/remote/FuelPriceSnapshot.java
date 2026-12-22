package com.example.pitstoppro.data.remote;

import androidx.annotation.Nullable;

import com.google.gson.Gson;

/**
 * Serializable snapshot of the latest parsed ek litre v2 response for local caching.
 */
public final class FuelPriceSnapshot {
    private static final Gson GSON = new Gson();

    public String effectiveDate;
    public String dayStatus;
    public long fetchedAtMs;

    @Nullable public Double petrolPrice;
    public String petrolSource;
    public boolean petrolUnsettled;

    @Nullable public Double dieselPrice;
    public String dieselSource;
    public boolean dieselUnsettled;

    /** Creates an empty snapshot for JSON deserialization. */
    public FuelPriceSnapshot() {}

    /**
     * Creates a parsed fuel price snapshot for both petrol and diesel products.
     *
     * @param effectiveDate ISO effective date reported by the API
     * @param dayStatus day-level verification or settlement status
     * @param fetchedAtMs epoch timestamp (ms) when the payload was fetched
     * @param petrolPrice parsed petrol pump price in PKR/L, or {@code null}
     * @param petrolSource petrol source identifier
     * @param petrolUnsettled whether petrol pricing is marked unsettled
     * @param dieselPrice parsed diesel pump price in PKR/L, or {@code null}
     * @param dieselSource diesel source identifier
     * @param dieselUnsettled whether diesel pricing is marked unsettled
     */
    public FuelPriceSnapshot(String effectiveDate,
                             String dayStatus,
                             long fetchedAtMs,
                             @Nullable Double petrolPrice,
                             String petrolSource,
                             boolean petrolUnsettled,
                             @Nullable Double dieselPrice,
                             String dieselSource,
                             boolean dieselUnsettled) {
        this.effectiveDate = effectiveDate;
        this.dayStatus = dayStatus;
        this.fetchedAtMs = fetchedAtMs;
        this.petrolPrice = petrolPrice;
        this.petrolSource = petrolSource;
        this.petrolUnsettled = petrolUnsettled;
        this.dieselPrice = dieselPrice;
        this.dieselSource = dieselSource;
        this.dieselUnsettled = dieselUnsettled;
    }

    /**
     * Returns {@code true} if this snapshot contains a settled, finite, positive price for {@code type}.
     *
     * @param type fuel product type to inspect
     */
    public boolean hasValidPriceFor(FuelPriceProductType type) {
        if (type == FuelPriceProductType.PETROL) {
            return !petrolUnsettled && petrolPrice != null && Double.isFinite(petrolPrice) && petrolPrice > 0.0;
        }
        if (type == FuelPriceProductType.DIESEL) {
            return !dieselUnsettled && dieselPrice != null && Double.isFinite(dieselPrice) && dieselPrice > 0.0;
        }
        return false;
    }

    /**
     * Returns {@code true} if {@code type} is petrol or diesel and is flagged as unsettled.
     *
     * @param type fuel product type to inspect
     */
    public boolean isUnsettledFor(FuelPriceProductType type) {
        if (type == FuelPriceProductType.PETROL) return petrolUnsettled;
        if (type == FuelPriceProductType.DIESEL) return dieselUnsettled;
        return false;
    }

    /** Returns {@code true} if either petrol or diesel has a valid price in this snapshot. */
    public boolean hasAnyValidPrice() {
        return hasValidPriceFor(FuelPriceProductType.PETROL)
                || hasValidPriceFor(FuelPriceProductType.DIESEL);
    }

    /**
     * Converts this snapshot entry for {@code type} into an immutable {@link FuelPriceQuote}.
     *
     * @param type fuel product type to extract
     * @param fromCache whether the quote comes from local cache
     * @param staleCache whether the cached entry is stale or used as a fallback
     * @return corresponding {@link FuelPriceQuote}
     */
    public FuelPriceQuote toQuote(FuelPriceProductType type, boolean fromCache, boolean staleCache) {
        if (type == FuelPriceProductType.UNSUPPORTED) {
            return FuelPriceQuote.unsupported(fetchedAtMs, "");
        }
        Double price = (type == FuelPriceProductType.PETROL) ? petrolPrice : dieselPrice;
        String src = (type == FuelPriceProductType.PETROL) ? petrolSource : dieselSource;
        boolean productUnsettled = isUnsettledFor(type);

        String displaySource = "ek litre";
        if (src != null && !src.trim().isEmpty()) {
            displaySource = "ek litre (" + src.trim().toUpperCase(java.util.Locale.US) + ")";
        }

        if (productUnsettled || price == null || !Double.isFinite(price) || price <= 0.0) {
            return new FuelPriceQuote(
                    type,
                    null,
                    effectiveDate,
                    displaySource,
                    fetchedAtMs,
                    productUnsettled ? "unsettled" : (dayStatus == null ? "unavailable" : dayStatus),
                    productUnsettled,
                    fromCache,
                    staleCache,
                    productUnsettled
                            ? "Published price is currently marked unsettled."
                            : "No valid price returned for " + type.getDisplayLabel() + ".");
        }

        return new FuelPriceQuote(
                type,
                price,
                effectiveDate,
                displaySource,
                fetchedAtMs,
                dayStatus == null || dayStatus.trim().isEmpty() ? "verified" : dayStatus,
                false,
                fromCache,
                staleCache,
                null);
    }

    /** Serializes this snapshot to JSON using Gson. */
    public String toJson() {
        return GSON.toJson(this);
    }

    /**
     * Deserializes a JSON string into a {@link FuelPriceSnapshot}.
     *
     * @param json serialized snapshot JSON
     * @return parsed snapshot, or {@code null} if {@code json} is blank or invalid
     */
    @Nullable
    public static FuelPriceSnapshot fromJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        try {
            return GSON.fromJson(json, FuelPriceSnapshot.class);
        } catch (Exception ignored) {
            return null;
        }
    }
}
