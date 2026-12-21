# PitStop Pro SCD — Phase C Refactoring Report

**Branch:** `feature/scd-phase-c-quality`
**Base integration commit:** `a1c6204`
**Static-analysis setup & permission fix:** `4b8a0ac`, `61920f0`
**Refactoring commits (one smell per commit):** `5a8cf85`, `f3d51fa`, `a89698b`

All three refactorings preserve existing public APIs, Room schema, JSON ZIP backup format, and Entity–Boundary–Control (`EBC`) package rules (`ScdArchitectureComplianceTest`: `7/7` passing).

---

## Refactoring 1 — Extract Per-Table Validation Helpers in `BackupImportManager`

- **Commit:** `5a8cf85` (`5a8cf855d7d1a8c124d91de2b10de57ba6d2be53`)
- **Smell ID:** `CS-001` — Long Method & Excessive Cyclomatic Complexity
- **Affected File:** `app/src/main/java/com/example/pitstoppro/data/backup/BackupImportManager.java`
- **Target Method:** `validatePayloadIntegrityAndMedia(BackupExportManager.BackupPayload, Map<String, File>, Map<String, File>)`

### Before Implementation
A single monolithic method (`L731–L890`, **147 Checkstyle non-empty lines** / ~160 source lines) validated all 12 database tables, every foreign-key constraint, and 3 copy-pasted media-basename checks inline. PMD reported `CyclomaticComplexity = 89` and `NcssCount = 97`.

### Refactoring Technique
**Extract Method** — decomposed payload validation into domain-grouped, single-responsibility private helpers and centralized duplicate media-basename verification into one shared helper while preserving strict fail-fast ordering.

### After Implementation
- Coordinator: `validatePayloadIntegrityAndMedia` (`L731–L749`, **19 source lines**)
- Extracted private helpers:
  - `validateVehiclesAndMedia` (`L752–L767`)
  - `validateStationsAndTrips` (`L770–L777`)
  - `validateStationsAndAdjustments` (`L780–L798`)
  - `validateTripsAndSamples` (`L801–L822`)
  - `validateReceiptsAndExpenses` (`L825–L833`)
  - `validateReceipts` (`L836–L852`)
  - `validateExpenses` (`L855–L875`)
  - `validateFuelMaintenanceAndDiagnostics` (`L878–L893`)
  - `validateFuelRecords` (`L896–L919`)
  - `validateMaintenanceItems` (`L922–L934`)
  - `validateServiceRecords` (`L937–L957`)
  - `validateRemindersAndDiagnostics` (`L960–L985`)
  - Shared media helper: `validateMediaReference` (`L988–L999`)

### Static-Analysis Improvements
- **Checkstyle (`BackupImportManager.validatePayloadIntegrityAndMedia`):** eliminated both `MethodLengthCheck` (`147 → <60`) and `CyclomaticComplexityCheck` (`89 → <15`).
- **PMD (`BackupImportManager.validatePayloadIntegrityAndMedia`):** eliminated both `NcssCount` (`97 → <50`) and `CyclomaticComplexity` (`89 → <15`).
- **SpotBugs:** zero new findings introduced; existing validation helpers report zero findings.

### Relevant Tests & Behavior-Preservation Evidence
- Protected by existing suites: `BackupImportMediaSafetyTest`, `UiCleanupAndBackupImportTest`, `ScdPhaseAComplianceTest`, `ResetRestoreLifecycleTest`, and `ScdArchitectureComplianceTest`.
- Every table check, FK rule, null check, error message string, and fail-fast short-circuit order remained unchanged.
- Backup format, Room schema, rollback semantics, and `safeCollectCommittedMediaPaths` fail-safe `null` return contract were untouched.

---

## Refactoring 2 — Consolidate Duplicated Haversine Distance Calculation into `GeoUtils`

- **Commit:** `f3d51fa` (`f3d51fab90dbfcaeffb9fd4a4fc8f3c791dcc6b6`)
- **Smell ID:** `CS-002` — Duplicated Code & Magic Numbers
- **Affected Files:**
  - New: `app/src/main/java/com/example/pitstoppro/utils/GeoUtils.java`
  - New test: `app/src/test/java/com/example/pitstoppro/GeoUtilsTest.java`
  - Updated callers:
    - `app/src/main/java/com/example/pitstoppro/control/LocationSampleFilter.java`
    - `app/src/main/java/com/example/pitstoppro/entity/LocationSample.java`
    - `app/src/main/java/com/example/pitstoppro/entity/PetrolStation.java`

