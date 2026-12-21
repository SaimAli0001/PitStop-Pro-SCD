# Changelog

All notable changes to **PitStop Pro SCD** are documented in this file.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and release versioning follows [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased] — Planned `1.0.0`

> **Release status:** Not yet tagged or published. The `versionName = "1.0.0"` bump, `release/v1.0.0` branch, annotated tag `v1.0.0`, and GitHub Release will be created after Phase D merges into `integration/progressive-import`.

### Added
- **Module 1 — Vehicle Management:** Multi-vehicle CRUD, active vehicle selection, odometer updates, and vehicle profile screens.
- **Module 2 — Trip Tracking & GPS:** Automatic and manual GPS trip tracking, foreground `TripTrackingService`, `ActivityTransitionManager`, `AutoDriveDetector`, `ProvisionalTripBuffer`, route map visualization (MapLibre), and trip history filtering.
- **Module 3 — Fuel & Petrol Stations:** Fuel logging with one-to-one expense records, deletion with odometer recalculation, petrol station detection (Overpass + local fallback), fuel price lookup, and receipt OCR scanning (ML Kit).
- **Module 4 — Maintenance Management:** Kilometre/date/combined scheduling, status transitions, service history, reminders, `MaintenanceAlertWorker`, and notification workflows.
- **Module 5 — Final Hub & AI Assistant:** `PitStopDatabase` (12 entities, 8 DAOs), `EntityMapper`, `RepositoryProvider`, `NotificationHelper`, JSON ZIP backup export/import, and FastAPI/Cohere AI diagnostic assistant client (`AiApiClient`).
- **SCD Phase A — Design & Coding Standards (`docs/phase-a/`):** EBC architecture compliance, documented design patterns, method contracts/validation, custom exceptions, `PitStopLogger`, CSV export codec (`CsvRecordCodec`), and SAF export integration.
- **SCD Phase B — Testing & Coverage (`docs/phase-b/`):** JaCoCo `0.8.16` full/core/service reporting, 35 JUnit 4 / Robolectric suites (208 baseline tests), boundary-value & equivalence-partition testing, and two Red → Green TDD cycles (> 82% core-logic line coverage).
- **SCD Phase C — Static Analysis & Refactoring (`docs/phase-c/`):** Checkstyle `14.5.0`, PMD `7.24.0`, and SpotBugs `4.10.5` integration; `ActivityTransitionManager.unregister` permission guard (`61920f0`); three isolated refactorings:
  - `5a8cf85` — Extracted 12 per-table validation helpers and `validateMediaReference` in `BackupImportManager`.
  - `f3d51fa` — Consolidated triplicated Haversine formula into pure-Java `utils/GeoUtils` (+5 tests in `GeoUtilsTest`).
  - `a89698b` — Replaced `TripRepository.resolveFilterRangeMillis` conditional chain with `TripFilterPreset` enum, `parseCustomRangeMillis`, and `PitStopLogger.warn` (+12 tests in `TripFilterRangeTest`).
- **SCD Phase D — CI/CD & Release Engineering (`docs/phase-d/`):**
  - Configuration-cache-safe `local.properties → environment variable → default` resolution for `AI_BACKEND_*` settings (`870ac0c`).
  - Native `jacocoCoreCoverageVerification` Gradle task enforcing ≥ 70% core-logic line coverage (`870ac0c`).
  - Executable `gradlew` mode `100755` for Linux CI runners (`7c4dcdc`).
  - GitHub Actions CI workflow (`.github/workflows/android-ci.yml`) and tag-triggered release workflow (`.github/workflows/release.yml`) (`87664db`).

### Fixed
- Eliminated duplicate maintenance notification dispatch and stabilized reminder evaluation.
- Hardened backup import media cleanup and fail-safe `null` reference-state handling (`BackupImportManager`).
- Stabilized Clear Data / Backup Restore lifecycle coordination (`AppLifecycleQuiesceCoordinator`, `StationPromptActionReceiver`, `ActivityTransitionManager`).
- Fixed `MissingPermission` Android Lint error in `ActivityTransitionManager.unregister` (`61920f0`).

### Changed
- Updated `AiApiClientAuthTest` to validate HTTPS URL structure and non-blank token without coupling unit tests to a private development hostname (`870ac0c`).

### Known Limitations
- No release signing keystore is committed to the repository; `assembleRelease` produces an unsigned release APK (`app-release-unsigned.apk`) alongside the installable debug-signed APK (`app-debug.apk`).
- Real production AI backend tokens are never injected into CI builds or uploaded APK artifacts.
- `android.lint` reports one pre-existing local `PropertyEscape` error in gitignored `local.properties:1` (machine-specific path separator, zero code errors).
