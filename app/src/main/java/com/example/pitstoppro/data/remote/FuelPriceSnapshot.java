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

    public FuelPriceSnapshot() {}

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

    public boolean hasValidPriceFor(FuelPriceProductType type) {
        if (type == FuelPriceProductType.PETROL) {
            return !petrolUnsettled && petrolPrice != null && Double.isFinite(petrolPrice) && petrolPrice > 0.0;
        }
        if (type == FuelPriceProductType.DIESEL) {
            return !dieselUnsettled && dieselPrice != null && Double.isFinite(dieselPrice) && dieselPrice > 0.0;
        }
        return false;
    }

    public boolean isUnsettledFor(FuelPriceProductType type) {
        if (type == FuelPriceProductType.PETROL) return petrolUnsettled;
        if (type == FuelPriceProductType.DIESEL) return dieselUnsettled;
        return false;
    }

    public boolean hasAnyValidPrice() {
        return hasValidPriceFor(FuelPriceProductType.PETROL)
                || hasValidPriceFor(FuelPriceProductType.DIESEL);
    }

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

    public String toJson() {
        return GSON.toJson(this);
    }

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
