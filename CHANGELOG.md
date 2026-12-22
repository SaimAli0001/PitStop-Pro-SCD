# Changelog

All notable changes to **PitStop Pro SCD** are documented in this file.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and release versioning follows [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0] - 2026-12-21

> **Release preparation:** `versionCode = 2`, `versionName = "1.0.0"` on branch `release/v1.0.0` (based on `integration/progressive-import` commit `3b7ba29`, merged PRs `#1`–`#15`). Tagging `v1.0.0` and promoting to `main` remain pending PR merge.

### Added
- **Module 1 — Vehicle Management (`PR #2`):** Multi-vehicle CRUD, active vehicle selection, odometer updates, vehicle archiving/deletion, and vehicle profile screens.
- **Module 2 — Trip Tracking & GPS (`PR #3`):** Automatic and manual GPS trip tracking, foreground `TripTrackingService`, `ActivityTransitionManager`, `AutoDriveDetector`, `ProvisionalTripBuffer`, route map visualization (MapLibre/OpenFreeMap), and trip history filtering.
- **Module 3 — Fuel & Petrol Stations (`PR #4`):** Fuel logging with one-to-one expense records, deletion with odometer recalculation, petrol station detection (Overpass + local fallback), cached/live Pakistan fuel price lookup (ek litre), and on-device receipt OCR scanning (ML Kit).
- **Module 4 — Maintenance Management (`PR #5`):** Kilometre/date/combined scheduling, status transitions, service history, reminders, `MaintenanceAlertWorker`, and notification workflows.
- **Module 5 — Final Hub & AI Assistant (`PR #6`):** `PitStopDatabase` (12 entities, 8 DAOs), `EntityMapper`, `RepositoryProvider`, `NotificationHelper`, JSON ZIP backup export/import, and FastAPI/Cohere AI diagnostic assistant client (`AiApiClient`).
- **SCD Phase A — Design & Coding Standards (`PR #10`, `docs/phase-a/`):** EBC architecture compliance, documented design patterns, method contracts/validation, custom exceptions, `PitStopLogger`, CSV export codec (`CsvRecordCodec`), and SAF export integration.
- **SCD Phase B — Testing & Coverage (`PR #11`, `docs/phase-b/`):** JaCoCo `0.8.16` full/core/service reporting, 35 JUnit 4 / Robolectric suites (208 tests at Phase B; now **38 suites / 232 tests** after Phases C & PR #15), boundary-value & equivalence-partition testing, and three authentic Red → Green TDD cycles (`DEF-005`–`DEF-007`, `> 82%` core-logic line coverage).
- **SCD Phase C — Static Analysis & Refactoring (`PR #12`, `docs/phase-c/`):** Checkstyle `14.5.0`, PMD `7.24.0`, and SpotBugs `4.10.5` integration; `ActivityTransitionManager.unregister` permission guard (`61920f0`); three isolated refactorings:
  - `5a8cf85` — Extracted 12 per-table validation helpers and `validateMediaReference` in `BackupImportManager`.
  - `f3d51fa` — Consolidated triplicated Haversine formula into pure-Java `utils/GeoUtils` (+5 tests in `GeoUtilsTest`).
  - `a89698b` — Replaced `TripRepository.resolveFilterRangeMillis` conditional chain with `TripFilterPreset` enum, `parseCustomRangeMillis`, and `PitStopLogger.warn` (+12 tests in `TripFilterRangeTest`).
- **SCD Phase D — CI/CD & Release Engineering (`PR #13`, `docs/phase-d/`):**
  - Configuration-cache-safe `local.properties → environment variable → default` resolution for `AI_BACKEND_*` settings (`870ac0c`).
  - Native `jacocoCoreCoverageVerification` Gradle task enforcing ≥ 70% core-logic line coverage (`870ac0c`).
  - Executable `gradlew` mode `100755` for Linux CI runners (`7c4dcdc`).
  - GitHub Actions CI workflow (`.github/workflows/android-ci.yml`, verified in Run #3) and tag-triggered release workflow (`.github/workflows/release.yml`).
- **SCD Phase E — Javadoc, Documentation & Delivery (`PR #14`, `docs/`):**
  - `generateDebugJavadoc` HTML API generation (`294` pages) and `verifyJavadocCompleteness` AST check (`0` violations across `259` public types) enforced in Gradle and CI (verified in Android CI Run #7).
  - Rewritten `README.md`, one-page `docs/user-guide.md`, final project report (`docs/final-report.md` / `docs/final-report.pdf`), `docs/demo-script.md`, and `docs/contribution-evidence.md`.

### Fixed
- Eliminated duplicate maintenance notification dispatch and stabilized reminder evaluation (`PR #7`).
- Hardened backup import media cleanup and fail-safe `null` reference-state handling (`PR #8`, `BackupImportManager`).
- Stabilized Clear Data / Backup Restore lifecycle coordination (`PR #9`, `AppLifecycleQuiesceCoordinator`, `StationPromptActionReceiver`, `ActivityTransitionManager`).
- Fixed `MissingPermission` Android Lint error in `ActivityTransitionManager.unregister` (`61920f0`).
- Derived Settings subtitle and About dialog version labels dynamically from `BuildConfig.VERSION_NAME` (`PR #15`, `25312ed`, +2 tests in `SettingsVersionLabelTest`).
- Improved receipt OCR price-per-litre extraction for multi-block and adjacent-column layouts via bounding-box visual-row reconstruction (`PR #15`, `8c1d2bc`, `ReceiptTextParser.reconstructVisualLines`, `ReceiptOcrProcessor`, +5 tests in `ReceiptTextParserTest`; verified `100% (5/5)` extraction on Android CI Run #11 APK).

### Changed
- Updated `AiApiClientAuthTest` to validate HTTPS URL structure and non-blank token without coupling unit tests to a private development hostname (`870ac0c`).
- Bumped `versionCode` from `1` to `2` and `versionName` from `"1.0"` to `"1.0.0"` in `app/build.gradle.kts` for release `v1.0.0`.

### Known Limitations
- Academic release: no private release signing keystore is committed to the repository; `assembleRelease` produces an unsigned R8-optimized release APK (`app-release-unsigned.apk`) alongside the installable debug-signed APK (`app-debug.apk`).
- Real production AI backend tokens are never injected into CI builds or uploaded APK artifacts (CI builds use reserved `.invalid` placeholder URLs and display an expected offline notice).
- `android.lint` reports one pre-existing local `PropertyEscape` error in gitignored `local.properties:1` (machine-specific path separator, zero code errors).
