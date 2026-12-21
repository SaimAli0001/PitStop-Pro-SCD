package com.example.pitstoppro.control;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java heuristic parser extracting fuel &amp; workshop receipt fields from raw ML Kit OCR text.
 * Never fabricates missing fields and computes a conservative matched-field confidence score.
 */
public final class ReceiptTextParser {
    private static final String[] KNOWN_BRANDS = {
            "Pakistan State Oil", "Total Parco", "TotalEnergies", "Attock Petroleum",
            "PSO", "Shell", "Total", "Attock", "Hascol", "Caltex", "Byco", "GO Pump",
            "Honda", "Toyota", "Suzuki", "Workshop", "Motors", "Autocare"
    };

    private static final Pattern DATE_PATTERN = Pattern.compile(
            "\\b(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}|\\d{4}[/-]\\d{1,2}[/-]\\d{1,2}|\\d{1,2}\\s+[A-Za-z]{3,9}\\s+\\d{2,4})\\b"
    );

    private static final Pattern TOTAL_LABEL_PATTERN = Pattern.compile(
            "(?i)(?:grand\\s*total|net\\s*amount|total\\s*amount|amount\\s*paid|total|amount|net|payable)\\s*[:\\-]?\\s*(?:rs\\.?|pkr)?\\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)"
    );

    private static final Pattern CURRENCY_PATTERN = Pattern.compile(
            "(?i)(?:rs\\.?|pkr)\\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)"
    );

    private static final Pattern PRICE_PATTERN = Pattern.compile(
            "(?i)(?:rate|unit\\s*price|price\\s*/?\\s*l(?:tr|itre)?|rs\\s*/\\s*l|@)\\s*[:\\-]?\\s*(?:rs\\.?|pkr)?\\s*([0-9]+(?:\\.[0-9]{1,2})?)"
    );

    private static final Pattern LITRES_LABEL_PATTERN = Pattern.compile(
            "(?i)(?:qty|volume|vol|lit(?:re|er)s?|ltrs?)\\s*[:\\-]?\\s*([0-9]+(?:\\.[0-9]{1,3})?)"
    );

    private static final Pattern LITRES_SUFFIX_PATTERN = Pattern.compile(
            "(?i)\\b([0-9]+(?:\\.[0-9]{1,3})?)\\s*(?:lit(?:re|er)s?|ltrs?|L)\\b"
    );

    /** Immutable OCR parsing result containing extracted receipt strings and a normalized confidence score. */
    public static final class ParsedReceipt {
        public final String merchantName;
        public final String totalAmountPkr;
        public final String pricePerLitrePkr;
        public final String litres;
        public final String detectedDateText;
        public final float confidenceScore;
        public final int matchedFieldCount;

        /**
         * Creates a parsed receipt result.
         *
         * @param merchantName      extracted merchant or station name, or empty string
         * @param totalAmountPkr    extracted total amount string in PKR, or empty string
         * @param pricePerLitrePkr  extracted unit price string in PKR/L, or empty string
         * @param litres            extracted volume string in litres, or empty string
         * @param detectedDateText  extracted date string, or empty string
         * @param confidenceScore   fraction of the five fields matched ({@code 0.0f} to {@code 1.0f})
         * @param matchedFieldCount count of non-empty extracted fields (0 to 5)
         */
        public ParsedReceipt(String merchantName, String totalAmountPkr, String pricePerLitrePkr,
                             String litres, String detectedDateText, float confidenceScore,
                             int matchedFieldCount) {
            this.merchantName = merchantName;
            this.totalAmountPkr = totalAmountPkr;
            this.pricePerLitrePkr = pricePerLitrePkr;
            this.litres = litres;
            this.detectedDateText = detectedDateText;
            this.confidenceScore = confidenceScore;
            this.matchedFieldCount = matchedFieldCount;
        }
    }

    private ReceiptTextParser() {}

    /**
     * Parses raw ML Kit OCR text into structured fuel/workshop receipt fields using conservative regex heuristics.
     *
     * @param rawText raw recognized receipt text
     * @return {@link ParsedReceipt} with extracted fields and confidence score (all empty if input is blank)
     */
    public static ParsedReceipt parse(String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) {
            return new ParsedReceipt("", "", "", "", "", 0.0f, 0);
        }

