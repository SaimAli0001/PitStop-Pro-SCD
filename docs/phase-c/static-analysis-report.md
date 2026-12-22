# PitStop Pro SCD — Phase C Static Analysis Report

**Branch:** `feature/scd-phase-c-quality`
**Base integration commit:** `a1c6204`
**Infrastructure commit:** `4b8a0ac` (`build: configure Checkstyle, PMD, and SpotBugs static analysis`)
**Permission fix commit:** `61920f0` (`fix: guard ActivityTransitionManager.unregister with runtime permission check`)
**Baseline documentation commits:** `d4b3681`, `c7556eb`
**Refactoring commits:**
- `5a8cf85` — `refactor: extract per-table validation helpers in BackupImportManager`
- `f3d51fa` — `refactor: consolidate duplicated Haversine distance calculation into GeoUtils`
- `a89698b` — `refactor: replace TripRepository filter period chain with TripFilterPreset enum`

> This document records both the **Baseline (BEFORE)** and **Final (AFTER)** static-analysis, Android Lint, test, and JaCoCo coverage results across Phase C. Full refactoring narratives live in [refactoring-report.md](refactoring-report.md), consolidated numeric comparisons live in [before-after-metrics.md](before-after-metrics.md), and resolved/deferred findings live in [code-smell-register.md](code-smell-register.md).

---

## 1. Tool Versions & AGP 9.5.3 Integration

Because Android Gradle Plugin (`9.5.3`) does not create standard Java plugin `main`/`test` source sets, tasks were wired explicitly using configuration-cache-safe `layout.projectDirectory` / `layout.buildDirectory` providers and dedicated Android bytecode/classpath inputs in `app/build.gradle.kts`.

| Tool | Version | Integration Approach | Umbrella Task |
|---|---|---|---|
| **Checkstyle** | `14.5.0` | Built-in `checkstyle` plugin + dedicated `checkstyleMain` task over `src/main/java` | Included in `staticAnalysis` |
| **PMD** | `7.24.0` | Built-in `pmd` plugin + dedicated `pmdMain` task (`ruleSets = emptyList()`, custom PMD 7 ruleset) | Included in `staticAnalysis` |
| **SpotBugs** | Plugin `6.5.15` / Engine `4.10.5` | `com.github.spotbugs-base` + dedicated `spotbugsDebug` task over `compileDebugJavaWithJavac` classes with `android-classes-jar` artifact view & `R.jar` | Included in `staticAnalysis` |
| **Android Lint** | AGP `9.5.3` | Built-in `lintDebug` task | Run separately |
| **JaCoCo** | `0.8.16` | Preserved untouched from Phase B (`jacocoTestReport`) | Run alongside |

### Runtime Environment
- Gradle `9.6.0` (configuration cache enabled), AGP `9.5.3`
- Java `11` source/target, JDK `21` unit-test launcher, JDK `25.0.4` Gradle runtime
- Checkstyle, PMD, and SpotBugs use `ignoreFailures = true` so baseline and final violations are captured consistently without blocking report generation.

### Justified Exclusions & Known Limitations
- **Checkstyle (`config/checkstyle/checkstyle.xml`):** Focused rules for imports, naming, empty blocks/catches, boolean simplicity, basic whitespace, and `MethodLength` (`max=60`) / `CyclomaticComplexity` (`max=15`) as warnings. No broad production exclusions.
- **PMD (`config/pmd/ruleset.xml`):** Focused PMD 7 rules (`NcssCount` replacing removed PMD 6 `ExcessiveMethodLength`, `CyclomaticComplexity`, `ExcessiveParameterList`, `GodClass`, `CollapsibleIfStatements`, `UnusedLocalVariable`/`PrivateField`/`PrivateMethod`, `PreserveStackTrace`, `AvoidReassigningParameters`, `EmptyCatchBlock`, `CompareObjectsWithEquals`, `CloseResource`, `ReturnEmptyCollectionRatherThanNull`, `AvoidInstantiatingObjectsInLoops`, `StringInstantiation`).
- **SpotBugs (`config/spotbugs/exclude.xml`):** Excludes **only**:
  - Generated artifacts: `R`, `R$*`, `BuildConfig`, `Manifest`, `*_Impl`, `*_Impl$*`.
  - `URF_UNREAD_PUBLIC_OR_PROTECTED_FIELD` / `UUF_UNUSED_PUBLIC_OR_PROTECTED_FIELD` strictly on reflection-populated Room `@Entity` classes, `*Dto*`, and `BackupExportManager$*`.
  - `EI_EXPOSE_REP` / `EI_EXPOSE_REP2` for Android `Context`, Room/domain collection getters, and EBC value objects.
