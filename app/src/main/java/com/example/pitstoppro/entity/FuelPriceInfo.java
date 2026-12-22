package com.example.pitstoppro.entity;

/**
 * Domain value object encapsulating notified Pakistan fuel price lookup state
 * for the Fuel Boundary layer without exposing remote API DTOs or provider enums.
 */
public class FuelPriceInfo {
    public final boolean supported;
    public final String productDisplayLabel;
    public final double pricePerLitrePkr;
    public final String effectiveDateDisplay;
    public final String sourceName;
    public final boolean validPrice;
    public final boolean staleCache;
    public final boolean unsettled;

    /**
     * Creates a domain value object describing the current notified fuel price lookup state.
     *
     * @param supported whether automatic lookup supports the vehicle's fuel type
     * @param productDisplayLabel user-facing fuel product label; {@code null} defaults to {@code ""}
     * @param pricePerLitrePkr pump price in PKR per litre
     * @param effectiveDateDisplay formatted effective date text; {@code null} defaults to {@code ""}
     * @param sourceName attribution label; {@code null} defaults to {@code ""}
     * @param validPrice whether {@code pricePerLitrePkr} represents a usable current rate
     * @param staleCache whether the rate came from expired/fallback cache
     * @param unsettled whether the latest published rate is marked unsettled
     */
    public FuelPriceInfo(boolean supported,
                         String productDisplayLabel,
                         double pricePerLitrePkr,
                         String effectiveDateDisplay,
                         String sourceName,
                         boolean validPrice,
                         boolean staleCache,
                         boolean unsettled) {
        this.supported = supported;
        this.productDisplayLabel = productDisplayLabel != null ? productDisplayLabel : "";
        this.pricePerLitrePkr = pricePerLitrePkr;
        this.effectiveDateDisplay = effectiveDateDisplay != null ? effectiveDateDisplay : "";
        this.sourceName = sourceName != null ? sourceName : "";
        this.validPrice = validPrice;
        this.staleCache = staleCache;
        this.unsettled = unsettled;
    }

    /**
     * Creates an unsupported {@link FuelPriceInfo} placeholder for manual fuel rate entry.
     *
     * @param rawFuelType original fuel type label; defaults to {@code "Other"} when blank
     * @return unsupported price info with zero price
     */
    public static FuelPriceInfo unsupported(String rawFuelType) {
        String label = rawFuelType == null || rawFuelType.trim().isEmpty() ? "Other" : rawFuelType.trim();
        return new FuelPriceInfo(false, label, 0.0, "", "", false, false, false);
    }

    /** Returns {@code true} when the fuel type is supported and carries a valid positive price. */
    public boolean hasValidPrice() {
        return supported && validPrice && pricePerLitrePkr > 0.0;
    }
}
