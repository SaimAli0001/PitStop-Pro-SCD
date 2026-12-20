# PitStop Pro SCD — Phase C Baseline Static Analysis Report

**Branch:** `feature/scd-phase-c-quality`  
**Base integration commit:** `a1c6204`  
**Infrastructure commit:** `4b8a0ac` (`build: configure Checkstyle, PMD, and SpotBugs static analysis`)  
**Permission fix commit:** `61920f0` (`fix: guard ActivityTransitionManager.unregister with runtime permission check`)

> This document captures the **BEFORE (baseline)** static-analysis, test, and coverage measurements prior to performing the three Phase C refactorings.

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
- All three tools set `ignoreFailures = true` so baseline violations are captured and compared before/after without blocking report generation.

### Justified Exclusions & Known Limitations
- **Checkstyle (`config/checkstyle/checkstyle.xml`):** Focused rules for imports, naming, empty blocks/catches, boolean simplicity, basic whitespace, and `MethodLength` (`max=60`) / `CyclomaticComplexity` (`max=15`) as warnings. No broad production exclusions.
- **PMD (`config/pmd/ruleset.xml`):** Focused PMD 7 rules (`NcssCount` replacing removed PMD 6 `ExcessiveMethodLength`, `CyclomaticComplexity`, `ExcessiveParameterList`, `GodClass`, `CollapsibleIfStatements`, `UnusedLocalVariable`/`PrivateField`/`PrivateMethod`, `PreserveStackTrace`, `AvoidReassigningParameters`, `EmptyCatchBlock`, `CompareObjectsWithEquals`, `CloseResource`, `ReturnEmptyCollectionRatherThanNull`, `AvoidInstantiatingObjectsInLoops`, `StringInstantiation`).
- **SpotBugs (`config/spotbugs/exclude.xml`):** Excludes **only**:
  - Generated artifacts: `R`, `R$*`, `BuildConfig`, `Manifest`, `*_Impl`, `*_Impl$*`.
  - `URF_UNREAD_PUBLIC_OR_PROTECTED_FIELD` / `UUF_UNUSED_PUBLIC_OR_PROTECTED_FIELD` strictly on reflection-populated Room `@Entity` classes, `*Dto*`, and `BackupExportManager$*`.
  - `EI_EXPOSE_REP` / `EI_EXPOSE_REP2` for Android `Context`, Room/domain collection getters, and EBC value objects.
- **SpotBugs classpath limitation:** Using the `android-classes-jar` artifact view eliminated ~135 missing AndroidX/Room/MapLibre/ML Kit/`R` class warnings. Only 7 transitive/JDK-stub references remain reported as missing by SpotBugs (`CallbackToFutureAdapter` x3, `androidx.tracing.Trace`, `java.rmi.Remote`, `Collections$EmptyList`, `Collections$UnmodifiableList`).

---

## 2. Baseline Verification Results

Command executed:
```powershell
.\gradlew.bat testDebugUnitTest jacocoTestReport staticAnalysis assembleDebug --no-daemon --console=plain
```

| Check | Result |
|---|---|
| Combined Gradle exit code | `0` (`BUILD SUCCESSFUL in 54s`, configuration cache stored) |
| Unit tests (`testDebugUnitTest`) | **35 suites / 208 tests passing** (`0` failures, `0` errors, `0` skipped) |
| JaCoCo Core-Logic coverage | **Line: 5,167 / 6,300 (82.02%)** \| **Branch: 2,364 / 4,048 (58.40%)** |
| JaCoCo Full App coverage | **Line: 7,838 / 13,754 (56.99%)** \| **Branch: 3,228 / 7,606 (42.44%)** |
| JaCoCo Service Layer coverage | **Line: 636 / 2,408 (26.41%)** \| **Branch: 272 / 1,356 (20.06%)** |
| `assembleDebug` | **`BUILD SUCCESSFUL`** |

---

## 3. Baseline Static-Analysis Metrics

### 3.1 Checkstyle `14.5.0` — **94 warnings, 0 errors** (across 41 files)
| Rule | Count | Severity |
|---|---:|---|
| `CyclomaticComplexityCheck` (`max=15`) | 41 | warning |
| `MethodLengthCheck` (`max=60`, non-empty lines) | 39 | warning |
| `NeedBracesCheck` | 11 | warning |
| `UnusedImportsCheck` | 3 | warning |

*Unused imports flagged:* `SettingsActivity.java:13` (`android.view.View`), `TripHistoryActivity.java:27` (`java.util.Collections`), `MaintenanceRepository.java:22` (`ServiceRecord`).

