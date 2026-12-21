# PitStop Pro SCD — Phase C Before / After Metrics Comparison

**Branch:** `feature/scd-phase-c-quality`
**Baseline:** `4b8a0ac` (static-analysis config) + `61920f0` (`ActivityTransitionManager` permission fix), documented in `d4b3681` / `c7556eb`
**Final:** `a89698b` (after Refactorings 1, 2, and 3)

## 1. Measurement Methodology

Both baseline and final measurements were collected using identical tool versions, rulesets, exclusions, and Gradle tasks:
- **Command:** `.\gradlew.bat testDebugUnitTest jacocoTestReport staticAnalysis assembleDebug --no-daemon --console=plain` (plus `lintDebug`)
- **Tooling:** Checkstyle `14.5.0` (`config/checkstyle/checkstyle.xml`), PMD `7.24.0` (`config/pmd/ruleset.xml`), SpotBugs plugin `6.5.15` / engine `4.10.5` (`config/spotbugs/exclude.xml`), Android Lint AGP `9.5.3`, JaCoCo `0.8.16`, Gradle `9.6.0`
- **Duplication & method size:** Measured with Checkstyle `MethodLengthCheck` (non-empty lines) and identical pattern inspection across `app/src/main/java`.

---

## 2. Executive Before / After Comparison

| Metric | Baseline (`4b8a0ac`/`61920f0`) | Final (`a89698b`) | Delta |
|---|---:|---:|---:|
| **Checkstyle total warnings (errors)** | **94** (0) | **91** (0) | **-3** |
| Checkstyle `CyclomaticComplexityCheck` | 41 | 39 | -2 |
| Checkstyle `MethodLengthCheck` | 39 | 38 | -1 |
| Checkstyle `NeedBracesCheck` | 11 | 11 | 0 |
| Checkstyle `UnusedImportsCheck` | 3 | 3 | 0 |
| **PMD total violations** | **173** | **170** | **-3** |
| PMD Priority 1 (`ReturnEmptyCollectionRatherThanNull`) | 6 | 6 | 0 |
| PMD Priority 3 | 167 | 164 | -3 |
| PMD `CyclomaticComplexity` | 45 | 43 | -2 |
| PMD `NcssCount` | 19 | 18 | -1 |
| PMD `ExcessiveParameterList` | 61 | 61 | 0 |
| PMD `GodClass` | 19 | 19 | 0 |
| PMD `AvoidInstantiatingObjectsInLoops` | 18 | 18 | 0 |
| PMD `UnusedPrivateField` / `CollapsibleIfStatements` / `CompareObjectsWithEquals` | 2 / 2 / 1 | 2 / 2 / 1 | 0 |
| **SpotBugs total findings** | **97** | **97** | **0** |
| SpotBugs by confidence (High / Normal / Low) | 5 / 92 / 0 | 5 / 92 / 0 | 0 |
| SpotBugs by rank band (Scary 5–9 / Troubling 10–14 / Of Concern 15–20) | 6 / 71 / 20 | 6 / 71 / 20 | 0 |
| SpotBugs on refactored targets (`GeoUtils`, `LocationSampleFilter`, `LocationSample`, `PetrolStation`, `TripRepository*`) | — | **0** | — |
| **Android Lint (`lintDebug`)** | 1 local error (`local.properties:1`), 0 code errors, 654 warnings | 1 local error (`local.properties:1`), 0 code errors, 654 warnings | 0 |
| **Longest production method (overall, non-empty lines)** | 179 (`FuelActivity.onCreate`) | 179 (`FuelActivity.onCreate`) | 0 |
| **Longest core-logic method (non-empty lines)** | 147 (`BackupImportManager.validatePayloadIntegrityAndMedia`) | 145 (`BackupImportManager.restoreStagedBackupInternal`) | -2 |
| **Refactored `validatePayloadIntegrityAndMedia` length** | 147 non-empty (~160 source) | **19 source lines** (`L731–L749`) | -141 source |
| **Refactored `resolveFilterRangeMillis` length (PMD CC)** | 55 lines (CC **16**) | **19 lines** (CC **<15**; class max **9**) | -36 lines |
| **Duplicated-code clusters (occurrences)** | **2** (7 occurrences) | **1** (4 occurrences) | **-1 cluster (-3 occurrences)** |
| **JaCoCo Core-Logic LINE coverage** | `5,167 / 6,300` (**82.02%**) | `5,214 / 6,334` (**82.32%**) | **+0.30 pp** |
| **JaCoCo Core-Logic BRANCH coverage** | `2,364 / 4,048` (**58.40%**) | `2,372 / 4,042` (**58.68%**) | **+0.28 pp** |
| **JaCoCo Full App LINE coverage** | `7,838 / 13,754` (**56.99%**) | `7,885 / 13,788` (**57.19%**) | **+0.20 pp** |
| **JaCoCo Full App BRANCH coverage** | `3,228 / 7,606` (**42.44%**) | `3,236 / 7,600` (**42.58%**) | **+0.14 pp** |
| **JaCoCo Service Layer LINE / BRANCH** | `26.41%` / `20.06%` | `26.41%` / `20.06%` | 0.00 pp |
| **Unit test suites / passing tests** | **35 / 208** (0 fail, 0 skip) | **37 / 225** (0 fail, 0 skip) | **+2 suites / +17 tests** |

