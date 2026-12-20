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

    public static FuelPriceInfo unsupported(String rawFuelType) {
        String label = rawFuelType == null || rawFuelType.trim().isEmpty() ? "Other" : rawFuelType.trim();
        return new FuelPriceInfo(false, label, 0.0, "", "", false, false, false);
    }

    public boolean hasValidPrice() {
        return supported && validPrice && pricePerLitrePkr > 0.0;
    }
}
