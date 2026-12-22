package com.example.pitstoppro.data.backup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.pitstoppro.entity.Expense;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.GeneralExpense;
import com.example.pitstoppro.exception.BackupPersistenceException;
import com.example.pitstoppro.exception.ValidationException;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * RFC-4180 compliant CSV serializer and parser for vehicle fuel and expense ledgers.
 *
 * <p><strong>Format scope:</strong> CSV is a human-readable, spreadsheet-compatible <em>export</em>
 * format complementing Room SQLite (authoritative storage) and JSON ZIP backups (full lossless
 * restore archive). CSV import into Room is intentionally not exposed in the UI because CSV does
 * not retain all relational and domain fields:</p>
 * <ul>
 *   <li>Fuel CSV omits {@code dateLabel} (reconstructed as ISO date when parsed), {@code stationId},
 *       {@code receiptId}, and {@code receiptUri}.</li>
 *   <li>Expense CSV omits {@code receiptId}, {@code receiptUri}, and concrete {@link Expense}
 *       subtype identity ({@code FuelRecord} / {@code ServiceRecord}); parsed rows instantiate as
 *       {@link GeneralExpense}.</li>
 * </ul>
 * <p>Use the JSON ZIP backup in Settings for lossless full backup and restore.</p>
 */
public final class CsvRecordCodec {
    public static final String FUEL_HEADER =
            "expense_id,vehicle_id,date,station_name,fuel_grade,odometer_km,litres,price_per_litre_pkr,amount_pkr,full_tank,cycle_economy_km_l";
    public static final String EXPENSE_HEADER =
            "expense_id,vehicle_id,date,category,description,amount_pkr,date_label";

    private static final int FUEL_COLUMN_COUNT = 11;
    private static final int EXPENSE_COLUMN_COUNT = 7;

    private CsvRecordCodec() {}

