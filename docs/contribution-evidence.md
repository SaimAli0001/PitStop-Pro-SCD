# PitStop Pro SCD — Individual Contribution Evidence & Viva Checklist

> **Repository:** `SaimAli0001/PitStop-Pro-SCD` (private GitHub repository)
> **Integrated baseline:** `1a3db08` (`integration/progressive-import`, 51 commits: 38 non-merge + 13 PR merges `#1`–`#13`)
> **v1.0.0 tag target:** `bd21572146da1bb9041297559886b54e85242c89` (published release commit).  
> **Post-PR #21 main validation:** Run #23 passed on `130ec284ccb602bbae893b4cd5e65d8d7b8b87b8`.
> **Phase E branch:** `feature/scd-phase-e-delivery` (`866d026` through `48e389d` — 9 commits prior to Step 4 documentation)

---

## 1. Evidence Scope & Verification Policy

Contribution statements below are drawn from **Git commit metadata, merge commits, commit diffs, GitHub PR review records, and explicit member confirmation**.

Three distinct collaboration roles are deliberately separated:
1. **Commit authorship** — determined from the Git `Author` field on **non-merge commits** (the developer who authored the committed source/doc change).
2. **PR merge participation** — determined from the Git `Author` field on **`Merge pull request #N`** commits (the person who clicked Merge on GitHub). Merging another contributor's PR is recorded as integration/merge participation, **not** as code authorship.
3. **GitHub PR review submissions** — the submitted review records were checked directly. Recorded `APPROVED` reviews are: Yumna Sajal on PRs `#1`, `#2`, `#3`, `#8`, `#9`, `#10`, `#11`, `#14`, `#15`, `#16`, and `#17`; Muhammad Asif Jan's confirmed GitHub account (`asifcodespace29`) on PRs `#4`, `#5`, `#9`, `#10`, and `#11`; and Muhammad Saim Ali on PR `#6`. No submitted review records were present for PRs `#7`, `#12`, `#13`, `#18`, `#19`, and `#21`. A merge is not counted as a review. PR `#20` was closed without merging and is not counted as a delivered change.

*No contribution percentages, effort weights, or undocumented responsibilities are invented.*

---

## 2. Summary of Verified Git Activity