- **SpotBugs classpath limitation:** Using the `android-classes-jar` artifact view eliminated ~135 missing AndroidX/Room/MapLibre/ML Kit/`R` class warnings. Only 7 transitive/JDK-stub references remain reported as missing by SpotBugs (`CallbackToFutureAdapter` x3, `androidx.tracing.Trace`, `java.rmi.Remote`, `Collections$EmptyList`, `Collections$UnmodifiableList`).

---

## 2. Verification Results (Baseline vs. Final)

Command executed for both baseline and final verification:
```powershell
.\gradlew.bat testDebugUnitTest jacocoTestReport staticAnalysis assembleDebug --no-daemon --console=plain
```

| Check | Baseline (`4b8a0ac` / `61920f0`) | Final (`a89698b`) | Delta |
|---|---|---|---|
| Combined Gradle exit code | `0` (`BUILD SUCCESSFUL`) | `0` (`BUILD SUCCESSFUL`) | Unchanged |
| Unit tests (`testDebugUnitTest`) | **35 suites / 208 tests passing** (`0` fail, `0` err, `0` skip) | **37 suites / 225 tests passing** (`0` fail, `0` err, `0` skip) | +2 suites / +17 tests |
| JaCoCo Core-Logic LINE | `5,167 / 6,300` (**82.02%**) | `5,214 / 6,334` (**82.32%**) | +0.30 pp |
| JaCoCo Core-Logic BRANCH | `2,364 / 4,048` (**58.40%**) | `2,372 / 4,042` (**58.68%**) | +0.28 pp |
| JaCoCo Core-Logic INSTRUCTION (final) | — | `23,300 / 29,531` (**78.90%**) | — |
| JaCoCo Core-Logic METHOD (final) | — | `994 / 1,173` (**84.74%**) | — |
| JaCoCo Full App LINE | `7,838 / 13,754` (**56.99%**) | `7,885 / 13,788` (**57.19%**) | +0.20 pp |
| JaCoCo Full App BRANCH | `3,228 / 7,606` (**42.44%**) | `3,236 / 7,600` (**42.58%**) | +0.14 pp |
| JaCoCo Service Layer LINE | `636 / 2,408` (**26.41%**) | `636 / 2,408` (**26.41%**) | 0.00 pp |
| JaCoCo Service Layer BRANCH | `272 / 1,356` (**20.06%**) | `272 / 1,356` (**20.06%**) | 0.00 pp |
| `assembleDebug` | **`BUILD SUCCESSFUL`** | **`BUILD SUCCESSFUL`** | Unchanged |

---

## 3. Static-Analysis Findings (Baseline vs. Final)

### 3.1 Checkstyle `14.5.0` — `94 → 91` warnings, `0` errors (across `41` files)

| Rule | Baseline | Final | Delta | Severity |
|---|---:|---:|---:|---|
| `CyclomaticComplexityCheck` (`max=15`) | 41 | 39 | -2 | warning |
| `MethodLengthCheck` (`max=60`, non-empty lines) | 39 | 38 | -1 | warning |
| `NeedBracesCheck` | 11 | 11 | 0 | warning |
| `UnusedImportsCheck` | 3 | 3 | 0 | warning |
| **Total** | **94** | **91** | **-3** | **warning** |

*Resolved Checkstyle warnings:*
- `BackupImportManager.validatePayloadIntegrityAndMedia` (`5a8cf85`): removed `MethodLengthCheck` (was 147 non-empty lines) and `CyclomaticComplexityCheck` (was 89).
- `TripRepository.resolveFilterRangeMillis` (`a89698b`): removed `CyclomaticComplexityCheck` (was 16).
- *Remaining unused imports (deferred, `CS-010`):* `SettingsActivity.java:13`, `TripHistoryActivity.java:27`, `MaintenanceRepository.java:22`.

### 3.2 PMD `7.24.0` — `173 → 170` violations (across `64` files)

| Rule | Priority | Baseline | Final | Delta |
|---|---|---:|---:|---:|
| `ExcessiveParameterList` (`minimum=7`) | P3 | 61 | 61 | 0 |
| `CyclomaticComplexity` (`method=15, class=80`) | P3 | 45 | 43 | -2 |
| `GodClass` | P3 | 19 | 19 | 0 |
| `NcssCount` (`method=50, class=400`) | P3 | 19 | 18 | -1 |
| `AvoidInstantiatingObjectsInLoops` | P3 | 18 | 18 | 0 |
| `ReturnEmptyCollectionRatherThanNull` | P1 | 6 | 6 | 0 |
| `UnusedPrivateField` | P3 | 2 | 2 | 0 |
| `CollapsibleIfStatements` | P3 | 2 | 2 | 0 |
| `CompareObjectsWithEquals` | P3 | 1 | 1 | 0 |
| **Total (P1 / P3)** | — | **173** (6 P1 / 167 P3) | **170** (6 P1 / 164 P3) | **-3** (0 P1 / -3 P3) |

