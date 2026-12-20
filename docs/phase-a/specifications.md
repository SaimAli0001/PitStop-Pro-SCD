# PitStop Pro — Method Contracts and Specifications (SCD Phase A)

Five critical application methods enforce explicit runtime contracts — preconditions, postconditions, invariants, validation rules, and typed exception behavior — backed by automated JVM/Robolectric tests.

---

## 1. `FuelController.requireValidFuelEntry(...)`

**Source:** `app/src/main/java/com/example/pitstoppro/control/FuelController.java`  
**Compatibility wrapper:** `validateAgainstSummary(...)` catches `ValidationException` and returns its message string (or `null` when valid) so existing UI callers keep working unchanged.

- **Preconditions:**
  - `amountPkr` is finite and `> 0`.
  - `pricePerLitre` is finite and `> 0`.
  - `odometerKm` is finite and `>= 0`.
  - Calculated `litres = calculateLitres(amountPkr, pricePerLitre)` is finite and `> 0`.
- **Baseline Invariants (when `summary != null && summary.hasBaselineFullTank()`):**
  - `odometerKm >= summary.getLastFullTankOdometerKm()`.
  - If `isFullTank == true`, then `odometerKm > summary.getLastFullTankOdometerKm()`.
- **Postconditions:**
  - Returns the rounded `double` fuel volume in litres strictly `> 0`.
- **Failure Behavior / Exceptions:**
  - Throws `ValidationException` (`fieldName`: `"amountPkr"`, `"litres"`, or `"odometerKm"`) with a clear user-facing message.

---

## 2. `FuelEconomyCalculator.recalculateForVehicle(List<FuelRecord>)`

**Source:** `app/src/main/java/com/example/pitstoppro/control/FuelEconomyCalculator.java`

- **Preconditions:**
  - Accepts `null`, empty lists, lists containing `null` elements, invalid entries (`litres <= 0` or `odometerKm < 0`), non-finite values (`NaN`/`Infinity`), or duplicate `expenseId` entries.
- **Invariants:**
  - The caller's input list order is **never** mutated.
  - Transient fields are reset before the Stream pipeline executes (keeping Stream predicates side-effect-free).
  - Duplicate `expenseId` rows are deduplicated retaining the first occurrence via `LinkedHashMap`.
  - Partial fills recorded before the first full-tank baseline never accumulate into economy calculations.
- **Postconditions:**
  - Never throws on malformed rows.
  - Returns a non-null `FuelEconomySummary` where `averageEconomyKmL` is finite and `>= 0.0`.
  - Invalid rows have their transient cycle fields reset to `0.0` / `false`.
- **Failure Behavior:**
  - Malformed or incomplete data safely yields `averageEconomyKmL == 0.0` / pending status rather than `NaN`, `Infinity`, or exceptions.

---

## 3. `OdometerRecalculationEngine.recalculateOrThrow(...)`

**Source:** `app/src/main/java/com/example/pitstoppro/control/OdometerRecalculationEngine.java`  
**Compatibility wrapper:** `recalculate(...)` catches `ValidationException` and returns `RecalculationResult.unsafe(ex.getMessage())`.

- **Preconditions:**
  - `startingOdometerKm` is finite and `>= 0.0`.
  - Every non-null `AppliedTripRecord.distanceKm` is finite and `>= 0.0`.
  - Every non-null, non-trip-distance-correction `AdjustmentRecord.newOdometerKm` is finite and `>= 0.0`.
- **Invariants:**
  - Timeline events are ordered chronologically by `(eventTimeMs, kindOrder, rowId)`.
  - On identical timestamps, trips (`kindOrder = 0`) are processed before manual adjustments (`kindOrder = 1`) so explicit user corrections remain authoritative.
- **Postconditions:**
  - Returns `RecalculationResult` with `safe == true`, finite `newCurrentOdometerKm >= 0.0`, and an unmodifiable `updatedTrips` list containing only trips whose bounds shifted by more than `0.001 km`.
- **Failure Behavior / Exceptions:**
  - Throws `ValidationException` (`fieldName`: `"startingOdometerKm"`, `"distanceKm"`, `"newOdometerKm"`, or `"newCurrentOdometerKm"`).

