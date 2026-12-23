# PitStop Pro SCD — Live Demonstration Script

> **Target duration:** **11:00 minutes** (within the **10–12 minute** window, leaving a 1-minute buffer for questions or transitions)
> **Application ID:** `com.example.pitstoppro` (`versionName = "1.0.0"`, Android 8.0+ / API 26+)
> **Architecture:** Entity–Boundary–Control (`EBC`) with offline-first Room SQLite persistence
> **Safety policy:** Use **synthetic demo data only**. Never display `local.properties`, API keys, bearer tokens, private hostnames, LAN IPs, or personal vehicle/receipt photos during the presentation.  
> **Device testing:** The team confirmed on 23 December 2026 that the final APK was tested on a physical Android device and works as expected. The remaining activity is rehearsal and live presentation.

---

## 1. Time Allocation Summary

| # | Window | Duration | Section | Primary Screens / Artifacts |
|---|---|---|---|---|
| 1 | `0:00 – 1:00` | `1:00` | Opening & Architecture Context | `HomeFragment` / Architecture overview |
| 2 | `1:00 – 2:15` | `1:15` | Vehicle Setup, Garage & Profiles | `VehicleSetupActivity`, `GarageFragment`, `VehicleProfileActivity`, `ArchivedVehiclesActivity` |
| 3 | `2:15 – 3:45` | `1:30` | Dashboard & Trip Tracking (MapLibre) | `HomeFragment`, `TripsFragment`, `TripHistoryActivity`, `TripDetailsActivity` (`PitStopRouteMapView`) |
| 4 | `3:45 – 5:15` | `1:30` | Fuel Logging, Station Flow & Economy | `RecordsFragment` → `FuelTabFragment`, `AddFuelRecordActivity` |
| 5 | `5:15 – 6:30` | `1:15` | Maintenance Schedules & Reminders | `RecordsFragment` → `MaintenanceTabFragment`, `MaintenanceDetailActivity`, `NotificationPreviewActivity` |
| 6 | `6:30 – 7:45` | `1:15` | Expenses Analytics & Receipt OCR | `RecordsFragment` → `ExpensesTabFragment`, `ReceiptScannerActivity` |
| 7 | `7:45 – 8:45` | `1:00` | AI Care Assistant & Privacy Boundary | `AssistantFragment` |
| 8 | `8:45 – 9:45` | `1:00` | Backup, CSV Export & Settings | `SettingsActivity` |
| 9 | `9:45 – 11:00` | `1:15` | Engineering Quality Proof & Wrap-Up | `docs/final-report.pdf`, main CI Run `#51089428056`, Release Run `#51092684061`, Javadoc HTML |
| | **Total** | **`11:00`** | | **Within 10–12 minute limit** |

---

## 2. Required Permissions & Safe Demo-Data Preparation

### Runtime Permissions
| Permission | Why It Is Needed | If Denied / Unavailable |
|---|---|---|
| `ACCESS_FINE_LOCATION` | Live GPS trip tracking, route recording, and nearby station lookup | Use manual trip entry and pre-recorded demo trip in `TripHistoryActivity` |
| `ACTIVITY_RECOGNITION` | Automatic driving-start detection via Play Services Activity Transitions | Start/stop trips manually inside `TripsFragment` |
| `POST_NOTIFICATIONS` | Driving prompts, petrol station prompts, and maintenance alerts (Android 13+) | Inspect alerts directly in `NotificationPreviewActivity` |
| `CAMERA` | Capturing live receipt images in `ReceiptScannerActivity` | Select a pre-staged synthetic receipt image from the device gallery |

