# PitStop Pro SCD — Phase D Verification Evidence

**Branch:** `feature/scd-phase-d-cicd` (merged into `integration/progressive-import` via PR #13 as `1a3db0807da9ec46a493b7badf2067d031035995`)
**Base commit:** `c7f9a71`
**Infrastructure commits:**
- `870ac0c` — `build: add CI-safe backend configuration and core coverage gate`
- `7c4dcdc` — `build: make Gradle wrapper executable`
- `87664db` — `ci: add Android CI and release workflows`
- `db30786` — `ci: provide safe placeholder values for all four backend env vars`
- `a584aef` — `fix(ci): correct Android SDK package installation`

---

## 1. Local Gradle Verification (Phase D Baseline Run)

**Command executed:**
```powershell
.\gradlew.bat testDebugUnitTest jacocoTestReport jacocoCoreCoverageVerification staticAnalysis assembleDebug assembleRelease --no-daemon --console=plain
```

- **Result:** `BUILD SUCCESSFUL in 1m 19s` (`101 actionable tasks: 55 executed, 46 up-to-date`)
- **Configuration cache:** `Configuration cache entry stored.`
- **Unit tests (`testDebugUnitTest`):** **37 suites / 225 tests passing** (`0` failures, `0` errors, `0` skipped)
  - `AiApiClientAuthTest`: `3/3` passing with URL structure + non-blank token assertions and `https://ci.example.invalid/` mock host
- **Coverage gate (`jacocoCoreCoverageVerification`):** **PASSED** (`LINE COVEREDRATIO >= 0.70`)

| JaCoCo Scope | Line Coverage | Branch Coverage |
|---|---|---|
| **Core Business Logic** | `5,214 / 6,334` (**82.32%**) | `2,372 / 4,042` (**58.68%**) |
| **Full Application** | `7,885 / 13,788` (**57.19%**) | `3,237 / 7,600` (**42.59%**) |
| **Service Layer** | `636 / 2,408` (**26.41%**) | `272 / 1,356` (**20.06%**) |

| Static Analysis Tool | Findings |
|---|---|
| **Checkstyle `14.5.0`** | **0 errors**, `91` warnings |
| **PMD `7.24.0`** | **170 total** (`6` P1 intentional `null` contracts, `164` P3) |
| **SpotBugs `4.10.5`** | **97 findings** |

| APK Artifact | Size | SHA-256 |
|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` | `102,890,308` bytes (`98.12 MB`) | `25F55B9BA417C3D67A6BA55103ED0DC7A744FDC4E848019B7FBDA53E784DBFFE` |
| `app/build/outputs/apk/release/app-release-unsigned.apk` | `97,596,262` bytes (`93.08 MB`) | `2AED4A13D935C34F465F509CD2D1CC03E228E268CE64486F51D3C8FBFD26317C` |

---

## 2. Repository & Workflow Hygiene Checks

- **Gradle wrapper executable mode:** `git ls-files --stage gradlew` → `100755 ef07e0162b183eb9d19a2c9ba7035c283af9f8dd 0 gradlew`
- **Workflow YAML validation:** Both `.github/workflows/android-ci.yml` and `.github/workflows/release.yml` validated with **SnakeYAML `2.3`**, confirming single-line `packages: 'platform-tools platforms;android-37.0 build-tools;36.0.0'`, all four reserved `.invalid` backend environment variables, least-privilege permissions (`contents: read` for CI, `contents: write` for release), and honest missing-report fallbacks in inline Python summary scripts.
- **Secrets & build hygiene:** `local.properties` remains gitignored (`.gitignore:5`); no real tokens, signing keys, or `build/` outputs are committed; `git diff --check` passed cleanly.
- **Release build note:** `minifyReleaseWithR8` emitted one benign upstream warning from `play-services-location-21.3.0-runtime.jar` (`Companion` not found in `internal.location.zze`) and `stripReleaseDebugSymbols` noted `libmaplibre.so` and `libmlkit_google_ocr_pipeline.so` were packaged unstripped — both succeeded cleanly with exit code `0`.

---

## 3. Live GitHub Actions Execution Evidence

### Verified Phase D CI Run — Android CI Run #3 (Completed & Passed)
- **Run URL:** [GitHub Actions Run #50754864415](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/50754864415) (`Android CI`, **Run #3**)
- **PR / Commit:** PR #13 (`feature/scd-phase-d-cicd` at `a584aef`, merged into `integration/progressive-import` at `1a3db0807da9ec46a493b7badf2067d031035995`)
- **Status:** **Success**
- **Verification steps configured in that Phase D workflow (`a584aef`):**
  - Checkout (`actions/checkout@v7`), Temurin JDK 21 (`actions/setup-java@v6`), Android SDK 37 (`android-actions/setup-android@v4.0.4`), Gradle cache (`gradle/actions/setup-gradle@v6`)
  - `./gradlew testDebugUnitTest jacocoTestReport jacocoCoreCoverageVerification staticAnalysis assembleDebug --no-daemon --console=plain`
  - Zero-Checkstyle-error verification + Markdown summary published to `$GITHUB_STEP_SUMMARY`
- **Artifacts configured & uploaded by Phase D Run #3:**
  - `pitstop-pro-debug-apk` (`app/build/outputs/apk/debug/app-debug.apk`, 30-day retention)
  - `pitstop-pro-quality-reports` (JUnit XML, JaCoCo Core/Full/Service, Checkstyle, PMD, SpotBugs, 14-day retention)

### Verified Phase E CI Run — Android CI Run #7 (Completed & Passed)
- **Run URL:** [GitHub Actions Run #50766413211](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/50766413211) (`Android CI`, **Run #7**)
- **PR / Branch / Commit:** PR #14 (`feature/scd-phase-e-delivery`, commit `ecc1d26b88bbe61a35f5c8d47c69580c0b187b5f`)
- **Status:** **Success** — all workflow steps completed cleanly remotely.
- **Confirmed passing remote steps:**
  - Unit tests (`testDebugUnitTest`), coverage gate (`jacocoCoreCoverageVerification`), and static analysis (`staticAnalysis`)
  - `verifyJavadocCompleteness` (public-API Javadoc completeness gate added in `2779408`)
  - `generateDebugJavadoc` (HTML API docs generation added in `a3fc691`)
  - `assembleDebug`
  - Debug APK, Javadoc HTML, and Quality Reports artifact uploads
- **Artifacts confirmed uploaded by Phase E Run #7:**
  - `pitstop-pro-debug-apk`
  - `pitstop-pro-javadoc`
  - `pitstop-pro-quality-reports`
- *Scope & transparency note:* Exact numeric metrics recorded in Section 1 (`37/225` unit tests, `82.32%` core-logic line coverage, `0` Checkstyle errors / `91` warnings, `170` PMD, `97` SpotBugs) and Phase E local Javadoc metrics (`0` AST violations, `294` HTML API pages) are **local verification measurements**. Both Run #3 (`50754864415`) and Run #7 (`50766413211`) are recorded from verified passing GitHub Actions runs on this private repository; raw runner console logs and downloadable artifact zip contents are not accessible via unauthenticated CLI from this local workspace.

| Live Check | Status | Run URL / Evidence |
|---|---|---|
| Phase D `android-ci.yml` — **Run #3** (PR #13, `1a3db08`) | **Passed** | https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/50754864415 |
| Phase D Run #3 artifacts (`pitstop-pro-debug-apk`, `pitstop-pro-quality-reports`) | **Configured in passing Run #3** | See Run #3 URL above |
| Phase E `android-ci.yml` — **Run #7** (PR #14, `ecc1d26`) | **Passed** | https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/50766413211 |
| Phase E Run #7 confirmed artifacts (`pitstop-pro-debug-apk`, `pitstop-pro-javadoc`, `pitstop-pro-quality-reports`) | **Confirmed uploaded in passing Run #7** | See Run #7 URL above |
| PR #15 CI APK (**Android CI Run #11**) emulator verification (`PitStop_CI_Run11_API_37`) | **Passed (`7/7` checks)** | APK SHA-256 `724EFB3E...EE369245`; merged at `3b7ba29` |
| Branch protection required check enabled | **Pending (manual GitHub UI)** | — |
| First `release.yml` execution on tag `v1.0.0` | **Passed — Release Run #1** | https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51092684061 |

---

## 4. Post-Phase-E Fix Verification — PR #15 / Android CI Run #11

Merged into `integration/progressive-import` at `3b7ba29` (`25312ed` dynamic Settings/About version labels; `8c1d2bc` multi-block & adjacent-column Receipt OCR price parsing):

- **Downloaded CI artifact (`pitstop-pro-debug-apk (1).zip`):**
  - `app-debug.apk`: `102,745,027` bytes, SHA-256 `724EFB3E447C9838C3717AF8EC6C003CD503BD98ADC9712EA5742852EE369245` *(distinct from Run #7 `4DEA97A0...` and local builds)*.
- **Fresh API 37 emulator test (`PitStop_CI_Run11_API_37` / `emulator-5558`):** **`7/7` PASS**
  - Settings subtitle displayed `v1.0 • Local SQLite Storage`; About dialog displayed `PitStop Pro v1.0` (matching Run #11 `versionName = "1.0"` dynamically).
  - Synthetic PSO receipt selected via Android 17 Photo Picker produced **`100% (5/5 fields)`** via on-device ML Kit OCR + `ReceiptTextParser.reconstructVisualLines(...)`: Merchant `PSO FILLING STATION`, Date `21/12/2026`, Amount `3010`, Litres `10.00`, Price/L `301` *(up from Run #7's `80% / 4 of 5` with `0.00` price)*.
  - All extracted fields remained editable (`enabled=true`, `focusable=true`, `clickable=true`); closing without confirming kept Expenses at `PKR 0`.
  - Logcat (`44,082` lines): **`0`** `FATAL EXCEPTION`, **`0`** ANRs, **`0`** `PitStop*`/`AndroidRuntime` errors, **`0`** `PitStop*` warnings.

---

## 5. Local `release/v1.0.0` Pre-Release Verification (`versionCode = 2`, `versionName = "1.0.0"`)

**Command executed:**
```powershell
.\gradlew.bat testDebugUnitTest jacocoTestReport jacocoCoreCoverageVerification staticAnalysis verifyJavadocCompleteness generateDebugJavadoc assembleDebug assembleRelease --no-daemon --console=plain
```

- **Result:** `BUILD SUCCESSFUL in 1m 42s` (`103 actionable tasks: 53 executed, 50 up-to-date`, configuration cache stored)
- **Unit tests (`testDebugUnitTest`):** **`38` suites / `232` tests passing** (`0` failures, `0` errors, `0` skipped)
  - Includes `ReceiptTextParserTest` (`8/8`), `SettingsVersionLabelTest` (`2/2`, verifying `BuildConfig.VERSION_NAME == "1.0.0"` and `v1.0.0 • Local SQLite Storage`), and `ScdArchitectureComplianceTest` (`7/7`).
- **Coverage gate (`jacocoCoreCoverageVerification`):** **PASSED** (`LINE COVEREDRATIO >= 0.70`)

| JaCoCo Scope | Line Coverage | Branch Coverage |
|---|---|---|
| **Core Business Logic** | `5,294 / 6,403` (**82.68%**) | `2,422 / 4,092` (**59.19%**) |
| **Full Application** | `7,964 / 13,879` (**57.38%**) | `3,285 / 7,666` (**42.85%**) |
| **Service Layer** | `636 / 2,421` (**26.27%**) | `272 / 1,368` (**19.88%**) |

| Verification Check | Result |
|---|---|
| **Checkstyle `14.5.0`** | **0 errors**, `91` warnings |
| **PMD `7.24.0`** | `171` total (`6` intentional P1 `null` contracts, `0` P2, `165` P3) |
| **SpotBugs `4.10.5`** | `97` findings |
| **`verifyJavadocCompleteness`** | **PASSED** (`0` violations) |
| **`generateDebugJavadoc`** | **PASSED** (`305` HTML files) |
| **`lintVitalRelease`** | **PASSED** |

| Local Release-Prep APK Artifact | Size | SHA-256 |
|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` | `102,745,039` bytes (`97.99 MB`) | `6152B7A68EECD221DCE054E35606691D3C7DAAA432F98A922DC1886748C558A9` |
| `app/build/outputs/apk/release/app-release-unsigned.apk` | `97,597,206` bytes (`93.08 MB`) | `60F45975AAF9E988086029B6028F9268C85F8FEFADEDDB1082EF8AC31025BFF4` |

*(Release build note: R8 emitted the same benign upstream `play-services-location-21.3.0-runtime.jar` `Companion` warning and succeeded cleanly with exit code `0`.)*


## 6. Final Main-Branch and Published Release Evidence (22 December 2026)

### Main Android CI Run #17
- **Run:** [51089428056](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51089428056) — completed successfully on main commit `bd21572146da1bb9041297559886b54e85242c89`.
- **Checks:** unit tests; JaCoCo core coverage gate; Checkstyle, PMD and SpotBugs execution; Javadoc completeness and HTML generation; debug APK packaging and artifact uploads.
- **Uploaded artifacts:** `pitstop-pro-debug-apk`, `pitstop-pro-javadoc` (305 HTML files) and `pitstop-pro-quality-reports`.

### Tag-triggered Release Run #1
- **Run:** [51092684061](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51092684061) — completed successfully on tag `v1.0.0` targeting the same main commit.
- **Tests:** 38 suites / 232 tests; 0 failures, 0 errors, 0 skipped.
- **JaCoCo:** core line 5,294/6,403 (82.68%); core branch 2,421/4,092 (59.16%); full app line 7,970/13,879 (57.42%); full app branch 3,289/7,666 (42.90%); service line 636/2,421 (26.27%); service branch 272/1,368 (19.88%).
- **Static analysis:** Checkstyle 0 errors / 91 warnings; PMD 171 findings (6 intentional P1 null contracts, 165 P3); SpotBugs 97 findings. Analysis completed; the remaining findings are disclosed technical debt, not a zero-finding claim.
- **Published assets:** `pitstop-pro-v1.0.0-debug.apk` (102,745,039 bytes; SHA-256 `31501c93f5289a08a7a9d927b9bb8d3eb981b9cb6f60680d8aa42fb8aa851ce5`); `pitstop-pro-v1.0.0-release-unsigned.apk` (97,597,206 bytes; SHA-256 `632b2fbd617fe073b8e08bef5142fc51d0e6da3162f1b0fb4896aa0245e7ba66`); and `SHA256SUMS.txt`.
- **GitHub Release:** [v1.0.0](https://github.com/SaimAli0001/PitStop-Pro-SCD/releases/tag/v1.0.0). The debug APK is installable; the release APK is unsigned because no signing keystore is configured.
- **Package adaptation:** The course accepted the Android application as the executable package, so no desktop `java -jar` deliverable is required.

The exact XML/HTML reports were downloaded from the Release Run #1 verification artifact. The archived report bundle is included in the closeout material; the release evidence is not based solely on historical Phase D/Phase E checkpoint values.
