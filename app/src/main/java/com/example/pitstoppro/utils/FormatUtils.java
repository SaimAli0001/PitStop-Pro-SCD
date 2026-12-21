package com.example.pitstoppro.utils;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Consistent number, distance, and PKR currency formatting helpers. */
public final class FormatUtils {
    private static final DecimalFormat INT_FORMAT;
    private static final DecimalFormat DEC1_FORMAT;
    private static final DecimalFormat DEC2_FORMAT;

    static {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        INT_FORMAT = new DecimalFormat("#,##0", symbols);
        DEC1_FORMAT = new DecimalFormat("#,##0.0", symbols);
        DEC2_FORMAT = new DecimalFormat("0.00", symbols);
    }

    private FormatUtils() {}

    /**
     * Formats a distance rounded to the nearest whole kilometre with a {@code " km"} suffix.
     *
     * @param km distance in kilometres
     * @return formatted string such as {@code "1,234 km"}
     */
    public static String formatKmInt(double km) {
        return INT_FORMAT.format(Math.round(km)) + " km";
    }

    /**
     * Formats a numeric value rounded to the nearest integer with grouping separators.
     *
     * @param value numeric value to format
     * @return formatted integer string such as {@code "1,234"}
     */
    public static String formatNumberInt(double value) {
        return INT_FORMAT.format(Math.round(value));
    }

    /**
     * Formats a distance with one decimal place and a {@code " km"} suffix.
     *
     * @param km distance in kilometres
     * @return formatted string such as {@code "12.5 km"}
     */
    public static String formatKmOneDecimal(double km) {
        return DEC1_FORMAT.format(km) + " km";
    }

    /**
     * Formats a PKR amount rounded to the nearest whole rupee.
     *
     * @param amount amount in PKR
     * @return formatted string such as {@code "PKR 5,000"}
     */
    public static String formatPkr(double amount) {
        return "PKR " + INT_FORMAT.format(Math.round(amount));
    }

    /**
     * Formats a {@link BigDecimal} PKR amount rounded to the nearest whole rupee, returning
     * {@code "PKR 0"} when {@code amount} is {@code null}.
     *
     * @param amount amount in PKR, or {@code null}
     * @return formatted string such as {@code "PKR 5,000"}
     */
    public static String formatPkr(BigDecimal amount) {
        if (amount == null) return "PKR 0";
        return "PKR " + INT_FORMAT.format(Math.round(amount.doubleValue()));
    }

    /**
     * Formats a PKR amount compactly using a {@code k} suffix for values {@code >= 1000}, or
     * delegates to {@link #formatPkr(double)} otherwise.
     *
     * @param amount amount in PKR
     * @return compact formatted string such as {@code "PKR 2.5k"}
     */
    public static String formatPkrCompact(double amount) {
        if (amount >= 1000.0) {
            return "PKR " + DEC1_FORMAT.format(amount / 1000.0) + "k";
        }
        return formatPkr(amount);
    }

    /**
     * Formats a numeric value with two decimal places and no grouping separators.
     *
     * @param value numeric value to format
     * @return formatted string such as {@code "12.34"}
     */
    public static String formatDecimal2(double value) {
        return DEC2_FORMAT.format(value);
    }

    /**
     * Formats a numeric value with one decimal place and grouping separators.
     *
     * @param value numeric value to format
     * @return formatted string such as {@code "1,234.5"}
     */
    public static String formatDecimal1(double value) {
        return DEC1_FORMAT.format(value);
    }
}
