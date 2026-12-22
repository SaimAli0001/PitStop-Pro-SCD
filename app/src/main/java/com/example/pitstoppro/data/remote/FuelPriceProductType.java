package com.example.pitstoppro.data.remote;

import java.util.Locale;

/**
 * Supported Pakistan notified liquid fuel product mappings for automatic rate lookup.
 */
public enum FuelPriceProductType {
    PETROL("petrol", "Petrol"),
    DIESEL("diesel", "Diesel"),
    UNSUPPORTED("", "Manual");

    private final String apiKey;
    private final String displayLabel;

    FuelPriceProductType(String apiKey, String displayLabel) {
        this.apiKey = apiKey;
        this.displayLabel = displayLabel;
    }

    /** Returns the JSON product key expected by the ek litre API, or an empty string when unsupported. */
    public String getApiKey() {
        return apiKey;
    }

    /** Returns the user-facing display label for this fuel product mapping. */
    public String getDisplayLabel() {
        return displayLabel;
    }

    /** Returns {@code true} if automatic price lookup is supported ({@link #PETROL} or {@link #DIESEL}). */
    public boolean isSupported() {
        return this == PETROL || this == DIESEL;
    }

    /**
     * Maps application vehicle fuel types or grade labels strictly to supported API products.
     * LPG, CNG, Electric, Hi-Octane, Kerosene, Hybrid, and Other return UNSUPPORTED.
     */
    public static FuelPriceProductType fromFuelType(String rawFuelType) {
        if (rawFuelType == null) {
            return UNSUPPORTED;
        }
        String normalized = rawFuelType.trim().toLowerCase(Locale.US);
        if (normalized.isEmpty()) {
            return UNSUPPORTED;
        }
        if (normalized.contains("lpg")
                || normalized.contains("cng")
                || normalized.contains("electric")
                || normalized.contains("hi-octane")
                || normalized.contains("hi octane")
                || normalized.contains("97 ron")
                || normalized.contains("kerosene")
                || normalized.contains("light diesel")
                || normalized.contains("light_diesel")
                || normalized.contains("hybrid")
                || normalized.equals("other")
                || normalized.contains("other")) {
            return UNSUPPORTED;
        }
        if (normalized.contains("petrol") || normalized.contains("gasoline")) {
            return PETROL;
        }
        if (normalized.contains("diesel") || normalized.equals("hsd") || normalized.contains("hsd")) {
            return DIESEL;
        }
        return UNSUPPORTED;
    }
}