### Synthetic Demo Dataset (Prepare Before Presenting)
Seed only fictional data (never personal records):
- **Primary vehicle (pre-seeded & active):** e.g., `Toyota Corolla 2020`, Petrol, starting odometer `42,000 km`, fictional plate `DEMO-2020`.
- **Recorded trip:** 1 completed synthetic trip with GPS sample points (so `TripDetailsActivity` displays a route polyline and distance summary without needing outdoor movement).
- **Fuel history:** 2 full-tank refuelling entries with increasing odometer readings (e.g., `42,000 km` and `42,360 km`) so `FuelEconomyChartView` displays a valid full-tank-to-full-tank km/L economy cycle.
- **Maintenance schedules:** 1 `Overdue` item (e.g., *Engine Oil Change*), 1 `Due Soon` or `On Track` item (e.g., *Tire Rotation*).
- **Expenses:** 1–2 general expenses (e.g., *Parking*, *Car Wash*) in addition to the linked fuel expense so `MonthlySpendingChartView` displays categorized bars.
- **Sample receipt image:** 1 clear, synthetic printed receipt saved in the device gallery (fictional merchant, date, amount, and litres — no personal card numbers or PII).
- **Optional pre-saved backup:** Export one clean `.zip` snapshot beforehand to quickly reset after rehearsal without touching real data.

---

## 3. Step-by-Step Live Demonstration Script (`0:00 – 11:00`)

### Section 1 — Opening & Architecture Context (`0:00 – 1:00` | `1:00`)
- **Screen:** `HomeFragment` (already launched on the pre-seeded primary vehicle).
- **Actions:**
  1. Introduce PitStop Pro: an offline-first Android vehicle-care app managing vehicles, GPS trips, fuel economy, maintenance schedules, expenses/receipt OCR, optional AI care guidance, and backups.
  2. Briefly summarize the package architecture: `entity/` (pure domain models), `boundary/` (Activities, Fragments, custom views), `control/` (controllers and pure logic engines), `data/` (Room DAOs, repositories, remote clients, backup/CSV), and `service/` (foreground tracking, notifications, WorkManager, OCR, station lookup).
- **Expected visible result:** Dashboard shows the active demo vehicle summary cleanly with no login prompt or cloud account requirement.
- **SE concept demonstrated:** **Entity–Boundary–Control (EBC)** layered separation with automated boundary-dependency enforcement (`ScdArchitectureComplianceTest`).

### Section 2 — Vehicle Setup, Garage & Profiles (`1:00 – 2:15` | `1:15`)
- **Navigation sequence:** `GarageFragment` → `VehicleSetupActivity` (add button) → `GarageFragment` → `VehicleProfileActivity` → `SettingsActivity` → `ArchivedVehiclesActivity` → back to `GarageFragment`.
- **Actions:**
  1. From `GarageFragment`, add a second synthetic vehicle in `VehicleSetupActivity` (e.g., `Honda Civic 2021`, Petrol, starting odometer `15,000 km`). Save.
  2. Switch between the two vehicles in `GarageFragment`, then re-select the primary pre-seeded vehicle so subsequent sections show rich history.
  3. Open `VehicleProfileActivity` to show editable vehicle metadata and the **manual odometer correction** control (audit-logged adjustment).
  4. Briefly open `SettingsActivity` → `ArchivedVehiclesActivity` to explain how archiving preserves records and how permanent deletion cascades cleanly with confirmation.
- **Expected visible result:** Both vehicles appear in `GarageFragment`; switching the active vehicle immediately updates vehicle context across tabs; saving a vehicle with a negative odometer is rejected with a clear validation message.
- **SE concepts demonstrated:** EBC delegation (`VehicleController` → `VehicleRepository`), explicit boundary validation (`ValidationException` rejecting negative and non-finite odometers), and chronological odometer replay (`OdometerRecalculationEngine`).

### Section 3 — Dashboard & Trip Tracking with MapLibre (`2:15 – 3:45` | `1:30`)
- **Navigation sequence:** `HomeFragment` → `TripsFragment` → `TripHistoryActivity` → `TripDetailsActivity` (`PitStopRouteMapView`).
- **Actions:**
  1. On `HomeFragment`, highlight active vehicle KPIs (estimated odometer, tracked distance, fuel economy, spending, next maintenance alert, and recent activity).
  2. Open `TripsFragment` to show live GPS tracking controls and briefly explain automatic detection (driving notification prompt → `AutoTripVehicleConfirmationActivity` when multiple vehicles exist).
  3. Show manual fallback: start/stop tracking briefly or note the manual trip entry dialog when indoors.
  4. Open `TripHistoryActivity`, switch a period filter (e.g., `This Week` or `Last 30 Days`), then open the pre-seeded recorded trip in `TripDetailsActivity`.