| Team Member | Roll No. | Verified Git Identity / Identities | On `1a3db08` (Non-Merge / PR Merges) | Phase E (`866d026`–`48e389d`) |
|---|---|---|---:|---:|
| **Muhammad Saim Ali** | `242288` | `M. Saim Ali <msaimali2045@gmail.com>` | `35` non-merge / `9` PR merges (`#1`, `#2`, `#3`, `#5`, `#7`, `#10`, `#11`, `#12`, `#13`) | `9` non-merge |
| **Yumna Sajal** | `242250` | `Yumna Sajal <yumnasajal006@gmail.com>` | `2` non-merge / `2` PR merges (`#4`, `#8`) | `0` |
| **Muhammad Asif Jan** | `242256` | Git identity confirmed by the member: `Asif <asif.codespace@gmail.com>` (commit `356a174`) / `Asif Khattak <asif.codespace@gmail.com>` (PR merges #6/#9). | `1` non-merge / `2` PR merges (`#6`, `#9`) | `0` |
| **Total** | | | **`38` non-merge / `13` PR merges (`51` commits)** | **`9` non-merge** |

*Note on cross-member merge participation:*
- PR `#5` (`beab04b`, Yumna's Module 4 commit `c16f56b`) was **merged by Muhammad Saim Ali**.
- PR `#8` (`54a4be5`, Saim's backup media-safety commit `24521dd`) was **merged by Yumna Sajal**.
- PR `#9` (`6764892`, Saim's reset/restore lifecycle commit `ce7e251`) was merged under the GitHub display name `Asif Khattak`; Muhammad Asif Jan confirms this is his account.
- PRs `#1`–`#3`, `#7`, `#10`–`#13` were authored and merged by Muhammad Saim Ali; PR `#4` by Yumna Sajal; PR #6 was authored/merged under the Git identity confirmed by Muhammad Asif Jan.

---

## 3. Individual Contribution Evidence

### 3.1 Muhammad Saim Ali (`242288`)

- **Role evidence:** Commit author on `35` non-merge commits on `1a3db08` plus `9` Phase E commits (`866d026`–`48e389d`), and merge-commit author on `9` PRs (`#1`, `#2`, `#3`, `#5`, `#7`, `#10`, `#11`, `#12`, `#13`).
- **Verified commits & merged PRs:**
  - **Repository setup & Stage 0 Foundation:** `5923817` (*Initial commit*), `aa4a538` (*shared project foundation*, PR `#1` `425401f`).
  - **Module 1 — Vehicle Management:** `05634be` (PR `#2` `866504e`).
  - **Module 2 — Trip Tracking & GPS:** `998384b` (PR `#3` `fc11971`).
  - **Cross-module merge participation:** merged Yumna's Module 4 PR `#5` (`beab04b`, integrating `c16f56b`).
  - **Stabilization fixes:**
    - `76edca9` — duplicate maintenance notification fix (PR `#7` `32ab3a9`).
    - `24521dd` — backup import media-safety & fail-safe cleanup fix (merged by Yumna in PR `#8` `54a4be5`).
    - `ce7e251` — reset/restore lifecycle shutdown coordinator (merged by Asif in PR `#9` `6764892`).
  - **Phase A — Design & Coding Standards:** `3454e2c`, `a9a2b46` (PR `#10` `09ac9a8`).
  - **Phase B — Testing & JaCoCo Coverage:** `1b63c2f`, `a4a9a0b`→`7631488` (TDD 1, `DEF-005`), `7961a94`, `8d120a6`→`d54e586` (TDD 2, `DEF-006`), `2872573`, `4cf78d5`, `917597f`→`d2395a9` (TDD 3, `DEF-007`), `4837306`, `02eefc4` (PR `#11` `a1c6204`).
  - **Phase C — Static Analysis & Refactoring:** `4b8a0ac`, `61920f0`, `d4b3681`, `c7556eb`, `5a8cf85` (Refactoring 1), `f3d51fa` (Refactoring 2), `a89698b` (Refactoring 3), `f111b1c` (PR `#12` `c7f9a71`).
  - **Phase D — CI/CD & Release Workflows:** `870ac0c`, `7c4dcdc`, `87664db`, `cbddd6c`, `db30786`, `a584aef` (PR `#13` `1a3db08`).
  - **Phase E — Javadoc, Documentation & Final Report (`feature/scd-phase-e-delivery`):** `866d026`, `f1479b6`, `a3fc691`, `3dacd6f`, `f1b501b`, `2779408`, `e7681fe`, `9a3b95d`, `48e389d` (plus Step 4 demo & contribution documentation).
- **Verified classes / modules from commit diffs:**
  - *Foundation & Vehicles (`aa4a538`, `05634be`):* `OdometerRecalculationEngine`, `VehicleAssociationPolicy`, `FormatUtils`, `Constants`, `MainThreadHelper`, `ImageLoadUtils`, `UiInsetsHelper`, `Vehicle`, `ArchivedVehicleSummary`, `VehicleEntity`, `OdometerAdjustmentEntity`, `VehicleRecordCounts`, `VehicleDao`, `VehicleRepository`, `VehicleController`, `VehicleSetupActivity`, `VehicleActivity`, `GarageFragment`, `VehicleProfileActivity`, `ArchivedVehiclesActivity`, `VehicleGarageAdapter`, `VehicleChoiceAdapter`, `ArchivedVehicleAdapter`, `VehicleDeletionTest`, `VehicleFuelTotalsTest`.
  - *Trips & GPS (`998384b`):* `Trip`, `TripStatus`, `LocationSample`, `TripEntity`, `LocationSampleEntity`, `TripDao`, `TripRepository`, `TripTrackingController`, `AutoDriveDetector`, `AutoDriveDiagnostics`, `DriveDetectionTimingTracker`, `LocationSampleFilter`, `ProvisionalTripBuffer`, `RouteMapGeometry`, `TrackingStateMachine`, `TripTrackingService`, `ActivityTransitionManager`, `ActivityTransitionReceiver`, `AutoTripPromptReceiver`, `TripsFragment`, `TripActivity`, `TripHistoryActivity`, `TripDetailsActivity`, `TripDeleteDialogHelper`, `AutoTripVehicleConfirmationActivity`, `PitStopRouteMapView`, `PendingTripAdapter`, `TripHistoryAdapter`, `TripSourceFormatter`, and 7 trip test suites.
  - *Stabilization, Phase A–E:* `AppLifecycleQuiesceCoordinator`, `BackupImportMediaSafetyTest`, `ResetRestoreLifecycleTest`, `MaintenanceNotificationDispatchTest`, `CsvRecordCodec`, `PitStopLogger`, `PitStopException`, `ValidationException`, `BackupPersistenceException`, `ScdPhaseAComplianceTest`, `GeoUtils` (`GeoUtilsTest`), `TripFilterPreset` in `TripRepository` (`TripFilterRangeTest`), `FuelControllerBoundaryTest`, `VehicleControllerAndRepositoryTest`, `FormatAndMaintenanceBoundaryTest`, `DetectorBoundaryAndPartitionTest`, `EntityMapperComprehensiveTest`, `ControllersAndRepositoriesBehaviorTest`, `app/build.gradle.kts`, `config/checkstyle/javadoc-completeness.xml`, `.github/workflows/android-ci.yml`, `.github/workflows/release.yml`.
- **Suggested individual viva questions:**
  1. In `AppLifecycleQuiesceCoordinator`, why is `LIFECYCLE_GENERATION` incremented on **both** `beginQuiesce(...)` and `QuiesceToken.close()`, and what race does that prevent in `ActivityTransitionManager.registerIfPermitted(...)`?
  2. Why did `BackupImportManager.safeCollectCommittedMediaPaths(...)` change from returning an empty set on error to returning `@Nullable Set<String>` (`null` = unknown)?
  3. Walk through one of your Phase B TDD cycles (`DEF-005`, `DEF-006`, or `DEF-007`) and explain why the RED test failed before the fix.
  4. How does `OdometerRecalculationEngine.recalculateOrThrow(...)` break timestamp ties between trips and manual odometer corrections?
  5. Why did `verifyJavadocCompleteness` use a dedicated Checkstyle AST configuration instead of relying solely on `-Xdoclint:all`?

---

### 3.2 Yumna Sajal (`242250`)

- **Role evidence:** Commit author on `2` non-merge commits on `1a3db08`, and merge-commit author on `2` PRs (`#4`, `#8`).
- **Verified commits & merged PRs:**
  - **Module 3 — Fuel, Expenses, Petrol Stations, Fuel Prices & Receipt Scanning:** authored `53dddc5` (`feat: add fuel, expenses, station and receipt modules [WIP]`), merged by Yumna in PR `#4` (`e2c1e43`).
  - **Module 4 — Maintenance Management & Reminders:** authored `c16f56b` (`feat(maintenance): import maintenance module [WIP]`), merged by Saim in PR `#5` (`beab04b`).
  - **Cross-member merge participation:** merged Saim's backup media-safety PR `#8` (`54a4be5`, integrating commit `24521dd`) — merge participation only, not code authorship of `24521dd`.
- **Verified classes / modules from commit diffs:**
  - *Module 3 (`53dddc5` — 59 Java files incl. 5 tests):*
    - Entity/Control: `FuelRecord`, `FuelEconomySummary`, `FuelPriceInfo`, `GeneralExpense`, `MonthlySpendingPoint`, `PendingStationEvent`, `PetrolStation`, `ReceiptData`, `FuelController`, `FuelEconomyCalculator`, `ExpenseController`, `OverpassStationParser`, `ReceiptTextParser`, `StationCachePolicy`, `StationDwellDetector`.
    - Data/Remote: `FuelDao`, `ExpenseDao`, `PetrolStationDao`, `ReceiptDao`, `FuelRecordEntity`, `ExpenseEntity`, `FuelRecordWithExpense`, `CategoryTotalRow`, `MonthTotalRow`, `PetrolStationEntity`, `ReceiptDataEntity`, `FuelRepository`, `ExpenseRepository`, `ReceiptRepository`, `SettingsRepository`, `EklitreApiService`, `EklitreFuelPriceProvider`, `FuelPriceCache`, `FuelPriceProductType`, `FuelPriceProvider`, `FuelPriceQuote`, `FuelPriceSnapshot`, `SharedPrefsFuelPriceCache`.
    - Service/Boundary/Adapters: `StationLookupProvider`, `OverpassStationLookupProvider`, `LocalStationDatasetProvider`, `ReceiptOcrProcessor`, `StationPromptActionReceiver`, `FuelActivity`, `FuelTabFragment`, `AddFuelRecordActivity`, `ExpenseActivity`, `ExpensesTabFragment`, `AddExpenseDialogHelper`, `ReceiptScannerActivity`, `FuelEconomyChartView`, `MonthlySpendingChartView`, `FuelRecordAdapter`, `ExpenseAdapter`.
    - Tests: `FuelEconomyCalculatorTest`, `MonthlySpendingChartTest`, `OverpassStationLookupTest`, `PetrolStationDetectionTest`, `ReceiptTextParserTest`.
  - *Module 4 (`c16f56b` — 20 Java files incl. 1 test):*
    - Entity/Control: `MaintenanceItem`, `MaintenanceStatus`, `Reminder`, `ServiceRecord`, `MaintenanceController`.
    - Data/Service: `MaintenanceDao`, `MaintenanceItemEntity`, `ReminderEntity`, `ServiceRecordEntity`, `MaintenanceRepository`, `MaintenanceAlertWorker`.
    - Boundary/Adapters: `MaintenanceActivity`, `MaintenanceTabFragment`, `MaintenanceDetailActivity`, `AddMaintenanceDialogHelper`, `NotificationPreviewActivity`, `MaintenanceListAdapter`, `ServiceHistoryAdapter`, `NotificationReminderAdapter`.
    - Test: `MaintenanceSchedulingTest`.
- **Suggested individual viva questions:**
  1. How does `FuelEconomyCalculator.recalculateForVehicle(...)` handle partial fills recorded **before** the first full-tank baseline, and why are they excluded?
  2. Why do `FuelRecord` and `Expense` maintain a 1:1 link in `FuelRepository` when saving or deleting a fuel record?
  3. Explain how `StationLookupProvider` enables switching between `OverpassStationLookupProvider` and `LocalStationDatasetProvider` (and how `StationDwellDetector` avoids false station prompts).
  4. In `ReceiptTextParser` and `ReceiptScannerActivity`, why are OCR results persisted as a `DRAFT` rather than directly counted in expense totals?
  5. How does `MaintenanceItem` evaluate status transitions (`Overdue`, `Due Soon`, `On Track`, `Not Configured`) when a schedule defines **both** a kilometre interval and a calendar-day interval?

---

### 3.3 Muhammad Asif Jan (`242256`)

- **Identity confirmation:** Muhammad Asif Jan (`242256`) confirms that the historic GitHub author identity `Asif <asif.codespace@gmail.com>` and merge identity `Asif Khattak <asif.codespace@gmail.com>` are his. Git history retains those exact recorded display names; this report associates them with the official member based on his confirmation.
  - *Identity note:* commit `356a174` recorded `Asif <asif.codespace@gmail.com>`, while GitHub web merges `8adc38d` and `6764892` recorded `Asif Khattak <asif.codespace@gmail.com>` (same email address). The historic author and merge display names are preserved exactly as recorded by Git; Muhammad Asif Jan has confirmed that this account is his.
- **Verified commits & merged PRs:**
  - **Module 5 — Final Hub, Shared Infrastructure, Backup & AI Assistant:** authored `356a174` (`feat(final-hub): import shared hub and assistant [WIP]`), merged by Asif in PR `#6` (`8adc38d`).
  - **Cross-member merge participation:** merged Saim's reset/restore lifecycle PR `#9` (`6764892`, integrating commit `ce7e251`) — merge participation only, not code authorship of `ce7e251`.
- **Verified classes / modules from commit diffs:**
  - *Module 5 (`356a174` — 43 Java files incl. 10 JVM tests & 1 instrumented template):*
    - Application/Database/Mapping: `MainActivity`, `PitStopApplication`, `PitStopDatabase`, `PitStopTypeConverters`, `EntityMapper`, `RepositoryProvider`, `AppDataRepository`, `DiagnosticRepository`, `DiagnosticSessionDao`, `DiagnosticSessionEntity`, `DiagnosticSession`, `MockDataProvider`.
    - Controllers/Remote/Backup/Notifications: `DashboardController`, `SettingsController`, `AIAdvisorController`, `VehicleContextBuilder`, `AiApiClient`, `AiApiService`, `AiDiagnoseRequestDto`, `AiDiagnoseResponseDto`, `BackupExportManager`, `BackupImportManager`, `NotificationHelper`.
    - Boundary/Adapters: `DashboardActivity`, `HomeFragment`, `RecordsFragment`, `AssistantActivity`, `AssistantFragment`, `SettingsActivity`, `BottomNavHelper`, `AssistantChatAdapter`, `RecentActivityAdapter`.
    - Tests: `ScdArchitectureComplianceTest`, `RoomMapperAndConvertersTest`, `BackupSerializationTest`, `UiCleanupAndBackupImportTest`, `AiApiClientAuthTest`, `VehicleContextBuilderTest`, `MultiVehicleAssociationRoomTest`, `AutoDriveSpeedSingleVehicleAndKeyboardTest`, `FuelDeletionPriceAndAiCleanupTest`, `ExampleUnitTest`, `ExampleInstrumentedTest`.
- **Suggested individual viva questions:**
  1. Why is `RepositoryProvider` classified as a **Service Locator / Repository Registry** rather than a GoF Facade, and how does `AppDataRepository` differ?
  2. What architectural rules does `ScdArchitectureComplianceTest` enforce across `boundary/` and `control/` packages?
  3. How does `EntityMapper` decouple Room persistence entities (`*Entity`) from pure SCD domain classes in `entity/`?
  4. What data does `VehicleContextBuilder` include in AI requests, and what sensitive data is intentionally excluded?
  5. Why does `PitStopDatabase` serialize database operations on the single-threaded `DB_EXECUTOR` rather than allowing arbitrary threads or main-thread Room access?

---

## 4. Technical Viva Checklist (Codebase-Specific)

Use this checklist to rehearse all seven core SE321 evaluation areas against the actual PitStop Pro SCD repository.

### 1. Architecture & EBC Responsibilities
- [ ] **Q:** How are Entity, Boundary, and Control separated in `com.example.pitstoppro`?
  - **Evidence:** `entity/` (pure domain models such as `Vehicle`, `Trip`, abstract `Expense`, `FuelRecord`, `ServiceRecord`, `GeneralExpense`, `MaintenanceItem`, `ReceiptData`, `DiagnosticSession`), `boundary/` (7 SCD Boundary Activities: `DashboardActivity`, `VehicleActivity`, `TripActivity`, `FuelActivity`, `MaintenanceActivity`, `ExpenseActivity`, `AssistantActivity`, plus 8 Fragments and custom views), and `control/` (7 matching controllers + `SettingsController` and pure calculation engines).
- [ ] **Q:** How do you prove UI and Controller layers do not bypass repositories to touch Room directly?
  - **Evidence:** `ScdArchitectureComplianceTest` scans source dependencies automatically: `boundary/` has zero references to `data.*`, `PitStopDatabase`, `RepositoryProvider`, or DAOs; `control/` has zero references to Android UI widgets, `PitStopDatabase`, DAOs, Room entities, or backup managers. `SettingsController` delegates reset/backup/CSV operations to `AppDataRepository`.

### 2. Design Patterns & Why They Were Used
- [ ] **Q:** Name at least four genuine design patterns in the codebase and explain the problem each solves.
  - **Evidence:** See [docs/phase-a/patterns.md](phase-a/patterns.md):
    - **Repository** (`data/repository/*Repository`) — abstracts Room DAOs, preferences, files, and backup/CSV codecs.
    - **Strategy** (`StationLookupProvider`, `FuelPriceProvider`, `FuelPriceCache`) — swaps Overpass vs `LocalStationDatasetProvider` and live Eklitre vs test fakes without editing callers.
    - **Observer** (`TripTrackingService.getLiveState()` returning `LiveData<LiveTrackingState>`) — decouples live GPS updates from `TripsFragment` UI.
    - **Singleton** (`PitStopDatabase.getInstance`, `AiApiClient.getService`, `RepositoryProvider.get`, `MockDataProvider.getInstance`) — double-checked locking with `volatile` prevents duplicate SQLite handles and inconsistent caches.
    - **Adapter** (`12` `RecyclerView` adapters in `adapter/`) and **Static Factory** (`EntityMapper.toDomain`/`toEntity`, `AiApiClient.createService`/`createHttpClient`, `RecalculationResult.success`/`unsafe`).
- [ ] **Q:** Which classes look like classic GoF patterns but should **not** be misclassified?
  - **Evidence:** `RepositoryProvider` is a **Service Locator / Repository Registry** (not a Facade), and the OkHttp `Interceptor` in `AiApiClient.createHttpClient(...)` is a **Chain of Responsibility** (not a GoF Decorator).

### 3. Specific Unit Tests & What Each Proves
- [ ] **Q:** Pick one test (or test suite) and explain what defect or contract it proves.
  - **Evidence (`37` suites, `225` tests passing: `26` pure-JVM / `127` tests + `11` Robolectric / `98` tests):**
    - `FuelControllerBoundaryTest` (`DEF-005`, TDD `a4a9a0b`→`7631488`): proves `calculateLitres` handles `NaN`/`Infinity` by returning `0` instead of crashing with `NumberFormatException` inside `BigDecimal.valueOf(...)`.
    - `VehicleControllerAndRepositoryTest` (`DEF-006`/`DEF-007`, TDD `8d120a6`→`d54e586`, `917597f`→`d2395a9`): proves non-finite/negative odometers are rejected across entity, controller, **and** direct `VehicleRepository.updateVehicleSync(...)` calls before SQLite throws `SQLiteConstraintException`.
    - `BackupImportMediaSafetyTest`: proves failed pre-commit restores and unknown DB reference lookups (`null`) never delete committed media files, and post-commit errors return an honest partial-failure message.
    - `ResetRestoreLifecycleTest`: proves `AppLifecycleQuiesceCoordinator` orders shutdown, blocks stale GPS/prompt callbacks, catches delayed transition registration races, and releases locks even if cleanup throws.
    - `MaintenanceNotificationDispatchTest`: proves one evaluation cycle dispatches each due maintenance notification at most once.
    - `GeoUtilsTest` & `TripFilterRangeTest`: prove Haversine parity/symmetry/edge coordinates and all trip filter preset bounds, aliases, reversed ranges, and malformed custom inputs.

### 4. Preconditions, Postconditions & Invariants
- [ ] **Q:** Show concrete preconditions, postconditions, and invariants enforced in production code.
  - **Evidence:** See [docs/phase-a/specifications.md](phase-a/specifications.md):
    - `FuelController.requireValidFuelEntry(...)` — finite positive `amountPkr`, `pricePerLitre`, and `litres`; odometer `>=` last full-tank odometer (strictly `>` if `isFullTank == true`); throws `ValidationException` on violation.
    - `FuelEconomyCalculator.recalculateForVehicle(...)` — never mutates caller list order, deduplicates `expenseId` via `LinkedHashMap`, ignores pre-baseline partial fills, never throws on malformed rows, always returns finite `averageEconomyKmL >= 0.0`.
    - `OdometerRecalculationEngine.recalculateOrThrow(...)` — orders events by `(eventTimeMs, kindOrder, rowId)` with trips (`0`) before manual corrections (`1`); throws `ValidationException` for negative/non-finite inputs.
    - `BackupImportManager.restoreStagedBackupInternal(...)` — single-restore `RESTORE_IN_PROGRESS` guard, quiesce before DB write, fail-safe `@Nullable Set<String>` media lookup, `BackupPersistenceException` phase handling, and guaranteed `try/finally` cleanup.
    - `CsvRecordCodec` — strict RFC-4180 header/column/quote/domain validation; throws `ValidationException` or `BackupPersistenceException` preserving original causes; streaming export-only in Settings.

### 5. Thread Safety & Concurrent Features
- [ ] **Q:** How does PitStop Pro prevent race conditions between background tracking, network calls, and Clear Data / Backup Restore?
  - **Evidence:** See [docs/phase-a/concurrency.md](phase-a/concurrency.md):
    - Dedicated executors: single-threaded `PitStopDatabase.DB_EXECUTOR` (serializes Room, backups, CSV export, and Clear Data), `AIAdvisorController.NETWORK_EXECUTOR`, Overpass `networkExecutor` (`AtomicBoolean queryInFlight`), Eklitre `networkExecutor` (`synchronized` refresh + `volatile` backoff), and `WorkManager` (`MaintenanceAlertWorker`).
    - `AppLifecycleQuiesceCoordinator`: `ACTIVE_QUIESCE_COUNT` (`AtomicInteger`) blocks new starts while `> 0`; `LIFECYCLE_GENERATION` (`AtomicLong`) increments on both `beginQuiesce` and `QuiesceToken.close()`; 5 ordered fault-isolated shutdown steps run before DB modification.
    - `TripTrackingService` protects `locationCallback` registration/removal with `locationLock` and guards `acceptedPoints` with `synchronized (acceptedPoints)`.
    - `BackupImportManager.RESTORE_IN_PROGRESS` (`AtomicBoolean.compareAndSet(false, true)`) prevents overlapping restores.
    - `AutoTripPromptReceiver`, `StationPromptActionReceiver`, and `ActivityTransitionManager.registerIfPermitted(...)` capture and recheck the lifecycle generation before mutating state or persisting rows.

### 6. One Refactoring & Its Measurable Benefit
- [ ] **Q:** Explain one Phase C refactoring and give its measured before/after improvement.
  - **Evidence:** See [docs/phase-c/refactoring-report.md](phase-c/refactoring-report.md) — three separate single-smell commits:
    1. **`5a8cf85` — Extract Method in `BackupImportManager.validatePayloadIntegrityAndMedia(...)`:** coordinator shrunk from `147` Checkstyle non-empty lines (`~160` source lines) / `CyclomaticComplexity = 89` / PMD `NcssCount = 97` → **`19` source lines** (`CC < 15`, `NcssCount < 50`) with cohesive per-table helpers and shared `validateMediaReference(...)`, eliminating both Checkstyle and PMD violations on that method.
    2. **`f3d51fa` — Deduplicate Haversine into `utils/GeoUtils.java`:** reduced duplicated spherical distance implementations **`3 → 1`** across `LocationSampleFilter`, `LocationSample`, and `PetrolStation` using named constants (`EARTH_RADIUS_KM = 6371.0`, `METERS_PER_KM = 1000.0`), covered by `5` pure-JVM tests in `GeoUtilsTest`.
    3. **`a89698b` — Replace String Chain with `TripFilterPreset` Enum in `TripRepository.resolveFilterRangeMillis(...)`:** method shrunk from `55` lines / `CC = 16` (with silent `catch (RuntimeException ignored)`) → **`19` lines**, `TripRepository` highest method CC **`16 → 9`** (total class CC `103 → 98`), silent catch replaced with `DateTimeException` + `PitStopLogger.warn(...)`, covered by `12` pure-JVM tests in `TripFilterRangeTest`.
    - Cumulative Phase C totals: Checkstyle warnings `94 → 91` (`0` errors), PMD `173 → 170`, SpotBugs `97 → 97` (`0` on refactored targets).

### 7. CI/CD & Javadoc Enforcement
- [ ] **Q:** What gates run automatically in CI, and how did you adapt release packaging for Android?
  - **Evidence:**
    - `.github/workflows/android-ci.yml`: runs `./gradlew testDebugUnitTest jacocoTestReport jacocoCoreCoverageVerification staticAnalysis assembleDebug` on pushes and PRs targeting `integration/progressive-import`, using safe reserved `.invalid` URLs and dummy placeholder tokens (`AI_BACKEND_*`) so no secrets enter CI APKs.
    - `jacocoCoreCoverageVerification` enforces **>= 70% core business-logic LINE coverage** (final tagged run: **`82.68%`**, `5,294 / 6,403`).
    - Main CI Run #17 passed `verifyJavadocCompleteness` (0 violations across 259 public types) and `generateDebugJavadoc` (305 HTML API files) and uploaded `pitstop-pro-javadoc`.
    - **Release evidence:** [Main Android CI Run #17](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51089428056) and [Release Run #1](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51092684061) completed successfully for v1.0.0.
    - **Post-PR #21 main closeout validation:** [Android CI Run #23](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51113294755) passed on `130ec284ccb602bbae893b4cd5e65d8d7b8b87b8`, including tests, core coverage gate, static-analysis execution, Javadoc generation, debug APK packaging, and artifact uploads.
    - `.github/workflows/release.yml`: publishes the Android debug-signed APK, unsigned R8 release APK and `SHA256SUMS.txt`. Tag `v1.0.0` and the GitHub Release are published; no desktop JAR is required for the accepted Android project.
