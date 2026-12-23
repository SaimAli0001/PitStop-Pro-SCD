# PitStop Pro SCD

> **Your car. Your care. Your control.**

[![Android CI](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/workflows/android-ci.yml)

**PitStop Pro SCD** is a local-first Android application built in Java and XML for managing multi-vehicle ownership — GPS trip estimation, fuel logging and full-tank economy, maintenance scheduling and alerts, categorized expenses, on-device receipt OCR, and optional AI vehicle-care guidance — developed for **SE321 Software Construction & Development** (BS Software Engineering, 5th Semester, Air University Islamabad; submitted to **Ma’am Hina Khan**).

Core records live locally on the device in **Room SQLite** with **zero account requirement** and full offline usability.

---

## v1.0.0 Release Status

<escape>**Published:** 22 December 2026. PR #17 merged into `main`, tag `v1.0.0` points to `bd21572146da1bb9041297559886b54e85242c89`, and the tag-triggered release workflow completed successfully.</escape>

- [GitHub Release v1.0.0](https://github.com/SaimAli0001/PitStop-Pro-SCD/releases/tag/v1.0.0) includes an installable debug-signed APK, an unsigned R8 release APK, and `SHA256SUMS.txt`.
- Final release run: 38 suites / 232 tests, 82.68% core line coverage, 0 Checkstyle errors, PMD 171 findings, and SpotBugs 97 findings.
- Javadoc generation in main CI Run #17 produced 305 HTML files; the subsequent post-PR #21 main CI Run #23 also completed successfully and uploaded a fresh Javadoc artifact.

**Package note:** PitStop Pro is a native Android application. The accepted course package is the Android APK; a desktop `java -jar` deliverable is not part of this project.

## Implemented Features

- **Vehicle Management & Archiving:** Register, edit, switch active vehicle, adjust estimated odometer with audit history (`odometer_adjustments`), archive/restore vehicles, and permanently delete archived vehicles with cascading cleanup.
- **Trip Tracking & Route Maps:** Opt-in automatic driving detection (`ActivityTransitionManager` + `AutoDriveDetector` + `ProvisionalTripBuffer`), foreground `TripTrackingService` notification, multi-vehicle confirmation, manual trip fallback, period filters (`Today`, `Last 3 Days`, `This Week`/`Last 7 Days`, `This Month`, `Last 30/90 Days`, custom ranges via `TripFilterPreset`), and geographic route rendering with **MapLibre Native + OpenFreeMap**.
- **Fuel Logging & Economy:** One-to-one transactional `ExpenseEntity` + `FuelRecordEntity` records, petrol-station dwell prompts (`Yes`/`No`/`Later`) backed by **Overpass API** + offline dataset fallback, suggested fuel prices via **Eklitre** (with manual override), deletion with odometer recalculation, and **full-tank-to-full-tank** fuel economy calculation.
- **Maintenance & Alerts:** Kilometre, calendar-day, and combined service intervals; status evaluation (`NOT_CONFIGURED`, `ON_TRACK`, `DUE_SOON`, `OVERDUE`); service logging with optional linked expense; periodic `MaintenanceAlertWorker` reminders; snooze/dismiss preview screen.
- **Expenses & Receipt OCR:** Categorized spending ledger, search/category filtering, dynamic monthly spending chart, and **on-device ML Kit Text Recognition** draft-review-confirm receipt scanning.
- **AI Care Assistant:** Optional Retrofit client (`AiApiClient`) sending sanitized, PII- and GPS-free vehicle context to an external FastAPI/Cohere backend with structured guidance, safety disclaimers, and graceful offline handling.
- **Backup, Restore & CSV Export:** Lossless **JSON SAF ZIP** backup/restore (all 12 Room tables + vehicle photos/receipts, pre-restore snapshot, rollback-safe media handling, lifecycle quiescing) and **RFC-4180 CSV export-only** fuel and expense ledgers.

---

## Architecture & Design Patterns

The codebase follows the **Entity–Boundary–Control (EBC)** architecture enforced automatically by `ScdArchitectureComplianceTest` (`7/7` passing):

- **Entity (`entity/`):** Pure domain classes (`Vehicle`, `Trip`, `LocationSample`, abstract `Expense`, `FuelRecord`, `ServiceRecord`, `GeneralExpense`, `MaintenanceItem`, `ReceiptData`, `DiagnosticSession`, `Reminder`, `PetrolStation`).
- **Boundary (`boundary/`, `boundary/view/`, `adapter/`):** Activities, Fragments, custom Views, and 12 `RecyclerView` adapters with zero direct database/DAO dependencies.
- **Control (`control/`):** Controllers (`DashboardController`, `VehicleController`, `TripTrackingController`, `FuelController`, `MaintenanceController`, `ExpenseController`, `AIAdvisorController`, `SettingsController`) and pure calculation engines (`FuelEconomyCalculator`, `OdometerRecalculationEngine`, `AutoDriveDetector`, `StationDwellDetector`, `LocationSampleFilter`).
- **Data (`data/`):** Room database (`PitStopDatabase`), 8 DAOs, 12 `@Entity` tables, `EntityMapper`, 9 repositories (including `AppDataRepository`), backup/CSV codecs, and remote providers.
- **Verified Patterns:** Repository, Strategy (`StationLookupProvider`, `FuelPriceProvider`, `FuelPriceCache`), Observer (`LiveData<LiveTrackingState>`), Singleton (`PitStopDatabase`, `AiApiClient`, `RepositoryProvider`, `MockDataProvider`), Adapter (12 `RecyclerView` adapters), and Static Factory (`EntityMapper`, `AiApiClient`).
- **Reliability & Standards:** Custom exception hierarchy (`PitStopException`, `ValidationException`, `BackupPersistenceException`), centralized `PitStopLogger`, `DB_EXECUTOR` serialized writes, and `AppLifecycleQuiesceCoordinator` generation tokens preventing stale writes during Clear Data or Backup Restore.

---

## Technology Stack

| Layer | Technology / Version |
|---|---|
| Language / Toolchain | Java `11` source/target · JDK `21` unit-test & Javadoc toolchain |
| Build System | Android Gradle Plugin `9.5.3` · Gradle `9.6.0` (configuration cache enabled) |
| Android SDK | `minSdk 26` · `compileSdk 37` · `targetSdk 37` |
| UI & Lifecycle | AppCompat `1.8.0` · Material `1.14.0` · ConstraintLayout `2.2.2` · Activity KTX `1.13.0` · LiveData `2.8.7` |
| Persistence | Room `2.7.1` (SQLite, schema `v1` exported to `app/schemas/`) |
| Location & Background | Play Services Location `21.3.0` · WorkManager `2.10.0` |
| Maps & Station Lookup | MapLibre Native `13.8.0` · OpenFreeMap (`liberty` / `dark` styles) · OSM Overpass API + `LocalStationDatasetProvider` |
| Fuel Prices | Eklitre API (`EklitreFuelPriceProvider`) + 6-hour SharedPreferences cache |
| OCR | Google ML Kit Text Recognition `16.0.1` (on-device) |
| Networking & JSON | Retrofit `2.11.0` · OkHttp `4.12.0` · Gson `2.11.0` |
| Testing & Quality | JUnit `4.13.2` · Robolectric `4.14.1` · JaCoCo `0.8.16` · Checkstyle `14.5.0` · PMD `7.24.0` · SpotBugs `4.10.5` |

---

## Repository Structure

```text
PitStop-Pro-SCD/
├── .github/workflows/
│   ├── android-ci.yml              # Push/PR verification, coverage gate, static analysis, Javadoc, debug APK
│   └── release.yml                 # Tag-triggered (v*.*.*) APK packaging & GitHub Release workflow
├── app/
│   ├── build.gradle.kts            # App config, JaCoCo, static analysis, Javadoc & completeness gate
│   ├── schemas/                    # Exported Room database schema (v1: 1.json)
│   └── src/
│       ├── main/java/com/example/pitstoppro/
│       │   ├── MainActivity.java
│       │   ├── PitStopApplication.java
│       │   ├── adapter/            # 12 RecyclerView adapters
│       │   ├── boundary/           # Activities, Fragments, dialog helpers & custom views/
│       │   ├── control/            # Controllers & pure calculation/detection engines
│       │   ├── data/               # backup/, dao/, database/, local/entity/, mapper/, remote/, repository/
│       │   ├── entity/             # Pure SCD domain entities & status enums
│       │   ├── exception/          # PitStopException hierarchy
│       │   ├── service/            # Tracking service, receivers, worker, OCR, Overpass & notifications
│       │   └── utils/              # GeoUtils, FormatUtils, PitStopLogger, ImageLoadUtils, helpers
│       └── test/                   # 38 JVM & Robolectric unit test suites (232 tests)
├── config/
│   ├── checkstyle/                 # checkstyle.xml & javadoc-completeness.xml
│   ├── pmd/ruleset.xml             # PMD 7 ruleset
│   └── spotbugs/exclude.xml        # Generated-artifact & DTO exclusion filter
├── docs/
│   ├── user-guide.md               # Concise one-page end-user guide
│   ├── phase-a/                    # Patterns, contracts, error handling & concurrency
│   ├── phase-b/                    # Test plan, techniques, defect log, TDD & JaCoCo PDFs
│   ├── phase-c/                    # Static analysis, smell register, refactorings & metrics
│   └── phase-d/                    # CI/CD report, pipeline architecture, release process & evidence
├── CHANGELOG.md
├── build.gradle.kts
├── settings.gradle.kts
└── gradle/libs.versions.toml
```

---

## Prerequisites & Local Setup

- **Android Studio** (with Android SDK Platform `37`, Build Tools `36.0.0`, and JDK `21`).
- **Git** (wrapper `gradlew` is committed as executable `100755`).
- Physical Android phone (`API 26+`) recommended for real GPS and Activity Recognition behavior; emulator works for UI, database, OCR image import, and unit tests.

```bash
git clone https://github.com/SaimAli0001/PitStop-Pro-SCD.git
cd PitStop-Pro-SCD
git checkout main
```

### AI Backend Configuration (No Secrets Committed)

The **FastAPI / Cohere AI backend is maintained separately** and is **not bundled** inside this Android repository. Without it, all local vehicle, trip, fuel, maintenance, expense, OCR, and backup features continue to work normally; only AI Care Assistant requests show an unreachable/unavailable message.

Gradle resolves four optional settings in configuration-cache-safe order:
**`local.properties` → environment variable → built-in safe default**

| Key | Purpose | Default (if unset) |
|---|---|---|
| `AI_BACKEND_BASE_URL` | Debug backend HTTPS base URL (trailing `/`) | `http://10.0.2.2:8000/` |
| `AI_BACKEND_ACCESS_TOKEN` | Debug Bearer token for protected AI endpoints | `""` |
| `AI_BACKEND_RELEASE_URL` | Release backend HTTPS base URL (trailing `/`) | `https://api.pitstoppro.invalid/` |
| `AI_BACKEND_RELEASE_ACCESS_TOKEN` | Release Bearer token | `""` |

Add local overrides to gitignored `local.properties` (never commit real tokens or private hostnames):

```properties
sdk.dir=<path-to-android-sdk>
AI_BACKEND_BASE_URL=https://your-backend.example.invalid/
AI_BACKEND_ACCESS_TOKEN=your-dev-token
```

> **Note:** `AiApiClientAuthTest` checks HTTPS URL structure, trailing slash, parsed host, and a non-blank token. CI supplies reserved `.invalid` placeholder values so real credentials are never baked into uploaded APK artifacts.

---

## Build, Test, Quality & Javadoc Commands

Run from the repository root (use `./gradlew` on macOS/Linux or `.\gradlew.bat` on Windows PowerShell):

```powershell
# Unit tests (38 suites / 232 tests)
.\gradlew.bat testDebugUnitTest --no-daemon --console=plain

# JaCoCo coverage reports (core, full app, service) + >= 70% core line gate
.\gradlew.bat jacocoTestReport jacocoCoreCoverageVerification --no-daemon --console=plain

# Checkstyle, PMD, and SpotBugs static analysis
.\gradlew.bat staticAnalysis --no-daemon --console=plain

# Strict public-API Javadoc completeness check & HTML generation
.\gradlew.bat verifyJavadocCompleteness generateDebugJavadoc --no-daemon --console=plain

# Assemble debug (installable) and release (unsigned) APKs
.\gradlew.bat assembleDebug assembleRelease --no-daemon --console=plain
```

**Key generated outputs (gitignored under `app/build/`):**
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Unsigned release APK: `app/build/outputs/apk/release/app-release-unsigned.apk`
- JaCoCo reports: `app/build/reports/jacoco/{core,full,service}/`
- Static analysis: `app/build/reports/{checkstyle,pmd,spotbugs}/`
- HTML Javadoc: `app/build/docs/javadoc/index.html`

---

## Maps, Station Lookup & Persistence Notes

- **Maps:** `PitStopRouteMapView` uses **MapLibre Native + OpenFreeMap** (`liberty` and `dark` styles) — no Google Maps API key is required.
- **Petrol Stations:** `OverpassStationLookupProvider` queries OpenStreetMap's Overpass API with Room caching (`petrol_stations`) and falls back to `LocalStationDatasetProvider` when offline.
- **Fuel Prices:** `EklitreFuelPriceProvider` fetches Pakistan fuel prices with a 6-hour `SharedPreferences` cache and manual entry fallback.
- **Database & Backup:** Room `v1` (`pitstop_pro.db`, 12 entities, 8 DAOs, foreign keys enabled). **JSON SAF ZIP** backup exports/restores all tables plus vehicle photos and receipt images with rollback safety. **CSV** exports are spreadsheet-only (they do not preserve relational IDs or subtype identity).

---

## CI/CD Workflows

- **Android CI ([android-ci.yml](.github/workflows/android-ci.yml)):** Runs on pushes (`integration/progressive-import`, `main`, `feature/**`, `release/**`), PRs (`integration/progressive-import`, `main`), and `workflow_dispatch`. Executes unit tests, JaCoCo reports, ≥ 70% core line coverage gate, static analysis (`0` Checkstyle errors), Javadoc completeness + HTML generation, and `assembleDebug`; uploads APK, Javadoc HTML, and quality report artifacts.
- **Release ([release.yml](.github/workflows/release.yml)):** Triggers on `v*.*.*` tags, runs verification plus `assembleRelease`, stages clearly labelled debug and unsigned release APKs with `SHA256SUMS.txt`, and publishes a GitHub Release. No signing keystore is committed.

---

## Documentation & Deliverables

- **Assignment 3 diagrams:** [docs/design/assignment-3-design-index.md](docs/design/assignment-3-design-index.md)
- **Latest release evidence:** [docs/quality/latest-release-run-evidence.md](docs/quality/latest-release-run-evidence.md)
- **Final submission checklist:** [docs/final-submission-checklist.md](docs/final-submission-checklist.md)

- **User Guide:** [docs/user-guide.md](docs/user-guide.md)
- **Changelog:** [CHANGELOG.md](CHANGELOG.md)
- **Phase A — Design & Coding Standards:** [Patterns](docs/phase-a/patterns.md) · [Specifications](docs/phase-a/specifications.md) · [Error Handling](docs/phase-a/error-handling.md) · [Concurrency](docs/phase-a/concurrency.md)
- **Phase B — Testing & Coverage:** [Test Plan](docs/phase-b/test-plan.md) · [Test Techniques](docs/phase-b/test-techniques.md) · [Coverage Report](docs/phase-b/coverage-report.md) · [TDD Evidence](docs/phase-b/tdd-evidence.md) · [Defect Log](docs/phase-b/defect-log.md)
- **Phase C — Static Analysis & Refactoring:** [Static Analysis](docs/phase-c/static-analysis-report.md) · [Code Smell Register](docs/phase-c/code-smell-register.md) · [Refactoring Report](docs/phase-c/refactoring-report.md) · [Before/After Metrics](docs/phase-c/before-after-metrics.md)
- **Phase D — CI/CD & Release Engineering:** [CI/CD Report](docs/phase-d/ci-cd-report.md) · [Pipeline Architecture](docs/phase-d/pipeline-architecture.md) · [Release Process](docs/phase-d/release-process.md) · [Verification Evidence](docs/phase-d/verification-evidence.md)

---

## SE321 Team & Verified Git Contributions

| Member | Student ID | Contributions Grounded in Repository History |
|---|---|---|
| **Muhammad Saim Ali** | `242288` | Project foundation, Vehicle Management (Module 1, PR #2), Trip Tracking & GPS (Module 2, PR #3), maintenance alert stabilization (PR #7), Phases A–D compliance, testing/TDD, static analysis & refactorings, CI/CD workflows (PRs #10–#13), and Phase E Javadoc/documentation. |
| **Yumna Sajal** | `242250` | Fuel, Expenses, Petrol Stations & Receipt OCR (Module 3, PR #4), Maintenance Management (Module 4, PR #5 source commit `c16f56b`), and backup media-safety fix integration (PR #8). |
| **Muhammad Asif Jan** | `242256` | Final Hub & AI Care Assistant integration (Module 5, PR #6), and reset/restore lifecycle stabilization merge (PR #9). Historic Git author display names (`Asif` / `Asif Khattak`) are confirmed by the member as his account identity. |