- **Expected visible result:** Filtered trip list updates cleanly; `TripDetailsActivity` renders the **MapLibre** route view (`PitStopRouteMapView`) with trip distance, duration, and origin/destination metadata. Point out that GPS trip distance is an **estimate**, not an ECU/instrument-cluster odometer reading.
- **SE concepts demonstrated:** **Observer pattern** (`TripTrackingService.getLiveState()` exposing `LiveData<LiveTrackingState>`), state-machine detection (`TrackingStateMachine`, `AutoDriveDetector`, `ProvisionalTripBuffer`), deduplicated Haversine math (`GeoUtils`, commit `f3d51fa`), and enum-based filter presets (`TripRepository.TripFilterPreset`, commit `a89698b`).

### Section 4 — Fuel Logging, Petrol Station Flow & Full-Tank Economy (`3:45 – 5:15` | `1:30`)
- **Navigation sequence:** `RecordsFragment` → `FuelTabFragment` → `AddFuelRecordActivity` → back to `FuelTabFragment`.
- **Actions:**
  1. On `FuelTabFragment`, show the existing full-tank cycle and `FuelEconomyChartView`.
  2. Explain the station dwell notification flow (`StationPromptActionReceiver`): *Yes, refuelled* / *No* / *Later* — notifications never create financial records automatically.
  3. Open `AddFuelRecordActivity`, point out the suggested (always editable) Pakistan fuel price from `EklitreFuelPriceProvider` / 6-hour cache (or enter a synthetic price manually, e.g., `260 PKR/L`).
  4. Enter a synthetic amount (e.g., `5,200 PKR`), valid odometer higher than the previous full tank (e.g., `42,560 km`), enable **Full Tank**, and save.
  5. Note that deleting a fuel record asks for confirmation, removes its paired expense, and recalculates economy and odometer (no need to delete the saved demo record live unless rehearsing cleanup).
- **Expected visible result:** Calculated litres populate automatically; after saving, the new `FuelRecord` row appears, `FuelEconomyChartView` updates with the newly completed km/L cycle, and **exactly one** linked expense is created in **Expenses** (no double counting).
- **SE concepts demonstrated:** **Strategy pattern** (`StationLookupProvider`: `OverpassStationLookupProvider` vs `LocalStationDatasetProvider`; `FuelPriceProvider`: `EklitreFuelPriceProvider` + `FuelPriceCache` / `SharedPrefsFuelPriceCache`), atomic 1:1 Room transaction in `FuelRepository`, and runtime contracts (`FuelController.requireValidFuelEntry` and `FuelEconomyCalculator.recalculateForVehicle`).

### Section 5 — Maintenance Schedules, Service Logging & Reminders (`5:15 – 6:30` | `1:15`)
- **Navigation sequence:** `RecordsFragment` → `MaintenanceTabFragment` → `AddMaintenanceDialogHelper` (briefly preview) → `MaintenanceDetailActivity` → `NotificationPreviewActivity`.
- **Actions:**
  1. On `MaintenanceTabFragment`, point out the status groups (`Overdue`, `Due Soon`, `On Track`).
  2. Tap the **Overdue** item (*Engine Oil Change*) to open `MaintenanceDetailActivity`.
  3. Log a completed service (current odometer, synthetic cost, optional linked expense checkbox) and save.
  4. Open `NotificationPreviewActivity` to show reminder review, snooze, and dismiss controls.
- **Expected visible result:** The completed item transitions from `Overdue` to `On Track` with recomputed next-due kilometre/date values; service history appends the new entry; reminder state updates cleanly.
- **SE concepts demonstrated:** Domain threshold rules in `MaintenanceItem`, background scheduling via `WorkManager` (`MaintenanceAlertWorker`), and single-owner alert dispatch in `MaintenanceRepository.evaluateDueAlertsSync()` (duplicate notification fix in commit `76edca9`).

