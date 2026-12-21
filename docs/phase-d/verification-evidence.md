# PitStop Pro SCD — Phase D Verification Evidence

**Branch:** `feature/scd-phase-d-cicd`
**Base commit:** `c7f9a71`
**Infrastructure commits:**
- `870ac0c` — `build: add CI-safe backend configuration and core coverage gate`
- `7c4dcdc` — `build: make Gradle wrapper executable`
- `87664db` — `ci: add Android CI and release workflows`

---

## 1. Local Gradle Verification (Actual Output)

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
- **Workflow structural & inline script checks:**
  - `.github/workflows/android-ci.yml`: no tabs, no trailing whitespace, EOF newline present, required top-level keys (`name`, `on`, `permissions`, `jobs`, `steps`) verified, inline Python summary script AST-parsed (`106` lines) and verified against real local XML reports (`37 suites / 225 tests`, Checkstyle `0` errors / `91` warnings, PMD `170`, SpotBugs `97`).
  - `.github/workflows/release.yml`: no tabs, no trailing whitespace, EOF newline present, required top-level keys verified, inline Python summary script AST-parsed (`50` lines).
  - *Note:* `PyYAML` is not installed in the local Python environment, so full YAML AST parsing will be definitively exercised on the first GitHub Actions run.
- **Secrets & build hygiene:** `local.properties` remains gitignored (`.gitignore:5`); no real tokens, signing keys, or `build/` outputs are committed; `git diff --check` passed cleanly.
- **Release build note:** `minifyReleaseWithR8` emitted one benign upstream warning from `play-services-location-21.3.0-runtime.jar` (`Companion` not found in `internal.location.zze`) and `stripReleaseDebugSymbols` noted `libmaplibre.so` and `libmlkit_google_ocr_pipeline.so` were packaged unstripped — both succeeded cleanly with exit code `0`.

---

## 3. Live GitHub Actions Execution — PENDING

> **Important:** `feature/scd-phase-d-cicd` has **not yet been pushed**, and **no `v1.0.0` tag or GitHub Release has been created**. Live CI run URLs, artifact download confirmations, and release links will be recorded here only after the first real GitHub Actions executions complete.

| Live Check | Status | Run URL / Evidence |
|---|---|---|
| First `android-ci.yml` push run on `feature/scd-phase-d-cicd` | **Pending** | — |
| Pull request check targeting `integration/progressive-import` | **Pending** | — |
| Downloadable `pitstop-pro-debug-apk` & `pitstop-pro-quality-reports` artifacts | **Pending** | — |
| Branch protection required check enabled | **Pending (manual GitHub UI)** | — |
| First `release.yml` execution on tag `v1.0.0` | **Pending (post-merge)** | — |
