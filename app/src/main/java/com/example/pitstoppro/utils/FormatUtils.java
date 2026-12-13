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

    public static String formatKmInt(double km) {
        return INT_FORMAT.format(Math.round(km)) + " km";
    }

    public static String formatNumberInt(double value) {
        return INT_FORMAT.format(Math.round(value));
    }

    public static String formatKmOneDecimal(double km) {
        return DEC1_FORMAT.format(km) + " km";
    }

    public static String formatPkr(double amount) {
        return "PKR " + INT_FORMAT.format(Math.round(amount));
    }

    public static String formatPkr(BigDecimal amount) {
        if (amount == null) return "PKR 0";
        return "PKR " + INT_FORMAT.format(Math.round(amount.doubleValue()));
    }

    public static String formatPkrCompact(double amount) {
        if (amount >= 1000.0) {
            return "PKR " + DEC1_FORMAT.format(amount / 1000.0) + "k";
        }
        return formatPkr(amount);
    }

    public static String formatDecimal2(double value) {
        return DEC2_FORMAT.format(value);
    }

    public static String formatDecimal1(double value) {
        return DEC1_FORMAT.format(value);
    }
}