*Resolved PMD violations:*
- `BackupImportManager.validatePayloadIntegrityAndMedia` (`5a8cf85`): removed `CyclomaticComplexity` (89) and `NcssCount` (97).
- `TripRepository.resolveFilterRangeMillis` (`a89698b`): removed `CyclomaticComplexity` (16); class total CC dropped from `103` (highest `16`) to `98` (highest `9`).

> **Intentional P1 `ReturnEmptyCollectionRatherThanNull` notes (6 total):**
> - Two findings in `BackupImportManager.java:1076,1104` (`safeCollectCommittedMediaPaths`) are **intentional fail-safe design** from commit `24521dd`: returning `null` represents an unknown database reference state so media cleanup never deletes potentially referenced user files, whereas an empty `Set` means lookup succeeded with zero references.
> - Four findings in `TripRepository.java:577,585,598,613` (`resolveFilterRangeMillis` / `parseCustomRangeMillis`) return `long[]` (not a Collection), where `null` is the established contract meaning "All / no date filter / invalid input".

### 3.3 SpotBugs `4.10.5` — `97 → 97` findings (0 on refactored targets)

- **By confidence:** High (`1`): **5**, Normal (`2`): **92**, Low (`3`): **0**
- **By rank band:** Scary (`5–9`): **6** (Rank 6: `3`, Rank 7: `3`), Troubling (`10–14`): **71** (Rank 13: `6`, Rank 14: `65`), Of Concern (`15–20`): **20** (Rank 15: `2`, Rank 16: `6`, Rank 17: `7`, Rank 18: `4`, Rank 20: `1`)
- **By category:** `MT_CORRECTNESS`: **65**, `STYLE`: **15**, `BAD_PRACTICE`: **7**, `MALICIOUS_CODE`: **4**, `CORRECTNESS`: **4**, `SECURITY`: **2**

| Bug Type | Count | Notes |
|---|---:|---|
| `AT_NONATOMIC_64BIT_PRIMITIVE` | 47 | Non-volatile `long`/`double` fields shared across callbacks/threads in `TripTrackingService` etc. |
| `AT_STALE_THREAD_WRITE_OF_PRIMITIVE` | 14 | Unsynchronized primitive field writes across threads |
| `ST_WRITE_TO_STATIC_FROM_INSTANCE_METHOD` | 6 | Static state updates from instance lifecycle hooks |
| `NP_NULL_ON_SOME_PATH_FROM_RETURN_VALUE` | 6 | Fragment/service return-value nullability checks |
| `MS_EXPOSE_REP` | 4 | Static mutable arrays/collections |
| `RV_RETURN_VALUE_IGNORED_BAD_PRACTICE` | 4 | Ignored `File.delete()`/`mkdirs()` boolean returns |
| `REC_CATCH_EXCEPTION` | 3 | Broad `catch (Exception)` blocks |
| `AT_NONATOMIC_OPERATIONS_ON_SHARED_VARIABLE` | 3 | Non-atomic compound updates |
| `NP_NULL_ON_SOME_PATH` | 3 | **Rank 6, High confidence** in `PitStopRouteMapView` (`L117, L404, L477`) |
| `EQ_COMPARETO_USE_OBJECT_EQUALS` | 2 | `compareTo` without `equals` |
| `SING_SINGLETON_GETTER_NOT_SYNCHRONIZED` | 1 | **Rank 7** in `RepositoryProvider:74` |
| `USO_UNSAFE_METHOD_SYNCHRONIZATION` | 1 | **Rank 7** in `MockDataProvider:42` |
| `USO_UNSAFE_STATIC_METHOD_SYNCHRONIZATION` | 1 | **Rank 7** in `MockDataProvider:42` |
| `VA_FORMAT_STRING_USES_NEWLINE` | 1 | `\n` instead of `%n` in format string |
| `VO_VOLATILE_INCREMENT` | 1 | Non-atomic increment of `volatile` field |

*Refactored-target cleanliness:* `GeoUtils`, `LocationSampleFilter`, `LocationSample`, `PetrolStation`, and `TripRepository*` (including `TripFilterPreset`) all report **0** SpotBugs findings.

### 3.4 Android Lint (`lintDebug`) — `1` local error (`0` code errors), `654` warnings