    /**
     * Streams fuel records directly as UTF-8 RFC-4180 CSV to {@code outputStream} without
     * buffering the entire document in memory. Does not close {@code outputStream}.
     *
     * @return number of data rows written (excluding header).
     * @throws BackupPersistenceException if {@code outputStream} is null or writing fails.
     */
    public static int writeFuelRecordsCsv(@Nullable List<FuelRecord> records,
                                          @Nullable OutputStream outputStream) {
        if (outputStream == null) {
            throw new BackupPersistenceException(
                    BackupPersistenceException.Phase.CSV_EXPORT, false,
                    "Output stream is required for fuel CSV export.");
        }
        int count = 0;
        try {
            BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(outputStream, StandardCharsets.UTF_8));
            writer.write(FUEL_HEADER);
            writer.write('\n');
            if (records != null) {
                for (FuelRecord r : records) {
                    if (r == null) continue;
                    writer.write(Long.toString(r.getExpenseId()));
                    writer.write(',');
                    writer.write(Long.toString(r.getVehicleId()));
                    writer.write(',');
                    writer.write(escapeField(r.getDate() != null ? r.getDate().toString() : ""));
                    writer.write(',');
                    writer.write(escapeField(r.getStationName()));
                    writer.write(',');
                    writer.write(escapeField(r.getFuelGrade()));
                    writer.write(',');
                    writer.write(Double.toString(r.getOdometerKm()));
                    writer.write(',');
                    writer.write(Double.toString(r.getLitres()));
                    writer.write(',');
                    writer.write(escapeField(r.getPricePerLitre() != null ? r.getPricePerLitre().toPlainString() : "0"));
                    writer.write(',');
                    writer.write(escapeField(r.getAmountPKR() != null ? r.getAmountPKR().toPlainString() : "0"));
                    writer.write(',');
                    writer.write(Boolean.toString(r.isFullTank()));
                    writer.write(',');
                    writer.write(Double.toString(r.getCycleEconomyKmL()));
                    writer.write('\n');
                    count++;
                }
            }
            writer.flush();
            return count;
        } catch (IOException ex) {
            throw new BackupPersistenceException(
                    BackupPersistenceException.Phase.CSV_EXPORT, false,
                    "Failed to write fuel CSV export stream.", ex);
        }
    }

    /**
     * Exports fuel records to RFC-4180 CSV text using {@link #writeFuelRecordsCsv(List, OutputStream)}.
     */
    @NonNull
    public static String exportFuelRecordsToCsv(@Nullable List<FuelRecord> records) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        writeFuelRecordsCsv(records, baos);
        return new String(baos.toByteArray(), StandardCharsets.UTF_8);
    }

    /**
     * Parses and validates RFC-4180 fuel records CSV text.
     *
     * <p><strong>Contract:</strong> Header must match {@link #FUEL_HEADER}; every non-blank row
     * must contain exactly 11 columns with valid numeric, domain-bounded, and boolean values.</p>
     *
     * @throws ValidationException on missing/mismatched header, invalid quotes, wrong column count,
     *         malformed values, or violated domain bounds.
     */
    @NonNull
    public static List<FuelRecord> parseFuelRecordsCsv(@Nullable String csv) {
        List<List<String>> rows = parseRows(csv);
        if (rows.isEmpty()) {
            throw new ValidationException("csv", "Fuel CSV is empty or missing header row.");
        }
        String header = String.join(",", rows.get(0));
        if (!FUEL_HEADER.equals(header)) {
            throw new ValidationException("header", "Invalid fuel CSV header: " + header);
        }
        if (rows.size() == 1) {
            return Collections.emptyList();
        }
        List<FuelRecord> out = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> cols = rows.get(i);
            int rowNum = i + 1;
            if (cols.size() != FUEL_COLUMN_COUNT) {
                throw new ValidationException("row_" + rowNum,
                        "Expected " + FUEL_COLUMN_COUNT + " columns on fuel CSV row " + rowNum
                                + " but found " + cols.size() + ".");
            }
            long expenseId = parseLong(cols.get(0), "expense_id", rowNum);
            long vehicleId = parseLong(cols.get(1), "vehicle_id", rowNum);
            LocalDateTime date = parseDateTimeOrNull(cols.get(2), "date", rowNum);
            String stationName = cols.get(3);
            String fuelGrade = cols.get(4);
            double odometerKm = parseDouble(cols.get(5), "odometer_km", rowNum);
            double litres = parseDouble(cols.get(6), "litres", rowNum);
            BigDecimal pricePerLitre = parseDecimal(cols.get(7), "price_per_litre_pkr", rowNum);
            BigDecimal amountPkr = parseDecimal(cols.get(8), "amount_pkr", rowNum);
            boolean fullTank = parseBoolean(cols.get(9), "full_tank", rowNum);
            double cycleEconomy = parseDouble(cols.get(10), "cycle_economy_km_l", rowNum);

            if (odometerKm < 0.0) {
                throw new ValidationException("odometer_km",
                        "Odometer must be non-negative on fuel CSV row " + rowNum + ".");
            }
            if (litres <= 0.0) {
                throw new ValidationException("litres",
                        "Fuel litres must be positive on fuel CSV row " + rowNum + ".");
            }
            if (pricePerLitre.compareTo(BigDecimal.ZERO) <= 0) {
                throw new ValidationException("price_per_litre_pkr",
                        "Price per litre must be positive on fuel CSV row " + rowNum + ".");
            }
            if (amountPkr.compareTo(BigDecimal.ZERO) < 0) {
                throw new ValidationException("amount_pkr",
                        "Fuel amount must be non-negative on fuel CSV row " + rowNum + ".");
            }
            if (cycleEconomy < 0.0) {
                throw new ValidationException("cycle_economy_km_l",
                        "Cycle economy must be non-negative on fuel CSV row " + rowNum + ".");
            }

            out.add(new FuelRecord(
                    expenseId,
                    vehicleId,
                    date,
                    amountPkr,
                    stationName,
                    date != null ? date.toLocalDate().toString() : "",
                    odometerKm,
                    litres,
                    pricePerLitre,
                    fullTank,
                    fuelGrade,
                    cycleEconomy));
        }
        return out;
    }

    /**
     * Streams expense records directly as UTF-8 RFC-4180 CSV to {@code outputStream} without
     * buffering the entire document in memory. Does not close {@code outputStream}.
     *
     * @return number of data rows written (excluding header).
     * @throws BackupPersistenceException if {@code outputStream} is null or writing fails.
     */
    public static int writeExpensesCsv(@Nullable List<Expense> expenses,
                                       @Nullable OutputStream outputStream) {
        if (outputStream == null) {
            throw new BackupPersistenceException(
                    BackupPersistenceException.Phase.CSV_EXPORT, false,
                    "Output stream is required for expense CSV export.");
        }
        int count = 0;
        try {
            BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(outputStream, StandardCharsets.UTF_8));
            writer.write(EXPENSE_HEADER);
            writer.write('\n');
            if (expenses != null) {
                for (Expense e : expenses) {
                    if (e == null) continue;
                    writer.write(Long.toString(e.getExpenseId()));
                    writer.write(',');
                    writer.write(Long.toString(e.getVehicleId()));
                    writer.write(',');
                    writer.write(escapeField(e.getDate() != null ? e.getDate().toString() : ""));
                    writer.write(',');
                    writer.write(escapeField(e.getCategory()));
                    writer.write(',');
                    writer.write(escapeField(e.getDescription()));
                    writer.write(',');
                    writer.write(escapeField(e.getAmountPKR() != null ? e.getAmountPKR().toPlainString() : "0"));
                    writer.write(',');
                    writer.write(escapeField(e.getDateLabel()));
                    writer.write('\n');
                    count++;
                }
            }
            writer.flush();
            return count;
        } catch (IOException ex) {
            throw new BackupPersistenceException(
                    BackupPersistenceException.Phase.CSV_EXPORT, false,
                    "Failed to write expense CSV export stream.", ex);
        }
    }

    /**
     * Exports expense records to RFC-4180 CSV text using {@link #writeExpensesCsv(List, OutputStream)}.
     */
    @NonNull
    public static String exportExpensesToCsv(@Nullable List<Expense> expenses) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        writeExpensesCsv(expenses, baos);
        return new String(baos.toByteArray(), StandardCharsets.UTF_8);
    }

    /**
     * Parses and validates RFC-4180 expense records CSV text.
     *
     * @throws ValidationException on missing/mismatched header, invalid quotes, wrong column count,
     *         malformed values, or negative amounts.
     */
    @NonNull
    public static List<Expense> parseExpensesCsv(@Nullable String csv) {
        List<List<String>> rows = parseRows(csv);
        if (rows.isEmpty()) {
            throw new ValidationException("csv", "Expense CSV is empty or missing header row.");
        }
        String header = String.join(",", rows.get(0));
        if (!EXPENSE_HEADER.equals(header)) {
            throw new ValidationException("header", "Invalid expense CSV header: " + header);
        }
        if (rows.size() == 1) {
            return Collections.emptyList();
        }
        List<Expense> out = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> cols = rows.get(i);
            int rowNum = i + 1;
            if (cols.size() != EXPENSE_COLUMN_COUNT) {
                throw new ValidationException("row_" + rowNum,
                        "Expected " + EXPENSE_COLUMN_COUNT + " columns on expense CSV row " + rowNum
                                + " but found " + cols.size() + ".");
            }
            long expenseId = parseLong(cols.get(0), "expense_id", rowNum);
            long vehicleId = parseLong(cols.get(1), "vehicle_id", rowNum);
            LocalDateTime date = parseDateTimeOrNull(cols.get(2), "date", rowNum);
            String category = cols.get(3);
            String description = cols.get(4);
            BigDecimal amountPkr = parseDecimal(cols.get(5), "amount_pkr", rowNum);
            String dateLabel = cols.get(6);

            if (amountPkr.compareTo(BigDecimal.ZERO) < 0) {
                throw new ValidationException("amount_pkr",
                        "Expense amount must be non-negative on expense CSV row " + rowNum + ".");
            }

            out.add(new GeneralExpense(
                    expenseId,
                    vehicleId,
                    date,
                    amountPkr,
                    description,
                    dateLabel,
                    category,
                    null));
        }
        return out;
    }

    /**
     * Writes UTF-8 encoded CSV text to {@code outputStream} and flushes it without closing the stream.
     *
     * @param csvContent CSV text to write
     * @param outputStream destination stream
     * @throws BackupPersistenceException if writing or flushing fails
     */
    public static void writeCsvToStream(@NonNull String csvContent, @NonNull OutputStream outputStream) {
        try {
            outputStream.write(csvContent.getBytes(StandardCharsets.UTF_8));
            outputStream.flush();
        } catch (IOException ex) {
            throw new BackupPersistenceException(
                    BackupPersistenceException.Phase.CSV_EXPORT, false,
                    "Failed to write CSV export stream.", ex);
        }
    }

    /**
     * Reads all UTF-8 text from {@code inputStream} and closes it via try-with-resources.
     *
     * @param inputStream source stream containing CSV text
     * @return complete decoded CSV string
     * @throws BackupPersistenceException if reading fails
     */
    @NonNull
    public static String readCsvFromStream(@NonNull InputStream inputStream) {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            char[] buf = new char[4096];
            int read;
            while ((read = reader.read(buf)) != -1) {
                sb.append(buf, 0, read);
            }
        } catch (IOException ex) {
            throw new BackupPersistenceException(
                    BackupPersistenceException.Phase.CSV_IMPORT, false,
                    "Failed to read CSV input stream.", ex);
        }
        return sb.toString();
    }

    private static String escapeField(@Nullable String raw) {
        if (raw == null) return "";
        boolean needsQuotes = raw.indexOf(',') >= 0
                || raw.indexOf('"') >= 0
                || raw.indexOf('\n') >= 0
                || raw.indexOf('\r') >= 0;
        if (!needsQuotes) {
            return raw;
        }
        return "\"" + raw.replace("\"", "\"\"") + "\"";
    }

    private static List<List<String>> parseRows(@Nullable String csv) {
        if (csv == null || csv.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<List<String>> rows = new ArrayList<>();
        List<String> currentRow = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        boolean fieldStarted = false;
        boolean justClosedQuote = false;

        int len = csv.length();
        for (int i = 0; i < len; i++) {
            char c = csv.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < len && csv.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                        justClosedQuote = true;
                    }
                } else {
                    field.append(c);
                }
            } else if (justClosedQuote) {
                if (c == ',') {
                    currentRow.add(field.toString());
                    field.setLength(0);
                    fieldStarted = false;
                    justClosedQuote = false;
                } else if (c == '\n' || c == '\r') {
                    if (c == '\r' && i + 1 < len && csv.charAt(i + 1) == '\n') {
                        i++;
                    }
                    currentRow.add(field.toString());
                    field.setLength(0);
                    rows.add(currentRow);
                    currentRow = new ArrayList<>();
                    fieldStarted = false;
                    justClosedQuote = false;
                } else {
                    throw new ValidationException("csv",
                            "Unexpected character '" + c + "' after closing quote in CSV input.");
                }
            } else {
                if (c == '"') {
                    if (fieldStarted) {
                        throw new ValidationException("csv",
                                "Unexpected quote inside unquoted field in CSV input.");
                    }
                    inQuotes = true;
                    fieldStarted = true;
                } else if (c == ',') {
                    currentRow.add(field.toString());
                    field.setLength(0);
                    fieldStarted = false;
                } else if (c == '\n' || c == '\r') {
                    if (c == '\r' && i + 1 < len && csv.charAt(i + 1) == '\n') {
                        i++;
                    }
                    currentRow.add(field.toString());
                    field.setLength(0);
                    if (!(currentRow.size() == 1 && currentRow.get(0).isEmpty())) {
                        rows.add(currentRow);
                    }
                    currentRow = new ArrayList<>();
                    fieldStarted = false;
                } else {
                    field.append(c);
                    fieldStarted = true;
                }
            }
        }
        if (inQuotes) {
            throw new ValidationException("csv", "Unterminated quoted field in CSV input.");
        }
        if (fieldStarted || justClosedQuote || !currentRow.isEmpty()) {
            currentRow.add(field.toString());
            if (!(currentRow.size() == 1 && currentRow.get(0).isEmpty() && !justClosedQuote)) {
                rows.add(currentRow);
            }
        }
        return rows;
    }

    private static long parseLong(String raw, String field, int rowNum) {
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ex) {
            throw new ValidationException(field,
                    "Invalid integer for " + field + " on CSV row " + rowNum + ": '" + raw + "'", ex);
        }
    }

    private static double parseDouble(String raw, String field, int rowNum) {
        try {
            double val = Double.parseDouble(raw.trim());
            if (!Double.isFinite(val)) {
                throw new ValidationException(field,
                        "Non-finite number for " + field + " on CSV row " + rowNum + ": '" + raw + "'");
            }
            return val;
        } catch (NumberFormatException ex) {
            throw new ValidationException(field,
                    "Invalid decimal for " + field + " on CSV row " + rowNum + ": '" + raw + "'", ex);
        }
    }

    private static BigDecimal parseDecimal(String raw, String field, int rowNum) {
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException ex) {
            throw new ValidationException(field,
                    "Invalid monetary value for " + field + " on CSV row " + rowNum + ": '" + raw + "'", ex);
        }
    }

    private static boolean parseBoolean(String raw, String field, int rowNum) {
        String norm = raw.trim().toLowerCase(Locale.US);
        if ("true".equals(norm)) return true;
        if ("false".equals(norm)) return false;
        throw new ValidationException(field,
                "Invalid boolean for " + field + " on CSV row " + rowNum + ": '" + raw + "'");
    }

    @Nullable
    private static LocalDateTime parseDateTimeOrNull(String raw, String field, int rowNum) {
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return null;
        try {
            return LocalDateTime.parse(trimmed);
        } catch (RuntimeException ex) {
            throw new ValidationException(field,
                    "Invalid ISO-8601 timestamp for " + field + " on CSV row " + rowNum + ": '" + raw + "'", ex);
        }
    }
}