---

## 3. Per-Commit Progression

| Stage | Commit | Checkstyle | PMD | SpotBugs | Core LINE | Core BRANCH | Tests (Suites / Total) |
|---|---|---:|---:|---:|---:|---:|---:|
| Baseline (post lint fix) | `4b8a0ac` + `61920f0` | 94 | 173 | 97 | 82.02% | 58.40% | 35 / 208 |
| After Refactoring 1 & 2 (`BackupImportManager` + `GeoUtils`) | `5a8cf85` → `f3d51fa` | 92 | 171 | 97 | 82.11% | 58.47% | 36 / 213 |
| After Refactoring 3 (`TripRepository` + `TripFilterPreset`) | `a89698b` | **91** | **170** | **97** | **82.32%** | **58.68%** | **37 / 225** |

*Note:* The `f3d51fa` row reflects the verified checkpoint recorded immediately after Refactoring 2 and before Refactoring 3; `5a8cf85` accounts for the `-2` Checkstyle and `-2` PMD reductions (eliminating `MethodLength`, `NcssCount`, and `CyclomaticComplexity` on `validatePayloadIntegrityAndMedia`), and `f3d51fa` accounts for the Haversine deduplication (`3 → 1`) plus `+5` tests in `GeoUtilsTest`.

---

## 4. SpotBugs Final Breakdown

| Rank | Count | Band |
|---:|---:|---|
| 6 | 3 | Scary (5–9) |
| 7 | 3 | Scary (5–9) |
| 13 | 6 | Troubling (10–14) |
| 14 | 65 | Troubling (10–14) |
| 15 | 2 | Of Concern (15–20) |
| 16 | 6 | Of Concern (15–20) |
| 17 | 7 | Of Concern (15–20) |
| 18 | 4 | Of Concern (15–20) |
| 20 | 1 | Of Concern (15–20) |

| Category | Count |
|---|---:|
| `MT_CORRECTNESS` | 65 |
| `STYLE` | 15 |
| `BAD_PRACTICE` | 7 |
| `MALICIOUS_CODE` | 4 |
| `CORRECTNESS` | 4 |
| `SECURITY` | 2 |

---

## 5. Top 10 Remaining Longest Production Methods (Final Checkstyle `MethodLengthCheck`)

| File | Line | Method | Non-empty lines |
|---|---:|---|---:|
| `boundary/FuelActivity.java` | 101 | `onCreate` | 179 |
| `data/backup/BackupImportManager.java` | 364 | `restoreStagedBackupInternal` | 145 |
| `service/TripTrackingService.java` | 1283 | `promoteMonitoringToCandidate` | 135 |
| `data/backup/BackupImportManager.java` | 167 | `inspectAndStageZipFromStreamSync` | 124 |
| `boundary/HomeFragment.java` | 145 | `bindData` | 118 |
| `service/TripTrackingService.java` | 559 | `recoverPersistedMonitoringSession` | 113 |
| `service/TripTrackingService.java` | 1688 | `evaluateStationDwell` | 112 |
| `service/TripTrackingService.java` | 438 | `onStartCommand` | 98 |
| `service/StationPromptActionReceiver.java` | 47 | `handleIntentForGeneration` | 98 |
| `control/AIAdvisorController.java` | 100 | `sendDiagnosticQuestionAsync` | 94 |

---

## 6. Honest Interpretation of Modest Repo-Wide Deltas

Repo-wide warning counts moved modestly (`Checkstyle: 94 → 91`, `PMD: 173 → 170`, `SpotBugs: 97 → 97`) because Phase C deliberately targeted **three specific core-logic smells** without rewriting unrelated Android UI screens (`FuelActivity`, `HomeFragment`), foreground GPS service concurrency (`TripTrackingService`, 2,141 lines — source of most `MT_CORRECTNESS` warnings), or cross-layer method parameter lists (61 PMD hits). On the three targeted units themselves, all targeted Checkstyle/PMD violations and the Haversine duplication cluster were completely eliminated, unit tests increased from **208 to 225** (`+17` targeted tests), and Core-Logic line coverage increased from **82.02% to 82.32%** (well above the 70% threshold).