### Before Implementation
Three independent, duplicated copies of the spherical Haversine distance formula existed across `control` and `entity` packages with hardcoded literals (`6371.0` / `6371000.0`):
- `LocationSampleFilter.java:86-93` (`haversineKm`)
- `LocationSample.java:37-45` (`distanceFrom`)
- `PetrolStation.java:19-26` (`distanceFrom`)

### Refactoring Technique
**Extract Utility Class** + **Replace Magic Number with Symbolic Constant** — centralized the pure-Java calculation in `utils/GeoUtils.java` with named constants and zero Android dependencies, and delegated all three callers to it.

### After Implementation
- `utils/GeoUtils.java`:
  - `EARTH_RADIUS_KM = 6371.0` (`L8`)
  - `METERS_PER_KM = 1000.0` (`L9`)
  - `haversineKm(double, double, double, double)` (`L17–L27`) — clamps intermediate term `a` to `[0, 1]` for antipodal floating-point safety
  - `haversineMeters(double, double, double, double)` (`L32–L34`) — delegates to `haversineKm(...) * METERS_PER_KM`
- Delegating callers (public signatures and units unchanged):
  - `LocationSampleFilter.haversineKm(...)` (`L88–L90`) → `GeoUtils.haversineKm(...)`
  - `LocationSample.distanceFrom(LocationSample)` (`L39–L42`) → `GeoUtils.haversineKm(...)`
  - `PetrolStation.distanceFrom(double, double)` (`L21–L23`) → `GeoUtils.haversineMeters(...)`

### Static-Analysis Improvements
- **Duplication:** Haversine implementations reduced **`3 → 1`** across `src/main/java` (eliminating cluster 1 entirely; total duplicated clusters `2 → 1`, occurrences `7 → 4`).
- **Checkstyle / PMD / SpotBugs:** `GeoUtils.java`, `LocationSampleFilter.java`, and `PetrolStation.java` all report **0** Checkstyle warnings, **0** PMD violations, and **0** SpotBugs findings (`LocationSample.java` retains only 1 unrelated PMD `ExcessiveParameterList` on its constructor at `L23`).
- Combined cumulative delta after `5a8cf85` + `f3d51fa`: Checkstyle `94 → 92`, PMD `173 → 171`, SpotBugs `97 → 97`, Core LINE `82.02% → 82.11%`, Core BRANCH `58.40% → 58.47%`.

### Relevant Tests & Behavior-Preservation Evidence
- Added `GeoUtilsTest.java` (**5 pure-JVM unit tests**):
  1. `haversine_identicalCoordinates_returnsZero` (`L22`)
  2. `haversine_symmetry_aToBEqualsBToA` (`L30`)
  3. `haversine_knownGeographicalDistances_matchExpectedKilometresAndMetres` (`L47`)
  4. `haversine_kilometreAndMetreConsistency_andCallerDelegationParity` (`L59`)
  5. `haversine_edgeCoordinatesPolesAntimeridianAndAntipodes_returnFiniteExpectedDistances` (`L82`)
- Verified alongside existing `TripTrackingLogicTest`, `ProvisionalTripBufferTest`, `OverpassStationLookupTest`, `DetectorBoundaryAndPartitionTest`, `EntityMapperComprehensiveTest`, and `ScdArchitectureComplianceTest`.
- Cumulative test count reached **36 suites / 213 passing tests** at `f3d51fa`.

---

## Refactoring 3 — Replace `TripRepository` Filter Period Chain with `TripFilterPreset` Enum

- **Commit:** `a89698b` (`a89698b0ccfe0f55bed56ec3b9158421b24a278f`)
- **Smell ID:** `CS-003` — Chained String Conditionals & Silent Exception Handling
- **Affected Files:**
  - Updated: `app/src/main/java/com/example/pitstoppro/data/repository/TripRepository.java`
  - New test: `app/src/test/java/com/example/pitstoppro/TripFilterRangeTest.java`

### Before Implementation
`TripRepository.resolveFilterRangeMillis(String, LocalDateTime)` (`L567–L621`, **55 lines**) contained 7 chained `if` branches mixing hardcoded period labels (`"Today"`, `"This Week"`, `"Last 7 Days"`, `"This Month"`, `"Last 3 Days"`, `"Last 30 Days"`, `"Last 90 Days"`), date-offset calculations, custom `"Custom: YYYY-MM-DD..YYYY-MM-DD"` parsing, and a silent `catch (RuntimeException ignored)` at `L615`. PMD reported `CyclomaticComplexity = 16` (threshold `15`), and Checkstyle reported `CyclomaticComplexityCheck` (`16`).

