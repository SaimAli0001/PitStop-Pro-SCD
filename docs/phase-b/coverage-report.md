# PitStop Pro SCD — Phase B JaCoCo Coverage Report

## 1. Configuration and Execution

JaCoCo `0.8.16` is configured in `app/build.gradle.kts` (`enableUnitTestCoverage = true` on `debug`, `isIncludeNoLocationClasses = true`, `excludes = listOf("jdk.internal.*")` for Robolectric + Java 21 toolchain compatibility).

Command executed:
```powershell
.\gradlew.bat testDebugUnitTest jacocoTestReport --no-daemon --console=plain
```

### Transparent Scope & Exclusions

- **Generated/test exclusions only (no production business logic excluded):**
  - `**/R.class`, `**/R$*.class`, `**/BuildConfig.*`, `**/Manifest*.*`, `**/*_Impl.class`, `**/*_Impl$*.class`, `**/*Test*.*`
- **Core business-logic scope (`jacocoCoreLogicTestReport`):**
  - `control/**`, `entity/**`, `exception/**`, `data/backup/**`, `data/mapper/**`, `data/repository/**`, `data/remote/**`, `utils/**`
- **Service layer scope (`jacocoServiceTestReport`):**
  - `service/**` (reported separately because several classes wrap Android foreground services, Play Services location APIs, WorkManager, and ML Kit OCR)
- **Full application scope (`jacocoFullTestReport`):**
  - All compiled debug classes minus only the generated/test exclusions above.

## 2. Before vs After Summary

| Metric | Baseline (`09ac9a8` + `1b63c2f`) | After Phase B (`4837306`) | Change |
|---|---:|---:|---:|
| JUnit 4 / Robolectric suites | 29 | **35** | +6 |
| Total tests passing | 160 / 160 | **208 / 208** | +48 (0 failed, 0 skipped) |
| **Core-logic LINE coverage** | 4,287 / 6,292 (**68.13%**) | **5,167 / 6,300 (82.02%)** | **+13.89%** (target: ≥70%) |
| **Core-logic BRANCH coverage** | 1,937 / 4,032 (48.04%) | **2,364 / 4,048 (58.40%)** | **+10.36%** |
| Core-logic INSTRUCTION coverage | 19,290 / 29,385 (65.65%) | **23,096 / 29,424 (78.49%)** | +12.84% |
| Core-logic METHOD coverage | 771 / 1,140 (67.63%) | **962 / 1,141 (84.31%)** | +16.68% |
| Core-logic CLASS coverage | 129 / 141 (91.49%) | **137 / 141 (97.16%)** | +5.67% |
| **Full app LINE coverage** | 6,941 / 13,739 (50.52%) | **7,848 / 13,747 (57.09%)** | **+6.57%** |
| **Full app BRANCH coverage** | 2,789 / 7,588 (36.76%) | **3,228 / 7,604 (42.45%)** | **+5.69%** |
| **Service layer LINE coverage** | 646 / 2,401 (26.91%) | **646 / 2,401 (26.91%)** | 0.00% |
| **Service layer BRANCH coverage** | 271 / 1,354 (20.01%) | **272 / 1,354 (20.09%)** | +0.08% |

> **Requirement check (`SE321_Phase_Instructions_and_Deliverables.pdf`, Page 4, Step 6):** Core-logic line coverage reached **82.02%**, exceeding the required **70%** target by **+12.02 percentage points**.

## 3. Package-Level Coverage Breakdown (After Phase B)

| Package | Scope | Lines Covered / Total (%) | Branches Covered / Total (%) | Classes |
|---|---|---:|---:|---:|
| `com.example.pitstoppro.exception` | Core | 32 / 32 (**100.00%**) | 0 / 0 (N/A) | 4 / 4 |
| `com.example.pitstoppro.data.mapper` | Core | 120 / 120 (**100.00%**) | 84 / 96 (**87.50%**) | 1 / 1 |
| `com.example.pitstoppro.data.local.entity` | Data | 23 / 23 (**100.00%**) | 0 / 0 (N/A) | 16 / 16 |
| `com.example.pitstoppro.entity` | Core | 441 / 507 (**86.98%**) | 100 / 152 (65.79%) | 21 / 22 |
| `com.example.pitstoppro.data.remote` | Core | 297 / 346 (**85.84%**) | 196 / 330 (59.39%) | 12 / 12 |
| `com.example.pitstoppro.data.backup` | Core | 877 / 1,036 (**84.65%**) | 505 / 796 (63.44%) | 7 / 7 |
| `com.example.pitstoppro.data.database` | Infra | 43 / 51 (84.31%) | 22 / 38 (57.89%) | 4 / 4 |
| `com.example.pitstoppro.data.dao` | Data | 14 / 17 (82.35%) | 1 / 2 (50.00%) | 3 / 3 |
| `com.example.pitstoppro.data.repository` | Core | 1,336 / 1,637 (**81.61%**) | 454 / 844 (53.79%) | 21 / 23 |
| `com.example.pitstoppro.control` | Core | 1,935 / 2,430 (**79.63%**) | 960 / 1,702 (56.40%) | 65 / 66 |
| `com.example.pitstoppro.utils` | Core | 129 / 192 (67.19%) | 65 / 128 (50.78%) | 6 / 6 |
| `com.example.pitstoppro.data` | Infra | 161 / 242 (66.53%) | 74 / 142 (52.11%) | 2 / 2 |
| `com.example.pitstoppro.boundary.view` | UI | 211 / 513 (41.13%) | 35 / 238 (14.71%) | 4 / 4 |
| `com.example.pitstoppro.boundary` | UI | 1,389 / 3,477 (39.95%) | 420 / 1,542 (27.24%) | 23 / 40 |
| `com.example.pitstoppro.adapter` | UI | 193 / 699 (27.61%) | 40 / 236 (16.95%) | 8 / 27 |
| `com.example.pitstoppro.service` | Service | 646 / 2,401 (26.91%) | 272 / 1,354 (20.09%) | 18 / 23 |
| `com.example.pitstoppro` (root) | UI/Nav | 1 / 24 (4.17%) | 0 / 4 (0.00%) | 1 / 3 |

