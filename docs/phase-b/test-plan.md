# PitStop Pro SCD — Phase B Test Plan

## 1. Objective and Authoritative Requirement

This test plan documents the automated unit and integration testing strategy for **PitStop Pro SCD** on branch `feature/scd-phase-b-testing`.

From the course specification (`SE321_Phase_Instructions_and_Deliverables.pdf`):
- **Page 4, Step 6 (Coverage target):** *"The target is 70% line coverage on core logic. You may exclude GUI classes."*
- **Page 4, Steps 3–5 (Techniques):** Equivalence partitioning, boundary-value analysis, black-box and white-box views, and exception/contract verification.
- **Page 4, Step 2 & Page 5 (TDD & deliverables):** Authentic Red → Green commit evidence for at least one core module, JUnit 4 suite, test plan, JaCoCo coverage report, and defect log.

The 70% threshold applies explicitly to **core-logic line coverage**. Branch coverage is also measured and substantially improved alongside line coverage, and service/full-app numbers are reported transparently without hiding production code.

## 2. Test Environment and Tooling

| Component | Version / Configuration |
|---|---|
| Build system | Gradle `9.6.0`, Android Gradle Plugin `9.5.3` |
| Language / Toolchains | Java `11` source/target; Java `21` unit-test launcher; JDK `25.0.4` daemon |
| Unit test framework | JUnit `4.13.2` (`org.junit.Test`) |
| Android JVM simulation | Robolectric `4.14.1` (`@Config(sdk = 34, application = Application.class)`) |
| Persistence testing | Room `2.7.1` (`room-testing`) with isolated in-memory/test DB reset |
| Code coverage | JaCoCo `0.8.16` (`enableUnitTestCoverage = true`, `isIncludeNoLocationClasses = true`) |
| Mocking policy | Lightweight local fakes & in-memory Room (no heavyweight mocking frameworks) |

## 3. Test Levels and Isolation Strategy

1. **Pure-JVM unit tests (24 suites, 110 tests):** Fast, deterministic tests covering `control/`, `entity/`, `data/mapper/`, `data/backup/`, `data/remote/`, and `utils/` without Android framework overhead.
2. **Robolectric JVM integration tests (11 suites, 98 tests):** Isolated Android context tests covering Room repositories, controllers with async `DB_EXECUTOR` / `NETWORK_EXECUTOR` flows, SAF ContentResolver streams, backup/restore transactions, lifecycle quiescing, and notification dispatch guards.
3. **Device instrumentation boilerplate (1 suite, 1 test):** `ExampleInstrumentedTest.java` (not executed in Phase B; emulator data is preserved untouched).

Isolation rules:
- Every Room-based suite initializes `RepositoryProvider.init(appContext)`, wipes user tables/settings/media in `@Before`, and calls `RepositoryProvider.resetForTesting()` in `@After`.
- `AiApiClient.setServiceForTesting(...)` is reset to `null` in `@After` so network auth tests remain unaffected.
- `AppLifecycleQuiesceCoordinator.resetForTesting()` resets lifecycle generations before and after each test.

## 4. Complete JVM Test Suite Inventory (35 Suites, 208 Tests)