### Section 6 — Expenses Analytics & On-Device Receipt OCR (`6:30 – 7:45` | `1:15`)
- **Navigation sequence:** `RecordsFragment` → `ExpensesTabFragment` → `ReceiptScannerActivity`.
- **Actions:**
  1. On `ExpensesTabFragment`, show category totals, search/filter input, and `MonthlySpendingChartView` (noting the linked fuel expense created in Section 4 appears once). Also show `AddExpenseDialogHelper` briefly for general expenses.
  2. Open `ReceiptScannerActivity`, pick the pre-staged **synthetic receipt image** from the gallery (or capture via camera if testing on a physical device).
  3. Show the extracted `DRAFT` fields (merchant, amount, date, optional litres/price). Edit one field or emphasize that **drafts are never counted in spending totals** until explicitly confirmed.
  4. Optionally confirm saving as a demo expense (or leave cancelled after showing draft review).
- **Expected visible result:** On-device ML Kit Text Recognition parses candidate values locally without internet access; unconfirmed drafts stay separated from ledger totals until confirmed.
- **SE concepts demonstrated:** Offline-capable on-device OCR (`ReceiptOcrProcessor`), pure control-layer parsing (`ReceiptTextParser`, tested by `ReceiptTextParserTest`), and human-in-the-loop draft confirmation invariant.

### Section 7 — AI Care Assistant & Privacy Boundary (`7:45 – 8:45` | `1:00`)
- **Navigation sequence:** `AssistantFragment`.
- **Actions:**
  1. Ask a vehicle-specific care question (e.g., *"My oil change was just completed — what should I check before a long highway drive?"*).
  2. Explain that `VehicleContextBuilder` sends only the active vehicle's profile, odometer, fuel, and maintenance summary — **no precise GPS coordinates or personal identifiers**.
  3. Point out the informational/safety disclaimer: responses are **not** certified mechanical diagnoses.
- **Expected visible result:**
  - *If external FastAPI backend is reachable:* structured care response with safety guidance appears off the main thread.
  - *If external backend is offline or unconfigured (expected in isolated CI/demo builds):* PitStop Pro displays a clean unavailable message without crashing, and all local tabs remain fully usable.
- **SE concepts demonstrated:** Off-main-thread networking (`AIAdvisorController.NETWORK_EXECUTOR`), OkHttp `Interceptor` bearer-token pipeline (`AiApiClient`, Chain of Responsibility), privacy sanitization boundary (`VehicleContextBuilderTest`), and safe placeholder CI configuration (`AiApiClientAuthTest`).

### Section 8 — Backup, CSV Export & Settings (`8:45 – 9:45` | `1:00`)
- **Navigation sequence:** `SettingsActivity`.
- **Actions:**
  1. Tap **Export Local Backup (ZIP)** and save to a demo folder via Android SAF (`CreateDocument`).
  2. Briefly explain **Import Local Backup (ZIP)**: stages & validates all 12 tables and media references before an atomic Room transaction with rollback and fail-safe media cleanup (do not overwrite demo data unless showing a prepared copy).
  3. Tap **Export Fuel Records (CSV)** (or **Export Expenses Ledger (CSV)**) and save via SAF (`CreateDocument("text/csv")`), emphasizing that CSV is **export-only** while ZIP is the lossless restore format.
  4. **Do NOT tap Clear App Data** during a live presentation unless running on a disposable emulator snapshot — instead explain how `AppLifecycleQuiesceCoordinator` halts background tracking, transitions, notifications, WorkManager jobs, and caches before clearing Room.
- **Expected visible result:** Both `.zip` archive and `.csv` ledger save cleanly through Android's document picker with user-facing confirmation feedback; all local data remains intact.
- **SE concepts demonstrated:** Persistence facade (`AppDataRepository`), Extract Method validation (`BackupImportManager`, commit `5a8cf85`), fail-safe media cleanup (`24521dd`), coordinated generation-token shutdown (`AppLifecycleQuiesceCoordinator`, commit `ce7e251`), and streaming RFC-4180 `CsvRecordCodec`.