## 4. Remaining Low-Coverage Classes (Transparent Assessment)

### Lowest Core Outer Classes (Zero 0%-covered outer classes remain)
| Class | Lines Covered / Total (%) | Branches Covered / Total (%) | Notes |
|---|---:|---:|---|
| `control/TripTrackingController` | 43 / 173 (24.86%) | 12 / 116 (10.34%) | Primarily Android service-binding/UI delegation and trip-list loaders |
| `utils/ImageLoadUtils` | 42 / 102 (41.18%) | 24 / 74 (32.43%) | Bitmap decoding/EXIF/MediaStore helpers |
| `control/ExpenseController` | 44 / 89 (49.44%) | 17 / 70 (24.29%) | General-expense CRUD and analytics async loaders |
| `control/TrackingStateMachine` | 48 / 83 (57.83%) | 26 / 80 (32.50%) | Edge recovery branches |
| `entity/Trip` | 33 / 51 (64.71%) | 0 / 2 (0.00%) | Unused convenience mutators (`start`, `addDistance`, `complete`) |
| `control/AutoDriveDiagnostics` | 113 / 166 (68.07%) | 30 / 78 (38.46%) | Diagnostic snapshot formatting branches |

### Framework-Bound Service Classes
- `service/TripTrackingService` (`54 / 1,402` lines, `3.85%`): foreground location service requiring live Play Services `FusedLocationProviderClient` and system notifications.
- `service/ReceiptOcrProcessor` (`0 / 26` lines): ML Kit Vision OCR wrapper requiring native Android/ML Kit runtime.
- `service/MaintenanceAlertWorker` (`0 / 8` lines): WorkManager periodic worker entry point wrapping `NotificationHelper.evaluateAndNotifyMaintenance(...)` (which is tested directly).

## 5. Generated Report Locations

### Committed PDF Snapshots (Git-tracked)
- **Core Business Logic:** [core-logic-coverage.pdf](coverage/core-logic-coverage.pdf)
- **Full Application:** [full-app-coverage.pdf](coverage/full-app-coverage.pdf)
- **Service Layer:** [service-layer-coverage.pdf](coverage/service-layer-coverage.pdf)

### Local Generated HTML / XML Reports (Git-ignored under `app/build/`)
- **Full Application:** `app/build/reports/jacoco/full/jacocoFullTestReport.xml` and `app/build/reports/jacoco/full/html/index.html`
- **Core Business Logic:** `app/build/reports/jacoco/core/jacocoCoreLogicTestReport.xml` and `app/build/reports/jacoco/core/html/index.html`
- **Service Layer:** `app/build/reports/jacoco/service/jacocoServiceTestReport.xml` and `app/build/reports/jacoco/service/html/index.html`
- **Execution Data:** `app/build/outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec`


## 6. Final Tagged Release Snapshot (Separate from the Historical Phase B Checkpoint)

Phase B's 82.02% core line value above is preserved as the phase-exit measurement. The final v1.0.0 release workflow subsequently re-ran the suite on main/tag commit `bd21572146da1bb9041297559886b54e85242c89` and confirmed:

| Final release measure | Result |
|---|---:|
| Unit tests | 38 suites / 232 tests; 0 failures, 0 errors, 0 skipped |
| Core line coverage | 5,294 / 6,403 = **82.68%** (gate: ≥70%) |
| Core branch coverage | 2,421 / 4,092 = **59.16%** |
| Full app line / branch | 57.42% / 42.90% |
| Service line / branch | 26.27% / 19.88% |

Source: [successful Release Run #1](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51092684061), with JUnit XML and JaCoCo XML/HTML reports preserved in the release verification report archive. These values are the final tagged snapshot, not a retroactive replacement for the original Phase B measurement.