        String[] lines = rawText.split("\\r?\\n");
        String merchant = extractMerchant(lines, rawText);
        String total = extractTotalAmount(lines, rawText);
        String price = extractPricePerLitre(lines);
        String litres = extractLitres(lines);
        String dateText = extractDate(rawText);

        int matched = 0;
        if (!merchant.isEmpty()) matched++;
        if (!total.isEmpty()) matched++;
        if (!price.isEmpty()) matched++;
        if (!litres.isEmpty()) matched++;
        if (!dateText.isEmpty()) matched++;

        float confidence = Math.min(1.0f, matched / 5.0f);
        return new ParsedReceipt(merchant, total, price, litres, dateText, confidence, matched);
    }

    private static String extractMerchant(String[] lines, String fullText) {
        String lowerFull = fullText.toLowerCase(Locale.US);
        for (String brand : KNOWN_BRANDS) {
            if (lowerFull.contains(brand.toLowerCase(Locale.US))) {
                for (String line : lines) {
                    if (line.toLowerCase(Locale.US).contains(brand.toLowerCase(Locale.US))) {
                        String cleaned = line.trim();
                        if (cleaned.length() <= 48) return cleaned;
                        return brand;
                    }
                }
                return brand;
            }
        }
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.length() < 3 || trimmed.length() > 42) continue;
            String low = trimmed.toLowerCase(Locale.US);
            if (low.contains("invoice") || low.contains("receipt") || low.startsWith("date")
                    || low.startsWith("time") || low.startsWith("tel")) {
                continue;
            }
            if (trimmed.matches(".*[A-Za-z]{3,}.*") && !trimmed.matches("^[0-9\\s/:.\\-]+$")) {
                return trimmed;
            }
        }
        return "";
    }

    private static String extractTotalAmount(String[] lines, String fullText) {
        double bestLabelled = -1.0;
        for (String line : lines) {
            Matcher m = TOTAL_LABEL_PATTERN.matcher(line);
            while (m.find()) {
                double val = parseSanitized(m.group(1));
                if (val > 10.0 && val <= 500_000.0) {
                    bestLabelled = Math.max(bestLabelled, val);
                }
            }
        }
        if (bestLabelled > 0) {
            return formatAmount(bestLabelled);
        }

        double bestCurrency = -1.0;
        Matcher cm = CURRENCY_PATTERN.matcher(fullText);
        while (cm.find()) {
            double val = parseSanitized(cm.group(1));
            if (val > 10.0 && val <= 500_000.0) {
                bestCurrency = Math.max(bestCurrency, val);
            }
        }
        return bestCurrency > 0 ? formatAmount(bestCurrency) : "";
    }

    private static String extractPricePerLitre(String[] lines) {
        for (String line : lines) {
            Matcher m = PRICE_PATTERN.matcher(line);
            if (m.find()) {
                double val = parseSanitized(m.group(1));
                if (val >= 40.0 && val <= 1000.0) {
                    return formatAmount(val);
                }
            }
        }
        return "";
    }

    private static String extractLitres(String[] lines) {
        for (String line : lines) {
            Matcher m1 = LITRES_LABEL_PATTERN.matcher(line);
            if (m1.find()) {
                double val = parseSanitized(m1.group(1));
                if (val > 0.1 && val <= 500.0) {
                    return String.format(Locale.US, "%.2f", val);
                }
            }
            Matcher m2 = LITRES_SUFFIX_PATTERN.matcher(line);
            if (m2.find()) {
                double val = parseSanitized(m2.group(1));
                if (val > 0.1 && val <= 500.0) {
                    return String.format(Locale.US, "%.2f", val);
                }
            }
        }
        return "";
    }

    private static String extractDate(String fullText) {
        Matcher m = DATE_PATTERN.matcher(fullText);
        if (m.find()) {
            return m.group(1).trim();
        }
        return "";
    }

    private static double parseSanitized(String raw) {
        if (raw == null) return -1.0;
        try {
            return Double.parseDouble(raw.replace(",", "").trim());
        } catch (NumberFormatException ex) {
            return -1.0;
        }
    }

    private static String formatAmount(double val) {
        if (Math.abs(val - Math.round(val)) < 0.005) {
            return String.format(Locale.US, "%.0f", val);
        }
        return String.format(Locale.US, "%.2f", val);
    }
}