### Section 9 — Engineering Quality Proof & Wrap-Up (`9:45 – 11:00` | `1:15`)
- **Artifacts to display (already built/open — do NOT run slow Gradle builds live):**
  1. `docs/final-report.pdf` (9-page final report) and `README.md`.
  2. Post-PR #21 main CI Run #23 ([successful](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51113294755)) and Release Run #1 ([successful](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51092684061)); show the published [v1.0.0 release](https://github.com/SaimAli0001/PitStop-Pro-SCD/releases/tag/v1.0.0).
  3. Headline verified metrics:
     - **38 unit test suites / 232 tests passing** (`0` failures, `0` errors, `0` skipped)
     - **JaCoCo core business logic:** `82.68%` line (`5,294 / 6,403`, CI gate `>= 70%`), `59.16%` branch
     - **Static analysis:** Checkstyle `0` errors / `91` warnings; PMD `171` (`6` intentional P1 `null` contracts, `165` P3); SpotBugs `97` (`0` on refactored targets); Android Lint `0` code errors
     - **Javadoc:** `verifyJavadocCompleteness` = `0` violations across `259` public types; `generateDebugJavadoc` = `305` HTML API pages
- **Wrap-up statement:** Reiterate what works offline, what relies on external services, and open the floor for viva questions.

---

## 4. Contingency & Fallback Matrix

| Failure / Limitation | Immediate Live Fallback | Engineering Point to Highlight |
|---|---|---|
| **No internet connectivity** | Continue entirely offline: Garage, manual trips, fuel records, maintenance, expenses, ML Kit OCR, ZIP backup, and CSV export all use local Room/on-device libraries. | Offline-first Room architecture (`PitStopDatabase`) with no mandatory cloud login. |
| **OpenFreeMap / MapLibre tiles fail to load** | Stay on `TripDetailsActivity`; show recorded distance, timestamps, start/end metadata, and explain `RouteMapGeometry` + `PitStopRouteMapView`. | External map tiles degrade gracefully without crashing trip history. |
| **Overpass petrol station API unavailable** | Rely on cached Room stations, `LocalStationDatasetProvider`, or type the station name manually inside `AddFuelRecordActivity`. | **Strategy pattern** (`StationLookupProvider`) decouples lookup sources cleanly. |
| **Eklitre Pakistan fuel price API unreachable** | Use the 6-hour `SharedPrefsFuelPriceCache` value if cached, or type a synthetic price per litre manually (always editable). | **Strategy pattern** (`FuelPriceProvider` + `FuelPriceCache`) with retry backoff and offline entry. |
| **Indoor / weak / no GPS signal** | Show the pre-seeded recorded trip in `TripDetailsActivity` and demonstrate manual start/stop or manual trip entry in `TripsFragment`. | GPS tracking is paired with deterministic manual fallback and clear GPS-vs-ECU disclaimer. |
| **Camera unavailable or emulator camera dark** | Use the gallery picker inside `ReceiptScannerActivity` to select the pre-staged synthetic receipt image. | On-device ML Kit Text Recognition works identically on picked gallery images. |
| **External FastAPI AI backend offline or unconfigured** | Show the graceful unavailable state in `AssistantFragment`, confirm the rest of the app stays responsive, and cite `VehicleContextBuilderTest` / `AiApiClientAuthTest`. | Backend is cleanly isolated outside this Android repo; no real credentials are embedded in CI/demo builds. |

---

## 5. Final Pre-Demo Readiness Checklist

- [ ] Device or emulator charged/connected, screen timeout increased, and notifications unmuted (or Do Not Disturb configured so prompts stay visible).
- [ ] Latest debug APK installed and launched once beforehand (do **not** clear app data or uninstall right before the demo).
- [ ] Permissions verified in **Settings** (`ACCESS_FINE_LOCATION`, `ACTIVITY_RECOGNITION`, `POST_NOTIFICATIONS`, `CAMERA`).
- [ ] Synthetic demo dataset prepared: 1 primary vehicle, 1 recorded trip with GPS points, 2 full-tank fuel entries, 1 `Overdue` + 1 `On Track` maintenance item, and 1–2 expenses.
- [ ] 1 synthetic receipt image (no personal data) stored in the device gallery.
- [ ] Pre-demo clean backup `.zip` saved locally for quick post-rehearsal recovery if needed.
- [ ] IDE tabs checked: `local.properties`, `.env`, tokens, personal hostnames, and private user files are **closed and hidden**.
- [ ] `docs/final-report.pdf`, `docs/user-guide.md`, `app/build/docs/javadoc/index.html` (if presenting locally), and GitHub Actions Runs `#51089428056` and `#51092684061` ready in browser tabs.
- [ ] Stopwatch/timer set to **11:00** to stay strictly inside the 10–12 minute slot.