---

## 4. `BackupImportManager.restoreStagedBackupInternal(...)`

**Source:** `app/src/main/java/com/example/pitstoppro/data/backup/BackupImportManager.java`

- **Preconditions:**
  - `context` and `staged` are non-null.
  - `staged.valid == true` and `staged.payload != null`.
  - No other restore is concurrently active (`RESTORE_IN_PROGRESS.compareAndSet(false, true)`).
- **Invariants:**
  - `AppLifecycleQuiesceCoordinator.beginQuiesce(appCtx, "backup_restore")` stops tracking, unregisters Activity Transitions, cancels notifications and pending WorkManager jobs, clears transient runtime state/fuel-price caches, and advances `LIFECYCLE_GENERATION` **before** Room data is touched.
  - Media files referenced by committed database rows are never deleted on post-commit failure.
  - Unknown DB reference lookup (`safeCollectCommittedMediaPaths` returning `null`) never authorizes deleting any media file.
- **Postconditions:**
  - On success: all Room tables are atomically replaced inside `runInTransaction(...)`, restored preferences are applied, and obsolete unreferenced media are cleaned up.
  - Always (via nested `try / finally`): `cleanupStagedBackup`, rollback snapshot deletion, `quiesceToken.close()`, and `RESTORE_IN_PROGRESS.set(false)` execute even if cleanup throws.
- **Failure Behavior / Exceptions:**
  - Pre-commit snapshot failure throws `BackupPersistenceException(Phase.PRE_RESTORE_SNAPSHOT, false, ...)`, handled via a typed phase check and converted to an honest `RestoreResult(false, 0, 0, ...)` preserving previous data.
  - Post-commit errors return an explicit partial-failure `RestoreResult` stating that the DB transaction already committed.

---

## 5. `CsvRecordCodec` Streaming Writers & Parsers

**Source:** `app/src/main/java/com/example/pitstoppro/data/backup/CsvRecordCodec.java`  
**Format scope:** Export-only spreadsheet ledger format in Settings (SAF `CreateDocument("text/csv")`). Not a lossless replacement for JSON ZIP backup: Fuel CSV omits `dateLabel` (reconstructed as ISO date on parse), `stationId`, `receiptId`, and `receiptUri`; Expense CSV omits `receiptId`, `receiptUri`, and `Expense` subtype identity (`FuelRecord` / `ServiceRecord`, parsed as `GeneralExpense`). CSV import into Room is intentionally omitted; the validated parser is retained as codec functionality.

- **Preconditions:**
  - Streaming writers (`writeFuelRecordsCsv`, `writeExpensesCsv`) require a non-null `OutputStream` and write UTF-8 rows without buffering the full document in memory or closing the caller's stream.
  - Parsers expect RFC-4180 UTF-8 CSV text (quoted fields with commas, escaped `""`, CRLF, and embedded newlines).
  - First non-blank row must exactly match `FUEL_HEADER` (11 columns) or `EXPENSE_HEADER` (7 columns).
- **Invariants:**
  - Unquoted quotes inside fields, trailing characters after closing quotes, and unterminated quotes are rejected.
  - Every non-blank data row has the exact expected column count.
  - Fuel CSV domain bounds: `odometer_km >= 0` (finite), `litres > 0` (finite), `price_per_litre_pkr > 0`, `amount_pkr >= 0`, `cycle_economy_km_l >= 0` (finite).
  - Expense CSV domain bounds: `amount_pkr >= 0`.
  - Booleans must be `"true"` or `"false"`; non-empty timestamps must parse as ISO-8601 `LocalDateTime`.
- **Postconditions:**
  - Writers return the exact count of data rows written (excluding header).
  - Parsers return an ordered `List<FuelRecord>` or `List<Expense>` matching the CSV rows (empty list when only a valid header is present).
- **Failure Behavior / Exceptions:**
  - Throws `ValidationException` identifying the failing `fieldName` / row number and preserving the original `NumberFormatException` or `DateTimeParseException` cause.
  - Stream I/O methods throw `BackupPersistenceException` with `Phase.CSV_EXPORT` or `Phase.CSV_IMPORT` preserving the original `IOException` cause.