| # | Test Suite | Runner | Tests | Focus |
|---|---|---|---:|---|
| 1 | `AiApiClientAuthTest` | Pure-JVM | 3 | Retrofit Bearer auth header and `BuildConfig` URL |
| 2 | `AutoDriveDetectionTest` | Pure-JVM | 11 | `AutoDriveDetector` speed, activity, dwell rules |
| 3 | `AutoDriveNotificationAndSourceTest` | Pure-JVM | 6 | Diagnostics, prompt routing, `TripSourceFormatter` |
| 4 | `AutoDriveSpeedSingleVehicleAndKeyboardTest` | Robolectric | 9 | Fast detection, single-vehicle policy, IME insets |
| 5 | `BackupImportMediaSafetyTest` | Robolectric | 9 | Backup restore rollback and fail-safe media cleanup |
| 6 | `BackupSerializationTest` | Pure-JVM | 3 | JSON backup round-trip, validation, ZIP stream |
| 7 | `ContinuousMonitoringStateMachineTest` | Pure-JVM | 3 | `TrackingStateMachine` persistence and recovery |
| 8 | `ControllersAndRepositoriesBehaviorTest` *(new)* | Robolectric | 13 | `AIAdvisorController`, `DashboardController`, `MaintenanceController`, `SettingsController`, `DiagnosticRepository`, `ReceiptRepository` |
| 9 | `DetectorBoundaryAndPartitionTest` *(new)* | Pure-JVM | 10 | Exact BVA/EP for `AutoDriveDetector` and `StationDwellDetector` |
| 10 | `EntityMapperComprehensiveTest` *(new)* | Pure-JVM | 7 | All `EntityMapper` mappings, null defaults, round-trips, entities |
| 11 | `ExampleUnitTest` | Pure-JVM | 1 | Template sanity check (`2 + 2 == 4`) |
| 12 | `FormatAndMaintenanceBoundaryTest` *(new)* | Pure-JVM | 8 | Exact BVA/EP for `FormatUtils` and `MaintenanceItem` |
| 13 | `FuelControllerBoundaryTest` *(new, TDD 1)* | Pure-JVM | 5 | `FuelController` non-finite, zero/negative, baseline boundaries |
| 14 | `FuelDeletionPriceAndAiCleanupTest` | Robolectric | 15 | Fuel delete/recalc, Eklitre price parser/cache, AI UI |
| 15 | `FuelEconomyCalculatorTest` | Pure-JVM | 6 | Full-tank/partial-fill economy cycles and validation |
| 16 | `MaintenanceNotificationDispatchTest` | Robolectric | 4 | Single-dispatch reminder evaluation guard |
| 17 | `MaintenanceSchedulingTest` | Pure-JVM | 4 | `MaintenanceItem` km/date/combined status transitions |
| 18 | `MonthlySpendingChartTest` | Pure-JVM | 1 | `ExpenseController` monthly chart aggregation |
| 19 | `MultiVehicleAssociationRoomTest` | Robolectric | 9 | Multi-vehicle isolation, trips, stations, reassignment |
| 20 | `OverpassStationLookupTest` | Pure-JVM | 6 | Overpass QL builder, JSON parser, cache/fallback |
| 21 | `PetrolStationDetectionTest` | Pure-JVM | 5 | `StationDwellDetector`, `StationCachePolicy`, prompts |
| 22 | `ProvisionalTripBufferTest` | Pure-JVM | 8 | Bounded GPS buffer, promotion, eviction, dedup |
| 23 | `ReceiptTextParserTest` | Pure-JVM | 3 | Fuel/workshop/noisy OCR text parsing |
| 24 | `ResetRestoreLifecycleTest` | Robolectric | 10 | Quiesce coordinator, late callbacks, lock safety |
| 25 | `RoomMapperAndConvertersTest` | Pure-JVM | 3 | `PitStopTypeConverters`, `EntityMapper`, `MaintenanceItem` |
| 26 | `RouteMapGeometryTest` | Pure-JVM | 3 | Polyline geometry, bounding box, invalid coords |
| 27 | `ScdArchitectureComplianceTest` | Robolectric | 7 | EBC layer rules and pattern participant verification |
| 28 | `ScdPhaseAComplianceTest` | Robolectric | 12 | Contracts, exceptions, streams, CSV, concurrency |
| 29 | `TripDeletionAndOdometerTest` | Pure-JVM | 5 | `OdometerRecalculationEngine` anchors & deletion math |
| 30 | `TripTrackingLogicTest` | Pure-JVM | 4 | `LocationSampleFilter`, dwell, odometer flag, ranges |
| 31 | `UiCleanupAndBackupImportTest` | Robolectric | 5 | Recent-activity labels, backup E2E round-trip & errors |
| 32 | `VehicleContextBuilderTest` | Pure-JVM | 1 | Telemetry snapshot and PII exclusion (plate/GPS) |
| 33 | `VehicleControllerAndRepositoryTest` *(new, TDD 2 & 3)* | Robolectric | 5 | `VehicleController`/`Vehicle`/`VehicleRepository` validation, non-finite odometer guards (incl. `updateVehicleSync`), full lifecycle |
| 34 | `VehicleDeletionTest` | Pure-JVM | 2 | Active vehicle promotion and non-existent deletion |
| 35 | `VehicleFuelTotalsTest` | Pure-JVM | 2 | Monthly vs lifetime fuel totals and empty list |

## 5. Execution Commands

```powershell
# Run all JVM + Robolectric tests and generate Full, Core, and Service JaCoCo XML/HTML reports
.\gradlew.bat testDebugUnitTest jacocoTestReport --no-daemon --console=plain

# Build debug APK to verify packaging
.\gradlew.bat assembleDebug --no-daemon --console=plain
```

## 6. Entry and Exit Criteria

- **Entry criteria:** Clean baseline on `feature/scd-phase-b-testing` (`09ac9a8`), JaCoCo configured (`1b63c2f`), baseline 29/29 suites (160/160 tests) passing.
- **Exit criteria:**
  - All 35 JVM/Robolectric suites pass (`208/208`, `0` failures, `0` errors, `0` skipped).
  - Core-logic line coverage ≥ **70%** (achieved **82.02%**).
  - At least one genuine Red → Green TDD cycle preserved in Git history (achieved **3** cycles).
  - `assembleDebug` succeeds with exit code `0`.
  - All 5 Phase B documentation files committed under `docs/phase-b/`.