### 3.2 PMD `7.24.0` — **173 violations** (across 64 files: **6 Priority 1**, **167 Priority 3**)
| Rule | Count | Priority |
|---|---:|---|
| `ExcessiveParameterList` (`minimum=7`) | 61 | P3 |
| `CyclomaticComplexity` (`method=15, class=80`) | 45 | P3 |
| `GodClass` | 19 | P3 |
| `NcssCount` (`method=50, class=400`) | 19 | P3 |
| `AvoidInstantiatingObjectsInLoops` | 18 | P3 |
| `ReturnEmptyCollectionRatherThanNull` | 6 | P1 |
| `UnusedPrivateField` | 2 | P3 |
| `CollapsibleIfStatements` | 2 | P3 |
| `CompareObjectsWithEquals` | 1 | P3 |

> **Intentional exception note:** Two of the PMD P1 `ReturnEmptyCollectionRatherThanNull` findings (`BackupImportManager.java:963,991` — `safeCollectCommittedMediaPaths`) are **intentional fail-safe design** from commit `24521dd`: returning `null` represents an unknown reference state so media cleanup never deletes potentially referenced user files, whereas an empty `Set` means lookup succeeded with zero references. The other four (`TripRepository.java:568,571,616,620` — `resolveFilterRangeMillis`) return `long[]`, not a Collection (null means "no date filter / All").

### 3.3 SpotBugs `4.10.5` — **97 findings**
- **By confidence:** High (`1`): **5**, Normal (`2`): **92**, Low (`3`): **0**
- **By rank band:** Scary (`5–9`): **6**, Troubling (`10–14`): **71**, Of Concern (`15–20`): **20**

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
| `USO_UNSAFE_METHOD_SYNCHRONIZATION` / `STATIC` | 2 | **Rank 7** in `MockDataProvider:42` |
| `VA_FORMAT_STRING_USES_NEWLINE` | 1 | `\n` instead of `%n` in format string |
| `VO_VOLATILE_INCREMENT` | 1 | Non-atomic increment of `volatile` field |

### 3.4 Android Lint (`lintDebug`) — **1 local error (0 code errors), 654 warnings**
- **Fixed in commit `61920f0`:** `MissingPermission` error at `ActivityTransitionManager.java:165` (`unregister(Context)` now checks `hasActivityRecognitionPermission(context)` and handles `SecurityException` explicitly; existing `sUnregisterObserverForTesting` hook preserved).
- **Remaining non-code error:** `PropertyEscape` at gitignored `local.properties:1` (machine-local SDK path separator warning; file intentionally not modified or committed).
- **Warnings (`654`):** Unchanged UI/XML/Gradle warnings (`267 HardcodedText`, `207 SetTextI18n`, `57 UnusedResources`, `26 Autofill`, `22 Overdraw`, etc.) — out of scope for Phase C core refactoring.

### 3.5 Size & Duplication Baseline Metrics
- **Longest method overall (Checkstyle `MethodLength`, non-empty lines):** **179 lines** (`boundary/FuelActivity.java:101`)
- **Longest core-logic method (Checkstyle `MethodLength`, non-empty lines):** **147 lines** (`data/backup/BackupImportManager.java:730`, `validatePayloadIntegrityAndMedia`; PMD `NcssCount` = `97`, `CyclomaticComplexity` = `89`)
- **Known duplicated-code clusters:** **2 major clusters (7 occurrences):**
  1. Triplicated Haversine distance formula + magic Earth-radius literals (`6371.0`/`6371000.0`) across `LocationSampleFilter.java:86-93`, `LocationSample.java:37-45`, `PetrolStation.java:19-26`.
  2. Maintenance due-date calculation (`Instant → ZoneId → LocalDate.plusDays → atStartOfDay`) duplicated 4 times across `MaintenanceItem.java:95-97,128-130` and `MaintenanceRepository.java:103-105,130-132`.

---

## 4. Report Locations (Generated Under `app/build/reports/`)

- **Checkstyle:** `app/build/reports/checkstyle/main.xml` and `app/build/reports/checkstyle/main.html`
- **PMD:** `app/build/reports/pmd/main.xml` and `app/build/reports/pmd/main.html`
- **SpotBugs:** `app/build/reports/spotbugs/debug.xml` and `app/build/reports/spotbugs/debug.html`
- **Android Lint:** `app/build/reports/lint-results-debug.xml` and `app/build/reports/lint-results-debug.html`
- **JaCoCo:** `app/build/reports/jacoco/{core,full,service}/`
