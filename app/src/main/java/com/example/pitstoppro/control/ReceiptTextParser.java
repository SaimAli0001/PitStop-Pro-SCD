package com.example.pitstoppro.control;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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

    private static final Pattern PRICE_PER_LITRE_SUFFIX_PATTERN = Pattern.compile(
            "(?i)(?:(?:rs\\.?|pkr)\\s*)?([0-9]+(?:\\.[0-9]{1,2})?)\\s*(?:(?:rs\\.?|pkr)\\s*)?/\\s*(?:lit(?:re|er)s?|ltrs?|l)\\b"
    );

    private static final Pattern STANDALONE_RATE_LABEL_PATTERN = Pattern.compile(
            "(?i)^\\s*(?:rate|unit\\s*price|price\\s*/?\\s*l(?:tr|itre)?|rs\\s*/\\s*l)\\s*[:\\-]?\\s*$"
    );

    private static final Pattern STANDALONE_PRICE_VALUE_PATTERN = Pattern.compile(
            "(?i)^\\s*(?:rs\\.?|pkr)?\\s*([0-9]+(?:\\.[0-9]{1,2})?)\\s*(?:(?:rs\\.?|pkr)?\\s*(?:/\\s*(?:lit(?:re|er)s?|ltrs?|l))?)?\\s*$"
    );

    /** Recognized OCR text line with bounding-box coordinates for multi-column row reconstruction. */
    public static final class PositionedLine {
        public final String text;
        public final int left;
        public final int top;
        public final int right;
        public final int bottom;

        /**
         * Creates a positioned OCR text line.
         *
         * @param text   recognized line text
         * @param left   bounding-box left coordinate in pixels
         * @param top    bounding-box top coordinate in pixels
         * @param right  bounding-box right coordinate in pixels
         * @param bottom bounding-box bottom coordinate in pixels
         */
        public PositionedLine(String text, int left, int top, int right, int bottom) {
            this.text = text == null ? "" : text;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        private double centerY() {
            return (top + bottom) / 2.0;
        }

        private int height() {
            return Math.max(1, bottom - top);
        }
    }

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
     * Reconstructs visually aligned horizontal rows from positioned OCR lines so multi-column receipts
     * keep labels paired with their corresponding right-column values before regex parsing.
     *
     * @param lines positioned OCR lines with bounding-box coordinates
     * @return newline-separated text with same-row columns ordered left-to-right, or empty string if none
     */
    public static String reconstructVisualLines(List<PositionedLine> lines) {
        if (lines == null || lines.isEmpty()) {
            return "";
        }
        List<PositionedLine> valid = new ArrayList<>();
        for (PositionedLine line : lines) {
            if (line != null && !line.text.trim().isEmpty()) {
                valid.add(line);
            }
        }
        if (valid.isEmpty()) {
            return "";
        }

        valid.sort(Comparator.comparingDouble(PositionedLine::centerY)
                .thenComparingInt(l -> l.left));

        List<List<PositionedLine>> rows = new ArrayList<>();
        for (PositionedLine candidate : valid) {
            if (rows.isEmpty()) {
                rows.add(createRow(candidate));
                continue;
            }
            List<PositionedLine> currentRow = rows.get(rows.size() - 1);
            PositionedLine anchor = currentRow.get(0);
            int minHeight = Math.min(anchor.height(), candidate.height());
            double tolerance = Math.max(minHeight * 0.55, 8.0);
            if (Math.abs(candidate.centerY() - anchor.centerY()) <= tolerance) {
                currentRow.add(candidate);
            } else {
                rows.add(createRow(candidate));
            }
        }

        StringBuilder result = new StringBuilder();
        for (int r = 0; r < rows.size(); r++) {
            List<PositionedLine> row = rows.get(r);
            row.sort(Comparator.comparingInt(l -> l.left));
            if (r > 0) {
                result.append('\n');
            }
            for (int c = 0; c < row.size(); c++) {
                if (c > 0) {
                    result.append(' ');
                }
                result.append(row.get(c).text.trim());
            }
        }
        return result.toString();
    }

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
        // Tier 1: inline labelled rate (e.g., "Rate: Rs 265.00", "Price/L: 301.00", "@ 275.50").
        for (String line : lines) {
            Matcher m = PRICE_PATTERN.matcher(line);
            if (m.find()) {
                double val = parseSanitized(m.group(1));
                if (isValidPricePerLitre(val)) {
                    return formatAmount(val);
                }
            }
        }

        // Tier 2: explicit per-litre rate suffix (e.g., "PKR 301.00 / L", "280.50/Ltr").
        // Requires "/" so plain volume lines such as "10.00 L" never match.
        for (String line : lines) {
            Matcher m = PRICE_PER_LITRE_SUFFIX_PATTERN.matcher(line);
            if (m.find()) {
                double val = parseSanitized(m.group(1));
                if (isValidPricePerLitre(val)) {
                    return formatAmount(val);
                }
            }
        }

        // Tier 3: standalone rate label followed immediately by the next non-blank price line.
        for (int i = 0; i < lines.length; i++) {
            if (!STANDALONE_RATE_LABEL_PATTERN.matcher(lines[i]).matches()) {
                continue;
            }
            int nextIndex = i + 1;
            while (nextIndex < lines.length && lines[nextIndex].trim().isEmpty()) {
                nextIndex++;
            }
            if (nextIndex < lines.length) {
                Matcher valMatcher = STANDALONE_PRICE_VALUE_PATTERN.matcher(lines[nextIndex]);
                if (valMatcher.matches()) {
                    double val = parseSanitized(valMatcher.group(1));
                    if (isValidPricePerLitre(val)) {
                        return formatAmount(val);
                    }
                }
            }
        }
        return "";
    }

    private static List<PositionedLine> createRow(PositionedLine first) {
        List<PositionedLine> row = new ArrayList<>();
        row.add(first);
        return row;
    }

    private static boolean isValidPricePerLitre(double val) {
        return val >= 40.0 && val <= 1000.0;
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
