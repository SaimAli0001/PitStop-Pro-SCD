# PitStop Pro SCD — Phase C Code Smell Register

**Branch:** `feature/scd-phase-c-quality` (base `a1c6204`)  
This register catalogs verified code smells identified by Checkstyle `14.5.0`, PMD `7.24.0`, SpotBugs `4.10.5`, Android Lint, and targeted source inspection.

---

## 1. Selected Phase C Refactoring Targets (3 Distinct Smell Types)

Each target below will be refactored in its **own isolated `refactor:` commit** with before/after static-analysis and JaCoCo measurements in the next task.

| ID | Smell Category | Location (File & Method) | Baseline Metrics | Problem & Impact | Planned Minimal Refactoring | Protecting Tests |
|---|---|---|---|---|---|---|
| **CS-001** | **Long Method & Excessive Cyclomatic Complexity** | `data/backup/BackupImportManager.java:731-890` (`validatePayloadIntegrityAndMedia`) | Checkstyle `MethodLength` = **147** non-empty lines; PMD `NcssCount` = **97**, `CyclomaticComplexity` = **89** | Validates 12 database tables, all FK constraints, and 3 copy-pasted media-basename checks in one monolithic method. High cognitive load and change risk. | Extract cohesive private helpers (`validateVehiclesAndMedia`, `validateStationsAndTrips`, `validateReceiptsAndExpenses`, `validateFuelMaintenanceAndDiagnostics`, and shared `validateMediaReference`). | `BackupImportMediaSafetyTest` (9), `UiCleanupAndBackupImportTest` (5), `ScdPhaseAComplianceTest` (12), `ResetRestoreLifecycleTest` (10) |
| **CS-002** | **Duplicated Code & Magic Numbers** | `control/LocationSampleFilter.java:86-93`, `entity/LocationSample.java:37-45`, `entity/PetrolStation.java:19-26` | **3 identical Haversine implementations** with hardcoded `6371.0` / `6371000.0` literals | Spherical distance math is duplicated across `control` and `entity` packages; any fix or precision change must be repeated 3 times. | Extract `utils/GeoUtils.java` with named constants (`EARTH_RADIUS_KM`, `METERS_PER_KM`) and `haversineKm` / `haversineMeters`; delegate all 3 sites while preserving public APIs and EBC rules. | `TripTrackingLogicTest`, `ProvisionalTripBufferTest`, `OverpassStationLookupTest`, `DetectorBoundaryAndPartitionTest`, `EntityMapperComprehensiveTest` (+ add focused `GeoUtils` test) |
| **CS-003** | **Chained String Conditionals & Silent Exception Handling** | `data/repository/TripRepository.java:567-621` (`resolveFilterRangeMillis`) | PMD `CyclomaticComplexity` = **16**, **7 chained `if` branches**, silent `catch (RuntimeException ignored)` at `L615` | Mixes hardcoded preset labels (`"Today"`, `"Last 3/7/30/90 Days"`, `"This Month"`), day offsets, and custom-range parsing in one conditional chain, swallowing malformed date errors silently. | Extract private `TripFilterPreset` enum encapsulating aliases and start-date logic plus `parseCustomRangeMillis(String)` with `PitStopLogger.warn(...)` on malformed input. | `TripTrackingLogicTest.resolveFilterRangeMillis_handlesPresetsAndCustomRanges` (+ add preset/edge regression tests) |

---

## 2. Secondary / Deferred Findings (Recorded Transparently)

| ID | Smell / Bug Type | Location | Tool Signal | Status / Justification |
|---|---|---|---|---|
| **CS-004** | Thread-unsafe static `DecimalFormat` | `utils/FormatUtils.java:10-12` | Manual inspection (`DecimalFormat` is not thread-safe) | Deferred candidate — easy optional `ThreadLocal<DecimalFormat>` hardening commit |
| **CS-005** | Duplicated maintenance due-date math | `entity/MaintenanceItem.java:95-97,128-130`, `data/repository/MaintenanceRepository.java:103-105,130-132` | **4 duplicated sites** | Deferred — keep Phase C focused on 3 clean, distinct smell categories |
| **CS-006** | Long parameter lists (7–13 params) | `FuelRepository.saveFuelEntrySync` (12), `FuelController.validateAndSaveFuelEntryAsync` (12), `VehicleRepository.updateVehicleSync` (10), `DiagnosticRepository.saveSessionSync` (10) | PMD `ExcessiveParameterList` (**61** total hits) | Deferred — introducing request objects changes many cross-layer signatures; out of scope for minimal safe refactoring |
| **CS-007** | High-rank nullability findings | `boundary/view/PitStopRouteMapView.java:117,404,477` | SpotBugs **rank 6, conf 1** (`NP_NULL_ON_SOME_PATH`) | Deferred — inspect separately from the 3 core-logic refactorings |
| **CS-008** | Concurrency / non-atomic 64-bit primitive fields | `service/TripTrackingService.java` (multiple lines) | SpotBugs `AT_NONATOMIC_64BIT_PRIMITIVE` (**47**), `AT_STALE_THREAD_WRITE_OF_PRIMITIVE` (**14**) | Deferred — Android foreground location service (2,141 lines); splitting/locking requires dedicated device/service regression testing |
| **CS-009** | Singleton synchronization warnings | `data/repository/RepositoryProvider.java:74`, `data/MockDataProvider.java:42` | SpotBugs **rank 7** (`SING_SINGLETON_GETTER_NOT_SYNCHRONIZED`, `USO_UNSAFE_*`) | Deferred — safe for follow-up hardening; `RepositoryProvider.init` uses double-checked locking |
| **CS-010** | Unused imports (3 occurrences) | `SettingsActivity.java:13`, `TripHistoryActivity.java:27`, `MaintenanceRepository.java:22` | Checkstyle `UnusedImportsCheck` (3) | Low-risk cleanup candidate |
| **CS-011** | Large UI / Service classes | `TripTrackingService.java` (2,141 lines), `FuelActivity.java` (648 lines), `NotificationHelper.java` (706 lines) | PMD `GodClass` (19 total) | Deferred — high Android lifecycle regression risk with low academic gain compared to core logic |
| **CS-012** | Intentional `null` return flagged by PMD | `BackupImportManager.java:963,991` (`safeCollectCommittedMediaPaths`) | PMD P1 `ReturnEmptyCollectionRatherThanNull` | **False positive / intentional design** — `null` distinguishes unknown DB state from verified zero references to prevent deleting user media (see `24521dd`) |