### Refactoring Technique
**Replace Conditional Chain with Enum** + **Extract Method** + **Replace Silent Catch with Specific Exception & Contextual Logging** — encapsulated named presets and aliases in a private `TripFilterPreset` enum, extracted custom-range parsing into `parseCustomRangeMillis(String)`, and replaced silent swallowing with `DateTimeException` handling logged through `PitStopLogger.warn(...)`.

### After Implementation
- Constants: `TAG = "TripRepository"` and `CUSTOM_FILTER_PREFIX = "custom:"`
- Coordinator: `resolveFilterRangeMillis(String, LocalDateTime)` (`L574–L592`, **19 source lines**)
- Extracted helper: `parseCustomRangeMillis(String)` (`L594–L615`, **22 source lines**), logging malformed custom specs with `PitStopLogger.warn(...)` at `L597` (unexpected segment count) and `L612` (`DateTimeException`)
- Private enum: `TripFilterPreset` (`L617–L673`, **57 source lines**)
  - Constants: `TODAY("Today")`, `LAST_3_DAYS("Last 3 Days")`, `THIS_WEEK("This Week", "Last 7 Days")`, `THIS_MONTH("This Month")`, `LAST_30_DAYS("Last 30 Days")`, `LAST_90_DAYS("Last 90 Days")`
  - Defensive `this.labels = labels.clone()` in constructor
  - `abstract LocalDate computeStartDate(LocalDate today)` (`L661`)
  - `static TripFilterPreset fromLabel(String)` (`L663–L672`)

### Static-Analysis Improvements
- **Checkstyle:** total warnings **`92 → 91`** (`CyclomaticComplexityCheck` on `resolveFilterRangeMillis` eliminated; only 1 unrelated `MethodLengthCheck` remains on `TripRepository.reassignAndPromoteCandidateToActiveSync` at `L131`).
- **PMD:** total violations **`171 → 170`** (`CyclomaticComplexity` on `resolveFilterRangeMillis` eliminated; `TripRepository` class total CC dropped from **`103` (highest `16`)** → **`98` (highest `9`)**).
- **SpotBugs:** **`97 → 97`** (`0` findings on `TripRepository*`, including `TripFilterPreset`).
- **Intentional P1 preservation:** the 4 PMD `ReturnEmptyCollectionRatherThanNull` findings (`L577, L585, L598, L613`) remain because returning `null` for `long[]` is the established contract meaning "All / no date filter / invalid input".

### Relevant Tests & Behavior-Preservation Evidence
- Added `TripFilterRangeTest.java` (**12 pure-JVM unit tests**):
  1. `today_returnsStartOfDayThroughReferenceNow` (`L25`)
  2. `last3Days_returnsExactInclusiveBounds` (`L31`)
  3. `thisWeekAndLast7Days_returnIdenticalBounds` (`L37`)
  4. `thisMonth_returnsFirstDayOfMonthThroughReferenceNow` (`L48`)
  5. `last30Days_returnsExactInclusiveBounds` (`L54`)
  6. `last90Days_returnsExactInclusiveBounds` (`L60`)
  7. `presetsAndCustom_ignoreCaseAndTrimWhitespace` (`L66`)
  8. `customRange_multiDayAndSingleDayAreInclusiveToLastMillisecond` (`L81`)
  9. `customRange_reversedBoundsAreSwappedToMatchForwardRange` (`L97`)
  10. `customRange_malformedInputsReturnNullWithoutThrowing` (`L109`)
  11. `nullBlankAllAndUnknownFilters_returnNull` (`L126`)
  12. `nullReferenceNow_defaultsToCurrentSystemTime` (`L143`)
- Existing `TripTrackingLogicTest` (`4/4`) remained untouched and passing.
- All externally visible preset labels, case/whitespace trimming, timezone semantics, `[startOfDay, nextDayStartOfDay - 1]` inclusivity, reversed-range swap, `referenceNow == null` fallback, and `null` return semantics are preserved. Note: `LocalDate.parse` continues to use `ISO_LOCAL_DATE` (`ResolverStyle.SMART`), matching prior behavior; `TripFilterRangeTest` uses `2026-13-01` to exercise a genuine `DateTimeParseException`.
