package com.example.pitstoppro.utils;

/**
 * Formats internal persisted tracking source values (e.g. MANUAL_GPS, MANUAL_ENTRY, AUTO_GPS)
 * into clean human-readable labels for Trip History, Trip Details, and Live Tracking screens.
 */
public final class TripSourceFormatter {
    private TripSourceFormatter() {}

    /**
     * Converts a persisted internal trip tracking source string into a user-facing label.
     * Null or blank values default to {@code "Automatic GPS"}; unrecognized values are returned trimmed.
     *
     * @param internalSource persisted source string (e.g. {@code "MANUAL_GPS"} or {@code "AUTO_GPS"})
     * @return formatted human-readable source label
     */
    public static String format(String internalSource) {
        if (internalSource == null || internalSource.trim().isEmpty()) {
            return "Automatic GPS";
        }
        String normalized = internalSource.trim();
        switch (normalized) {
            case "MANUAL_GPS":
            case "GPS Manual":
                return "Manual Start";
            case "MANUAL_ENTRY":
            case "Manual":
                return "Manual Entry";
            case "AUTO_GPS":
            case "GPS Auto":
                return "Automatic GPS";
            case "GPS Est.":
                return "GPS Estimated";
            case "Manually Corrected":
                return "Manually Corrected";
            default:
                return normalized;
        }
    }
}
