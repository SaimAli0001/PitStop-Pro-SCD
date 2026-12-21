# PitStop Pro SCD — Final Project Report

**Course:** SE321 — Software Construction & Development (Fall 2026)
**Program:** BS Software Engineering, 5th Semester — Air University Islamabad
**Submitted to:** Ma’am Hina Khan
**Repository:** [SaimAli0001/PitStop-Pro-SCD](https://github.com/SaimAli0001/PitStop-Pro-SCD) (`integration/progressive-import` baseline `1a3db08`, Phase E delivery branch `feature/scd-phase-e-delivery`)
**Team Members:** Muhammad Saim Ali (`242288`) · Yumna Sajal (`242250`) · Muhammad Asif Jan (`242256`)
**Report Date:** 21 December 2026

---

## 1. Introduction and Project Overview

Private vehicle owners commonly scatter trip distances, refuelling receipts, maintenance reminders, and workshop invoices across notes, memory, and paper slips. That fragmentation makes it difficult to anticipate overdue servicing, verify real fuel economy, or track running costs consistently across multiple vehicles.

**PitStop Pro SCD** addresses this problem as a local-first Android application that unifies vehicle profiles, phone-based GPS trip estimation, user-confirmed fuel logging, configurable maintenance alerts, expense analytics, on-device receipt OCR, and optional AI vehicle-care guidance — with **no account requirement** and full offline usability for core records.

### 1.1 Objectives and Scope

The project delivers five functional modules aligned to the SE321 coursework progression (Phases A–E):

1. **Vehicle Management & Archiving (Module 1):** Multi-vehicle registration, active vehicle switching, manual odometer corrections with audit records, soft archiving, restoration, and permanent cascade deletion.
2. **Trip Tracking & GPS (Module 2):** Opt-in automatic driving detection, foreground tracking notification, multi-vehicle confirmation, filtered GPS sampling, manual trip fallback, date-range filtering, and geographic route plotting.
3. **Fuel, Stations & Receipt OCR (Module 3):** Paired transactional fuel/expense entries, petrol-station dwell prompts (`Yes` / `No` / `Later`), Pakistan fuel-price retrieval with manual override, full-tank-to-full-tank economy calculation, fuel deletion with odometer recalculation, and draft-review-confirm receipt OCR.
4. **Maintenance Management (Module 4):** Kilometre, calendar-day, and combined service intervals; four lifecycle states (`NOT_CONFIGURED`, `ON_TRACK`, `DUE_SOON`, `OVERDUE`); service logging with optional linked expense; periodic background alerts; snooze and dismiss controls.
5. **Final Hub, Backup & AI Assistant (Module 5):** Unified Room database (`12` entities, `8` DAOs), lossless JSON SAF ZIP backup/restore, streaming RFC-4180 CSV export-only ledgers, and an optional Retrofit client targeting a separately hosted FastAPI/Cohere AI backend.

### 1.2 Verified Platform and Technology Stack

*Table 1 — Verified Android toolchain, runtime dependencies, and engineering tooling (`gradle/libs.versions.toml`, `app/build.gradle.kts`).*

| Layer | Technology / Library | Version | Role in PitStop Pro SCD |
|---|---|---|---|
| Language & Toolchains | Java (source/target) / JDK (test & Javadoc) | `11` / `21` | Production Android code compiled to Java 11 bytecode; tests and Javadoc run on JDK 21 |
| Build & SDK | Gradle / AGP / `minSdk` / `compileSdk` & `targetSdk` | `9.6.0` / `9.5.3` / `26` / `37` | Configuration-cache-enabled build with Room schema export |
| UI & Lifecycle | AppCompat / Material / ConstraintLayout / LiveData | `1.8.0` / `1.14.0` / `2.2.2` / `2.8.7` | Activities, Fragments, XML layouts, and reactive tracking updates |
| Persistence | Room SQLite (`room-runtime`, `room-compiler`) | `2.7.1` | Single local source of truth (`pitstop_pro.db`, schema `v1`) |
| Location & Background | Play Services Location / WorkManager | `21.3.0` / `2.10.0` | `FusedLocationProviderClient`, Activity Transitions, maintenance alert worker |
| Maps & Stations | MapLibre Native / OpenFreeMap / OSM Overpass | `13.8.0` | API-key-free geographic route maps and station lookup with offline fallback |
| Fuel Prices & OCR | Eklitre HTTP Provider / ML Kit Text Recognition | — / `16.0.1` | Cached fuel price lookup (6h TTL) and on-device receipt OCR |
| Networking & JSON | Retrofit / OkHttp / Gson | `2.11.0` / `4.12.0` / `2.11.0` | External AI backend client, Overpass/Eklitre HTTP, backup JSON serialization |
| Testing & Quality | JUnit / Robolectric / JaCoCo | `4.13.2` / `4.14.1` / `0.8.16` | JVM/Android simulation unit tests and line/branch coverage |
| Static Analysis & Docs | Checkstyle / PMD / SpotBugs / Javadoc | `14.5.0` / `7.24.0` / `4.10.5` / JDK `21` | Quality checks, public-API Javadoc completeness gate, HTML API docs |

> **Scope clarification:** The FastAPI/Cohere AI service is maintained **separately** from this Android repository; core local workflows remain operational when the backend or internet is unavailable. Map rendering uses **MapLibre Native + OpenFreeMap** rather than Google Maps SDK or Google Places API.

---

## 2. System Design and Architecture

PitStop Pro SCD comprises **`168` production Java files** and **`37` unit-test Java files**, organized around the **Entity–Boundary–Control (EBC)** architectural style required by SCD Assignment 03 and automatically enforced by `ScdArchitectureComplianceTest` (`7/7` passing).

```mermaid
flowchart LR
    U["User / Android OS"] --> B["Boundary Layer<br/>(boundary/, view/, adapter/)"]
    B --> C["Control Layer<br/>(control/ controllers & engines)"]
    C --> R["Repository & Persistence Layer<br/>(data/repository/, backup/, mapper/)"]
    R --> DB["Room SQLite (pitstop_pro.db)<br/>8 DAOs · 12 Entities"]
    C --> E["Pure Domain Entities<br/>(entity/)"]
    C --> S["Android & External Services<br/>(service/, data/remote/)"]
    S --> EXT["GPS / Activity Rec. / ML Kit<br/>MapLibre / Overpass / Eklitre / AI API"]
```

*Figure 1 — PitStop Pro SCD Entity–Boundary–Control (EBC) architecture and persistence/integration data flow.*

### 2.1 Package Organization and Layer Boundaries

*Table 2 — Production package structure and architectural responsibilities (`app/src/main/java/com/example/pitstoppro/`).*

| Package | Responsibility | Key Types |
|---|---|---|
| `entity/` | Pure domain models and enums (zero Android UI/Room imports) | `Vehicle`, `Trip`, `LocationSample`, abstract `Expense`, `FuelRecord`, `ServiceRecord`, `GeneralExpense`, `MaintenanceItem`, `ReceiptData`, `DiagnosticSession`, `Reminder`, `PetrolStation` |
| `boundary/` & `boundary/view/` | 7 SCD Boundary Activities, supporting screens, Fragments, custom chart/map views | `DashboardActivity`, `VehicleActivity`, `TripActivity`, `FuelActivity`, `MaintenanceActivity`, `ExpenseActivity`, `AssistantActivity`, `SettingsActivity`, `PitStopRouteMapView`, `MonthlySpendingChartView` |
| `adapter/` | 12 `RecyclerView` adapters binding domain models to scrolling lists | `VehicleGarageAdapter`, `TripHistoryAdapter`, `FuelRecordAdapter`, `MaintenanceListAdapter`, `ExpenseAdapter`, `AssistantChatAdapter`, etc. |
| `control/` | Workflow orchestration, validation, and pure calculation/detection engines | 7 SCD controllers + `SettingsController`, `FuelEconomyCalculator`, `OdometerRecalculationEngine`, `AutoDriveDetector`, `StationDwellDetector`, `LocationSampleFilter`, `TrackingStateMachine` |
| `data/` | Persistence, mapping, backup/CSV codecs, and remote API adapters | `PitStopDatabase`, 8 DAOs, 12 `@Entity` tables, `EntityMapper`, 9 repositories (incl. `AppDataRepository`), `BackupExportManager`, `BackupImportManager`, `CsvRecordCodec`, `AiApiClient`, `EklitreFuelPriceProvider` |
| `exception/` | Typed unchecked exception hierarchy | `PitStopException`, `ValidationException`, `BackupPersistenceException` |
| `service/` | Android foreground service, receivers, worker, OCR, Overpass, notifications | `TripTrackingService`, `ActivityTransitionManager`, `AppLifecycleQuiesceCoordinator`, `MaintenanceAlertWorker`, `NotificationHelper`, `OverpassStationLookupProvider`, `ReceiptOcrProcessor` |
| `utils/` | Cross-cutting pure-Java and Android-safe utilities | `GeoUtils`, `FormatUtils`, `PitStopLogger`, `ImageLoadUtils`, `MainThreadHelper`, `TripSourceFormatter` |

Boundary classes hold **zero references** to `data.*`, `PitStopDatabase`, `RepositoryProvider`, or DAOs; Control classes hold **zero references** to Android UI widgets, Room entities, DAOs, or backup managers. `EntityMapper` translates between persistence `@Entity` rows and pure domain models so SQLite schema details never leak into UI screens.

### 2.2 Persistence, Transactions, and External AI Integration

- **Room SQLite (`v1`, exported schema `app/schemas/.../1.json`):** `PitStopDatabase` enables foreign-key constraints in `onOpen(...)`, forbids main-thread queries and destructive migrations, and serializes reads/writes/transactions on a single-threaded `DB_EXECUTOR`.
- **Backup & Export:** `BackupExportManager` / `BackupImportManager` package all 12 tables, preferences, `vehicle_photos/`, and `receipts/` into a Storage Access Framework (SAF) ZIP archive with pre-restore snapshots and atomic Room replacement. `CsvRecordCodec` streams RFC-4180 CSV fuel and expense ledgers as export-only spreadsheet views because CSV omits relational IDs (`stationId`, `receiptId`, `receiptUri`) and `Expense` subtype identity.
- **External AI Backend:** `AiApiClient` attaches `Authorization: Bearer <token>` via an OkHttp interceptor using `BuildConfig.AI_BACKEND_BASE_URL` and `BuildConfig.AI_BACKEND_ACCESS_TOKEN`. `VehicleContextBuilder` strips precise GPS coordinates and personally identifiable fields before transmitting context.

---

## 3. Design Patterns and Specifications

### 3.1 Verified Design Patterns

Rather than claiming patterns superficially, [docs/phase-a/patterns.md](phase-a/patterns.md) distinguishes genuine GoF/architectural implementations from structural similarities (for example, classifying `RepositoryProvider` strictly as a Service Locator / Repository Registry rather than a GoF Facade, and OkHttp's `Interceptor` as a Chain of Responsibility rather than a Decorator).

*Table 3 — Design patterns genuinely implemented in PitStop Pro SCD (`docs/phase-a/patterns.md`).*

| Pattern | Collaborating Classes | Problem Solved |
|---|---|---|
| **EBC / MVC** | `entity/`, `boundary/`, `control/` | Decouples UI, business rules, and persistence; verified by `ScdArchitectureComplianceTest` |
| **Repository** | 9 repositories under `data/repository/` (incl. `AppDataRepository`) | Abstracts Room DAOs, `SharedPreferences`, media files, ZIP backup, and CSV codecs |
| **Strategy** | `StationLookupProvider` (`Overpass*` / `Local*`); `FuelPriceProvider`; `FuelPriceCache` | Swaps live HTTP providers and offline/test implementations without changing callers |
| **Observer** | `TripTrackingService.getLiveState()` → `LiveData<LiveTrackingState>` → `TripsFragment` | Reactive UI tracking updates without polling or tight service coupling |
| **Singleton** | `PitStopDatabase`, `AiApiClient`, `RepositoryProvider`, `MockDataProvider` | Single shared database handle, Retrofit client, and repository registry per process |
| **Adapter** | 12 `RecyclerView.Adapter` implementations in `adapter/` | Adapts domain entities to Android `ViewHolder` rows without UI code in entities |
| **Static Factory** | `EntityMapper.toDomain/toEntity`, `AiApiClient.create*`, `RecalculationResult.success/unsafe` | Encapsulates complex construction, validation defaults, and layer translation |

### 3.2 Method Contracts, Error Handling, and Logging

Five critical methods enforce explicit runtime contracts documented in [docs/phase-a/specifications.md](phase-a/specifications.md):

1. **`FuelController.requireValidFuelEntry(...)`:** Enforces finite `amountPkr > 0`, finite `pricePerLitre > 0`, finite `odometerKm >= 0`, rounded `litres > 0`, and full-tank baseline ordering; throws `ValidationException` with the failing `fieldName`.
2. **`FuelEconomyCalculator.recalculateForVehicle(List<FuelRecord>)`:** Never mutates input order, deduplicates `expenseId` via `LinkedHashMap`, ignores partial fills prior to the first full-tank baseline, and safely returns finite `averageEconomyKmL >= 0.0` on malformed inputs.
3. **`OdometerRecalculationEngine.recalculateOrThrow(...)`:** Validates finite non-negative anchor/trip/adjustment values, orders events deterministically by `(eventTimeMs, kindOrder, rowId)`, and throws `ValidationException` on contract violations.
4. **`BackupImportManager.restoreStagedBackupInternal(...)`:** Acquires `RESTORE_IN_PROGRESS` (`AtomicBoolean`) and `AppLifecycleQuiesceCoordinator` before mutating Room; never deletes media referenced by committed rows or when reference lookup returns `null` (unknown DB state); releases locks/tokens in nested `try/finally` blocks.
5. **`CsvRecordCodec` writers & parsers:** Rejects unquoted inner quotes, trailing characters after closing quotes, header/column mismatches, and invalid fuel/expense numeric bounds, wrapping I/O failures in `BackupPersistenceException` with `Phase.CSV_EXPORT` / `CSV_IMPORT`.

All custom exceptions inherit from `PitStopException` (`errorCode: String`) under `exception/`. During Phase A, all **25 previously empty/silent `catch` blocks** were eliminated (`25 → 0`) and routed through `PitStopLogger` (Android-safe logger that degrades cleanly in pure-JVM tests and prohibits logging API keys, tokens, receipts, or precise coordinates).

### 3.3 Concurrency and Lifecycle Coordination

All Room operations are serialized on `PitStopDatabase.DB_EXECUTOR`. To eliminate stale background writes during **Clear Data** or **Backup Restore**, `AppLifecycleQuiesceCoordinator` maintains `ACTIVE_QUIESCE_COUNT` (`AtomicInteger`) and a monotonically increasing `LIFECYCLE_GENERATION` (`AtomicLong`). Asynchronous tracking callbacks, `ActivityTransitionManager` registrations, `AutoTripPromptReceiver` / `StationPromptActionReceiver` intents, Overpass lookups, and maintenance evaluations capture the generation at entry and abort cleanly if the lifecycle generation advanced before execution.

---

## 4. Testing Strategy and Results

Automated verification combines **JUnit `4.13.2`** pure-JVM tests with **Robolectric `4.14.1`** Android-context integration tests (`@Config(sdk = 34)` and isolated in-memory Room resets between every test). Techniques documented in [docs/phase-b/test-techniques.md](phase-b/test-techniques.md) cover **equivalence partitioning**, **exact boundary-value analysis** (`n - 1`, `n`, `n + 1` checks on `FormatUtils`, `MaintenanceItem`, `AutoDriveDetector`, `StationDwellDetector`, `FuelController`, `VehicleController`, and `AIAdvisorController`), **black-box specification tests**, **white-box branch/concurrency tests**, and **contract exception tests**.

### 4.1 Testing and JaCoCo Coverage Progression

*Table 4 — Historical baseline through latest verified unit-test and JaCoCo `0.8.16` coverage metrics (`docs/phase-b/coverage-report.md` and live XML reports at `HEAD`).*

| Milestone | Suites / Tests | Core LINE | Core BRANCH | Full App LINE | Full App BRANCH | Service LINE |
|---|---:|---:|---:|---:|---:|---:|
| Phase B Baseline (`09ac9a8` + `1b63c2f`, historical) | `29 / 160` | `68.13%` (`4,287/6,292`) | `48.04%` (`1,937/4,032`) | `50.52%` | `36.76%` | `26.91%` |
| End of Phase B (`4837306`, historical) | `35 / 208` | `82.02%` (`5,167/6,300`) | `58.40%` (`2,364/4,048`) | `57.09%` | `42.45%` | `26.91%` |
| Phase C & D Baseline (`a89698b` / `1a3db08`, historical) | `37 / 225` | `82.32%` (`5,214/6,334`) | `58.68%` (`2,372/4,042`) | `57.19%` | `42.59%` | `26.41%` |
| **Latest Verified (`feature/scd-phase-e-delivery`)** | **`37 / 225`** | **`82.32%`** (`5,214/6,334`) | **`58.68%`** (`2,372/4,042`) | **`57.19%`** (`7,885/13,788`) | **`42.59%`** (`3,237/7,600`) | **`26.41%`** (`636/2,408`) |

Core-logic coverage includes all eight business/data packages (`control`, `entity`, `exception`, `data/backup`, `data/mapper`, `data/repository`, `data/remote`, `utils`), excluding only generated Android/Room/test classes (`R`, `BuildConfig`, `Manifest`, `*_Impl`, `*Test*`). At **82.32% line coverage**, core logic exceeds the SE321 **70%** target by **+12.32 percentage points**. Visual PDF snapshots are archived under `docs/phase-b/coverage/`.

### 4.2 TDD Evidence and Defect Log

As documented honestly in [docs/phase-b/tdd-evidence.md](phase-b/tdd-evidence.md), pre-Phase-B stabilization commits combined tests and fixes in single commits (`test-with-fix`), whereas Phase B executed **three authentic Red → Green TDD cycles** with separate failing `test:` and passing `fix:` commits.

*Table 5 — Verified defects (`DEF-001`–`DEF-007`) and Phase B TDD cycles (`docs/phase-b/defect-log.md`, `tdd-evidence.md`).*

| ID | Severity | Defect Summary | Evidence / Commit(s) |
|---|---|---|---|
| `DEF-001` | High | Duplicate maintenance notification dispatch per evaluation cycle | `MaintenanceNotificationDispatchTest` · `76edca9` (test-with-fix) |
| `DEF-002` | Critical | Backup restore media cleanup risk on post-commit error or failed DB lookup | `BackupImportMediaSafetyTest` · `24521dd` (test-with-fix) |
| `DEF-003` | High | Stale tracking/callbacks writing after Clear Data or Backup Restore | `ResetRestoreLifecycleTest` · `ce7e251` (test-with-fix) |
| `DEF-004` | Medium | 25 empty catches, non-finite fuel economy, malformed CSV quotes | `ScdPhaseAComplianceTest` · `3454e2c` (test-with-fix) |
| `DEF-005` | Medium | `FuelController.calculateLitres` threw `NumberFormatException` on `NaN`/`Infinity` | **TDD Cycle 1:** RED `a4a9a0b` → GREEN `7631488` |
| `DEF-006` | Medium | Non-finite odometers bypassed `< 0` guards in `Vehicle`/`Controller`/`Repository` | **TDD Cycle 2:** RED `8d120a6` → GREEN `d54e586` |
| `DEF-007` | Medium | `VehicleRepository.updateVehicleSync` hit SQLite `NOT NULL` constraint on `NaN` | **TDD Cycle 3:** RED `917597f` → GREEN `d2395a9` |

### 4.3 What Testing Metrics Establish and Their Limitations

High core-logic coverage confirms strong regression protection over financial calculations, validation rules, backup rollback, lifecycle quiescing, and mapping. However, unit tests cannot replace physical-device testing for GPS drift, OEM battery optimization, Play Services `ActivityRecognition` latency, or live ML Kit camera capture (`TripTrackingService` line coverage is `3.85%` in Robolectric due to Play Services coupling, and `connectedDebugAndroidTest` is intentionally excluded from automated CI).

---

## 5. Static Analysis and Refactoring

Phase C integrated **Checkstyle `14.5.0`**, **PMD `7.24.0`**, and **SpotBugs `4.10.5`** (plugin `6.5.15`) alongside Android Lint into `app/build.gradle.kts` (`staticAnalysis` umbrella task, configuration-cache safe), using explicit exclusions only for generated artifacts (`R`, `BuildConfig`, `Manifest`, `*_Impl`), reflection-populated Room/DTO unread-field warnings, and `EI_EXPOSE_REP`/`EI_EXPOSE_REP2` (documented transparently in [docs/phase-c/static-analysis-report.md](phase-c/static-analysis-report.md)).

### 5.1 Before and After Metrics

*Table 6 — Static-analysis, size, duplication, and Javadoc-gate comparison (`docs/phase-c/before-after-metrics.md` and latest `HEAD`).*

| Metric | Phase C Baseline (`4b8a0ac`/`61920f0`) | Post-Phase C (`a89698b`) | Latest (`HEAD`) | Net Change |
|---|---:|---:|---:|---:|
| Checkstyle warnings (`errors`) | `94` (`0`) | `91` (`0`) | **`91` (`0`)** | `-3` warnings |
| PMD violations (`P1 / P3`) | `173` (`6 / 167`) | `170` (`6 / 164`) | **`170` (`6 / 164`)** | `-3` P3 |
| SpotBugs findings | `97` | `97` | **`97`** (`0` on refactored targets) | `0` |
| Android Lint code errors (`warnings`) | `0` (`654`) | `0` (`654`) | `0` (`654`)* | `0` |
| Longest core-logic method (non-empty) | `147` lines (`validatePayloadIntegrityAndMedia`) | `145` lines (`restoreStagedBackupInternal`) | `145` lines | `-2` lines |
| Duplicated-code clusters (occurrences) | `2` (`7`) | `1` (`4`) | **`1` (`4`)** | `-1` cluster (`-3`) |
| Public Javadoc AST missing (`Phase E`) | `1,167` (`42` types, `1,125` methods)** | — | **`0` violations** | `-1,167` |

*Note (\*): Commit `61920f0` fixed the single genuine Android Lint `MissingPermission` code error in `ActivityTransitionManager.unregister`. One non-code `PropertyEscape` error remains in gitignored `local.properties:1` (machine-local SDK path separator). Note (\*\*): Measured at Phase E Step 1 baseline `a3fc691`.*

### 5.2 Three Isolated Refactorings

*Table 7 — Summary of the three Phase C behavior-preserving refactorings (`docs/phase-c/refactoring-report.md`).*

| # | Commit | Smell & Target | Technique & Result | Verification |
|---|---|---|---|---|
| **1** | `5a8cf85` | Long method & high CC in `BackupImportManager.validatePayloadIntegrityAndMedia` (`147` non-empty lines, CC `89`, NCSS `97`) | **Extract Method:** decomposed into a `19`-line coordinator (`L731–L749`), 12 per-table helpers (`L752–L985`), and shared `validateMediaReference` (`L988–L999`). Eliminated Checkstyle & PMD violations on the method. | Existing backup, media-safety, Phase A, lifecycle & EBC suites passing |
| **2** | `f3d51fa` | Triplicated Haversine math & magic literals (`6371.0`/`6371000.0`) across `LocationSampleFilter`, `LocationSample`, `PetrolStation` | **Extract Utility Class + Replace Magic Number:** created pure-Java `utils/GeoUtils` (`EARTH_RADIUS_KM = 6371.0`, `METERS_PER_KM = 1000.0`, clamped `[0, 1]` term); delegated all 3 callers (`3 → 1` implementations). | `+5` new tests in `GeoUtilsTest`; `0` Checkstyle/PMD/SpotBugs hits on `GeoUtils` |
| **3** | `a89698b` | Chained string conditionals (`55` lines, CC `16`) & silent `catch (RuntimeException ignored)` in `TripRepository.resolveFilterRangeMillis` | **Replace Conditional Chain with Enum + Extract Method + Logging:** introduced private `TripFilterPreset` enum (`L617–L673`), `parseCustomRangeMillis` (`L594–L615`), and `DateTimeException` + `PitStopLogger.warn`. Class total CC `103 (max 16) → 98 (max 9)`. | `+12` new tests in `TripFilterRangeTest`; CC violation eliminated |

### 5.3 Intentionally Retained Findings and Deferred Debt

PitStop Pro SCD is **not** claimed to be free of code smells. All six PMD Priority 1 `ReturnEmptyCollectionRatherThanNull` findings are **intentionally retained**: `BackupImportManager.safeCollectCommittedMediaPaths` (`L1076, L1104`) returns `null` to distinguish unknown DB state from verified zero references (preventing user media deletion), and `TripRepository.resolveFilterRangeMillis` / `parseCustomRangeMillis` (`L577, L585, L598, L613`) return `long[]` (not a Collection) where `null` denotes "All / no date filter / invalid input". Deferred debt recorded in [docs/phase-c/code-smell-register.md](phase-c/code-smell-register.md) includes SpotBugs `MT_CORRECTNESS` findings (`65`, mostly non-atomic 64-bit primitives in `TripTrackingService`), `61` PMD `ExcessiveParameterList` hits, `4` duplicated maintenance due-date expressions (`CS-005`), `PitStopRouteMapView` rank-6 nullability warnings (`CS-007`), `3` unused imports (`CS-010`), static `DecimalFormat` in `FormatUtils` (`CS-004`), and large UI/service methods (`FuelActivity.onCreate` `179` lines, `restoreStagedBackupInternal` `145` lines).

---

## 6. CI/CD and Release Engineering

Phase D established automated GitHub Actions pipelines using least-privilege permissions, configuration-cache-safe backend env-var fallbacks (`local.properties → providers.environmentVariable → defaults`), executable `gradlew` (`100755`, `7c4dcdc`), and Temurin JDK 21 + Android SDK 37 (`platforms;android-37.0`, `build-tools;36.0.0`).

```mermaid
flowchart TD
    P["Push (integration/main/feature/release)<br/>or PR (integration/main) or manual"] --> CI["android-ci.yml (contents: read)"]
    CI --> S1["Checkout v7 · JDK 21 · SDK 37 · Gradle Cache"]
    S1 --> S2["testDebugUnitTest · jacocoTestReport<br/>jacocoCoreCoverageVerification (>=70%)<br/>staticAnalysis · verifyJavadocCompleteness<br/>generateDebugJavadoc · assembleDebug"]
    S2 --> S3["Summary & 0 Checkstyle Errors"]
    S3 --> A1["pitstop-pro-debug-apk (30d)<br/>pitstop-pro-javadoc (14d)<br/>pitstop-pro-quality-reports (14d)"]
    TAG["Tag push v*.*.*"] --> REL["release.yml (contents: write)"]
    REL --> R1["Same gates + assembleRelease<br/>SHA256SUMS.txt + GitHub Release"]
```

*Figure 2 — GitHub Actions Android CI and tag-triggered release pipeline (verified remotely in Phase D Run #3 and Phase E Run #7).*

### 6.1 Quality Gates, Artifacts, and Live CI Evidence

*Table 8 — Automated CI/CD quality gates and artifacts (`.github/workflows/android-ci.yml`, `release.yml`).*

| Gate / Artifact | Enforcement / Retention | Verified Status |
|---|---|---|
| `testDebugUnitTest` | Hard fail on any failure/error | **Passed** remotely (Run #3 & Run #7); local count: `37 / 225` passing |
| `jacocoCoreCoverageVerification` | Hard fail if core `LINE` ratio `< 0.70` | **Passed** remotely (Run #3 & Run #7); local ratio: `82.32%` core line |
| `staticAnalysis` + Checkstyle errors | Tasks must run; hard fail if Checkstyle errors `> 0` | **Passed** remotely (Run #3 & Run #7); local: `0` errors, `91` warnings |
| `verifyJavadocCompleteness` & `generateDebugJavadoc` | Hard fail on missing public type/ctor/method or doclint error | **Passed** remotely (**Phase E Run #7**); local: `0` violations, `294` HTML pages |
| `pitstop-pro-debug-apk` | Uploaded on success (`30` days) | **Confirmed uploaded** in Phase E Run #7 (also configured in Run #3) |
| `pitstop-pro-quality-reports` | Uploaded `if: always()` (`14` days) | **Confirmed uploaded** in Phase E Run #7 (also configured in Run #3) |
| `pitstop-pro-javadoc` | Uploaded on success (`14` days) | **Confirmed uploaded** in Phase E Run #7 |

**Verified live GitHub Actions runs (distinct Phase D and Phase E milestones):**
- **Phase D — Android CI Run #3:** [actions/runs/50754864415](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/50754864415) passed on PR #13 prior to merge into `integration/progressive-import` (`1a3db08`).
- **Phase E — Android CI Run #7:** [actions/runs/50766413211](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/50766413211) passed on PR #14 (`feature/scd-phase-e-delivery`, commit `ecc1d26b88bbe61a35f5c8d47c69580c0b187b5f`). All steps passed, including unit tests, coverage gate, static analysis, `verifyJavadocCompleteness`, `generateDebugJavadoc`, `assembleDebug`, and artifact uploads. Confirmed remote artifacts: `pitstop-pro-debug-apk`, `pitstop-pro-javadoc`, and `pitstop-pro-quality-reports`.

*(Note: exact numeric counts listed in Table 8 and Sections 4–5 remain **local verification measurements**. Raw GitHub Actions web logs and downloadable artifact zip contents cannot be fetched unauthenticated from this local shell because the repository is private.)*

**Security posture:** Real AI backend tokens are never committed or injected into CI jobs; both workflows pass reserved `.invalid` HTTPS URLs and dummy placeholder tokens (`https://ci.example.invalid/`, `ci-test-placeholder-token`, `https://release.example.invalid/`, `ci-release-placeholder-token`) so downloadable APKs never leak production credentials.

### 6.2 Release Adaptation (APK vs. Executable JAR) and Current Release Status

The SE321 handout specifies an executable JAR artifact, a `v1.0.0` tag, and a GitHub Release. Because **PitStop Pro is a native Android application**, it cannot produce a standalone desktop executable JAR (`java -jar`). The equivalent distributable deliverable is an **Android Package (APK)** — preferred over an Android App Bundle (AAB) for direct academic sideloading and evaluation. `.github/workflows/release.yml` packages:
- `pitstop-pro-<tag>-debug.apk` — installable debug-signed APK (verified locally: `102,890,308` bytes, `98.12 MB`).
- `pitstop-pro-<tag>-release-unsigned.apk` — unsigned R8-optimized release APK (verified locally: `97,596,262` bytes, `93.08 MB`; requires external signing before device installation).
- `SHA256SUMS.txt` — checksum manifest for asset verification.

No release signing keystore is committed (`*.jks`, `*.keystore`, `*.p12`, `secrets.properties`, and `local.properties` are gitignored). **Explicit disclosure:** As of this report, **`versionCode = 1` and `versionName = "1.0"`**, and **neither the `v1.0.0` Git tag nor the GitHub Release has been created yet**; both will be executed after Phase E merges into `integration/progressive-import` following [docs/phase-d/release-process.md](phase-d/release-process.md).

---

## 7. Individual Contributions

All attribution below is derived strictly from verified Git commit authorship and merged pull requests on `integration/progressive-import` (`1a3db08`: `51` total commits = `38` non-merge + `13` PR merges) plus subsequent Phase E commits on `feature/scd-phase-e-delivery`.

*Table 9 — Git-verified individual contributions and merged PRs (`SaimAli0001/PitStop-Pro-SCD`).*

| Team Member (ID) | Commits on `1a3db08` (Non-Merge / Merge) | Verified Contributions & Merged PRs |
|---|---|---|
| **Muhammad Saim Ali** (`242288`) | `44` (`35` / `9`) + Phase E commits | Initial commit & foundation (`5923817`, `aa4a538`, PR #1); Vehicle Management (Module 1, `05634be`, PR #2); Trip Tracking & GPS (Module 2, `998384b`, PR #3); Maintenance alert fix (`76edca9`, PR #7); Phases A, B (incl. 3 TDD cycles & JaCoCo), C (static analysis + 3 refactorings `5a8cf85`, `f3d51fa`, `a89698b`), D (CI/CD workflows & SDK fix `a584aef`, PR #13); Phase E Javadoc completeness gate, README, user guide & final report. |
| **Yumna Sajal** (`242250`) | `4` (`2` / `2`) | Fuel, Expenses, Petrol Stations & Receipt OCR (Module 3, `53dddc5`, PR #4 merge `e2c1e43`); Maintenance Management (Module 4, `c16f56b`, merged via PR #5); backup media-safety fix integration (PR #8 merge `54a4be5`). |
| **Muhammad Asif Jan** (`242256`)* | `3` (`1` / `2`) | Final Hub & AI Care Assistant integration (Module 5, `356a174`, PR #6 merge `8adc38d`); reset/restore lifecycle stabilization integration (PR #9 merge `6764892`). |

*Note (\*): Git commits appear under author names `Asif` and `Asif Khattak` sharing the same email (`asif.codespace@gmail.com`).*

**Shared work & evidence boundary:** Architectural compliance rules, Room schema integrity, regression fixes (`DEF-001`–`DEF-003`), and documentation cross-checks benefited from progressive PR integration across the shared `integration/progressive-import` branch. Local Git objects do **not** store GitHub web PR approval statuses or inline review comments, and no fabricated contribution percentages are assigned here.

---

## 8. Lessons Learned, Limitations, and Future Improvements

### 8.1 Key Lessons Learned

- **Architecture rules enforced by tests stay clean:** `ScdArchitectureComplianceTest` prevented accidental UI-to-DAO coupling across progressive module imports.
- **TDD catches subtle numeric edge cases:** All three Phase B Red → Green cycles exposed non-finite (`NaN`/`Infinity`) bugs that bypassed ordinary `<= 0` checks.
- **CI catches platform assumptions early:** Linux runners immediately caught non-executable `gradlew` (`100644`) and multiline `setup-android` package inputs, and revealed why `BuildConfig` secrets must never be baked into uploaded APK artifacts.
- **Honest metrics outperform inflated targets:** Keeping `-Xdoclint:all,-missing` paired with a strict Checkstyle AST completeness gate gave enforceable 100% public type/constructor/method Javadoc coverage without forcing noise comments onto 625 Room/DTO fields.

### 8.2 Current Limitations and Realistic Future Work

- **Platform & external dependencies:** Core records are offline-first, but the AI Care Assistant depends on a separately hosted FastAPI/Cohere backend, and map tiles/Overpass lookups require internet connectivity.
- **Release signing & testing gaps:** Release APKs are currently unsigned; `TripTrackingService` concurrency findings (`65` SpotBugs `MT_CORRECTNESS` hits) and UI/service method lengths remain deferred because modifying the foreground GPS service requires systematic physical-device testing.
- **Future improvements:** (1) Configure secret-driven release keystore signing in `release.yml`; (2) refactor `TripTrackingService` shared primitives using atomic/synchronized state holders and extract UI screen coordinators; (3) deduplicate maintenance due-date math (`CS-005`) into a shared utility; (4) introduce parameter objects for high-arity repository/controller methods (`CS-006`); and (5) expand instrumented tests on a physical Android test matrix.

---

## 9. Conclusion

PitStop Pro SCD delivers a working, local-first Android vehicle-ownership companion that satisfies the core SE321 engineering progression across Phases A–E: clean **EBC architecture** with seven verified design patterns, explicit runtime contracts and typed exceptions, **`37` passing test suites (`225` tests, local)** with **`82.32%` core-logic line coverage (local)**, automated **Checkstyle / PMD / SpotBugs** static analysis with three isolated behavior-preserving refactorings, **`0` missing public types/constructors/methods (local)** under a strict AST Javadoc gate with `294` generated HTML API pages, and automated **GitHub Actions CI/CD** verified remotely on **Phase D Run #3 (`#50754864415`)** and **Phase E Run #7 (`#50766413211`, PR #14, `ecc1d26`)** with all three artifacts (`pitstop-pro-debug-apk`, `pitstop-pro-javadoc`, `pitstop-pro-quality-reports`) confirmed uploaded. Remaining limitations — external AI backend hosting, deferred concurrency/UI debt, APK-vs-JAR platform adaptation, and pending `v1.0.0` tagging/release — are disclosed transparently so the project can proceed cleanly to final viva evaluation and release publication.
