# PitStop Pro — Error Handling and Logging (SCD Phase A)

## 1. Custom Exception Hierarchy

All project-specific exceptions reside in `com.example.pitstoppro.exception`:

```text
java.lang.RuntimeException
  └── PitStopException (errorCode: String)
        ├── ValidationException (errorCode = "VALIDATION_ERROR", fieldName: @Nullable String)
        └── BackupPersistenceException (errorCode = "BACKUP_PERSISTENCE_ERROR",
                                        phase: Phase, databaseCommitted: boolean)
```

| Exception | Source Path | Responsibility |
|---|---|---|
| `PitStopException` | `app/src/main/java/com/example/pitstoppro/exception/PitStopException.java` | Common unchecked base carrying a machine-readable `errorCode` and optional root `cause`. |
| `ValidationException` | `app/src/main/java/com/example/pitstoppro/exception/ValidationException.java` | Contract/input precondition violations with optional `fieldName` (fuel validation, odometer recalculation, CSV parsing). |
| `BackupPersistenceException` | `app/src/main/java/com/example/pitstoppro/exception/BackupPersistenceException.java` | Backup JSON/ZIP/CSV persistence failures capturing lifecycle `Phase` (`EXPORT`, `STAGE_VALIDATION`, `PRE_RESTORE_SNAPSHOT`, `PRE_COMMIT`, `POST_COMMIT`, `CSV_EXPORT`, `CSV_IMPORT`) and whether the Room transaction already committed. |

## 2. Usage in Real Workflows

- **Fuel entry validation (`control/FuelController.java`):** `requireValidFuelEntry(...)` throws `ValidationException`; `validateAgainstSummary(...)` catches it and returns the message to the UI form without crashing.
- **Odometer recalculation (`control/OdometerRecalculationEngine.java`):** `recalculateOrThrow(...)` throws `ValidationException`; `recalculate(...)` translates it to `RecalculationResult.unsafe(message)`.
- **Backup JSON parsing (`data/backup/BackupExportManager.java`):** `parseBackupJsonOrThrow(...)` wraps `JsonSyntaxException` in `BackupPersistenceException(Phase.STAGE_VALIDATION, false, ..., ex)`; `validateBackupJson(...)` logs a `WARN` and returns `false`.
- **Backup restore (`data/backup/BackupImportManager.java`):** Pre-restore snapshot failures raise `BackupPersistenceException(Phase.PRE_RESTORE_SNAPSHOT, false, ...)`; the outer handler matches by typed `Phase`, logs `ERROR` with stack trace, and returns an honest `RestoreResult` status (distinguishing pre-commit rollback from post-commit partial failure).
- **CSV export & codec (`data/backup/CsvRecordCodec.java`, `data/repository/AppDataRepository.java`):** Malformed CSV headers, quotes, column counts, numeric values, and violated fuel/expense domain bounds throw `ValidationException` with row number and field name; stream I/O errors throw `BackupPersistenceException` wrapping `IOException`. Async SAF exports catch failures, log `ERROR`, guard stale callbacks with `AppLifecycleQuiesceCoordinator`, and return structured `CsvExportOutcome` errors to the UI.

## 3. Centralized Android-Safe Logging (`PitStopLogger`)

**Source:** `app/src/main/java/com/example/pitstoppro/utils/PitStopLogger.java`

- Supports `debug`, `info`, `warn` (with optional `Throwable`), and `error` (with optional `Throwable`) backed by `android.util.Log`.
- Safely disables Android log dispatch inside pure-JVM unit tests (where `android.util.Log` is stubbed) via a `volatile` guard — never throws and never recurses.
- `AutoDriveDiagnostics` and `DriveDetectionTimingTracker` delegate to `PitStopLogger`.

### Log Level Policy
- **INFO:** Normal lifecycle milestones (data clear start/completion, backup restore start/commit, skipped WorkManager cancel when uninitialized in unit tests, auto-drive timing milestones).
- **WARN:** Recoverable fallbacks, permission revocations, malformed optional user input, best-effort cleanup errors, network/HTTP failures (with `Throwable` stack traces when available).
- **ERROR:** Unrecoverable export/restore failures and post-commit restore finalization errors (always preserving the original `Throwable`).
- **DEBUG:** Verbose notification action routing and auto-drive pipeline diagnostics.

### Security & Privacy Rules
- Never log API keys, bearer access tokens, `Authorization` headers, passwords, or `.env` values.
- Never log precise GPS latitude/longitude coordinates or raw receipt contents.

## 4. Empty Catch Block Audit (Before → After)

| Metric | Before Phase A | After Phase A |
|---|---:|---:|
| Empty / comment-only `catch` blocks | 25 | 0 |
| Custom exception classes | 0 | 3 |
| Centralized logger utility | None (ad-hoc `Log.*` wrappers) | `PitStopLogger` |

All 25 previously empty/silent `catch` blocks across `SettingsActivity`, `TripsFragment`, `MonthlySpendingChartView`, `AutoDriveDiagnostics`, `DriveDetectionTimingTracker`, `BackupImportManager`, `PitStopDatabase`, `AppLifecycleQuiesceCoordinator`, `NotificationHelper`, and `TripTrackingService` now either delegate to `PitStopLogger` or log explicit contextual messages with the caught exception.