- **Fixed in commit `61920f0`:** `MissingPermission` error at `ActivityTransitionManager.java:165` (`unregister(Context)` now checks `hasActivityRecognitionPermission(context)` and handles `SecurityException` explicitly; existing `sUnregisterObserverForTesting` hook preserved).
- **Remaining non-code error:** `PropertyEscape` at gitignored `local.properties:1` (machine-local Windows path separator formatting; file intentionally not modified or committed).
- **Warnings (`654`):** Unchanged UI/XML/Gradle warnings baseline → final (`HardcodedText`, `SetTextI18n`, `UnusedResources`, `Autofill`, `Overdraw`, etc.) — out of scope for Phase C core-logic refactoring.

### 3.5 Size & Duplication Metrics (Baseline vs. Final)

- **Longest method overall (Checkstyle `MethodLength`, non-empty lines):** `179` lines (`boundary/FuelActivity.java:101`, `onCreate`) — unchanged (UI screen, out of scope).
- **Longest core-logic method (Checkstyle `MethodLength`, non-empty lines):**
  - Baseline: `147` lines (`data/backup/BackupImportManager.java:730`, `validatePayloadIntegrityAndMedia`; PMD `NcssCount` = `97`, `CyclomaticComplexity` = `89`).
  - Final: `145` lines (`data/backup/BackupImportManager.java:364`, `restoreStagedBackupInternal`), while `validatePayloadIntegrityAndMedia` dropped to **`19` source lines** (`L731–L749`).
- **Duplicated-code clusters (same static source scan used for baseline):**
  - Baseline: **2 clusters (7 occurrences)**:
    1. Haversine formula + magic Earth-radius literals (`6371.0` / `6371000.0`) duplicated **3 times** across `LocationSampleFilter.java:86-93`, `LocationSample.java:37-45`, `PetrolStation.java:19-26`.
    2. Maintenance due-date math (`atZone → toLocalDate → plusDays → atStartOfDay`) duplicated **4 times** across `MaintenanceItem.java:95-97,128-130` and `MaintenanceRepository.java:103-105,130-132`.
  - Final: **1 cluster (4 occurrences)**:
    1. Haversine formula consolidated **3 → 1** into `utils/GeoUtils.java:17-34` (`EARTH_RADIUS_KM = 6371.0`, `METERS_PER_KM = 1000.0`).
    2. Maintenance due-date math (**4 occurrences** across `MaintenanceItem.java:96-97,129-130` and `MaintenanceRepository.java:104-105,131-132`) remains transparently deferred as `CS-005`.

---

## 4. Report Locations (Generated Under `app/build/reports/`)

- **Checkstyle:** `app/build/reports/checkstyle/main.xml` and `app/build/reports/checkstyle/main.html`
- **PMD:** `app/build/reports/pmd/main.xml` and `app/build/reports/pmd/main.html`
- **SpotBugs:** `app/build/reports/spotbugs/debug.xml` and `app/build/reports/spotbugs/debug.html`
- **Android Lint:** `app/build/reports/lint-results-debug.html` and `app/build/reports/lint-results-debug.sarif`
- **JaCoCo XML reports:**
  - `app/build/reports/jacoco/core/jacocoCoreLogicTestReport.xml`
  - `app/build/reports/jacoco/full/jacocoFullTestReport.xml`
  - `app/build/reports/jacoco/service/jacocoServiceTestReport.xml`
- **Unit test XML results:** `app/build/test-results/testDebugUnitTest/`


## 5. Final v1.0.0 Release-Run Snapshot (22 December 2026)

The numeric comparisons in Sections 2–3 above remain **Phase C historical checkpoint measurements**. The later tagged release workflow was rerun on main commit `bd21572146da1bb9041297559886b54e85242c89` (Release Run #1: [51092684061](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51092684061)). Its extracted report archive confirms:

| Final release-run measure | Result |
|---|---:|
| JUnit / Robolectric | 38 suites / 232 tests; 0 failures, 0 errors, 0 skipped |
| Core line / branch coverage | 82.68% (5,294/6,403) / 59.16% (2,421/4,092) |
| Full app line / branch coverage | 57.42% (7,970/13,879) / 42.90% (3,289/7,666) |
| Service line / branch coverage | 26.27% (636/2,421) / 19.88% (272/1,368) |
| Checkstyle | 0 errors; 91 warnings |
| PMD | 171 findings: 6 intentional P1 null contracts and 165 P3 |
| SpotBugs | 97 findings |

The CI zero-error Checkstyle gate passed. PMD and SpotBugs are executed and their findings are retained for transparency; the pipeline does not claim those tools have zero findings.
