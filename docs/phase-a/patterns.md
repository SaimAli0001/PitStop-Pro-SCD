# PitStop Pro — Design Patterns (SCD Phase A)

This document catalogs the design patterns genuinely implemented in PitStop Pro (`com.example.pitstoppro`), distinguishes them from superficial similarities, and maps each pattern to its actual source files.

---

## 1. Entity–Boundary–Control (EBC) / MVC Architectural Pattern

**Problem solved:** Keeps Android UI code, business workflows, domain models, and SQLite persistence strictly separated so changes to screens, rules, or storage do not ripple across unrelated layers.

**Collaborating layers:**
- **Entity (Model):** `app/src/main/java/com/example/pitstoppro/entity/`
  - Core domain classes: `Vehicle`, `Trip`, `LocationSample`, `Expense` *(abstract)*, `FuelRecord`, `ServiceRecord`, `GeneralExpense`, `MaintenanceItem`, `ReceiptData`, `DiagnosticSession`, `Reminder`, `PetrolStation`.
- **Boundary (View):** `app/src/main/java/com/example/pitstoppro/boundary/` (plus `MainActivity.java` and `adapter/`)
  - Seven SCD Boundary Activities: `DashboardActivity`, `VehicleActivity`, `TripActivity`, `FuelActivity`, `MaintenanceActivity`, `ExpenseActivity`, `AssistantActivity`, plus fragments (`HomeFragment`, `GarageFragment`, `TripsFragment`, `RecordsFragment`, `FuelTabFragment`, `MaintenanceTabFragment`, `ExpensesTabFragment`, `AssistantFragment`).
  - Zero references to `data.*`, `PitStopDatabase`, `RepositoryProvider`, or DAOs (enforced automatically by `ScdArchitectureComplianceTest`).
- **Control (Controller):** `app/src/main/java/com/example/pitstoppro/control/`
  - Seven required controllers plus `SettingsController`: `DashboardController`, `VehicleController`, `TripTrackingController`, `FuelController`, `MaintenanceController`, `ExpenseController`, `AIAdvisorController`.
  - Pure calculation engines: `FuelEconomyCalculator`, `OdometerRecalculationEngine`, `VehicleContextBuilder`, `AutoDriveDetector`, `StationDwellDetector`, `LocationSampleFilter`.
  - Zero references to Android UI widgets, `PitStopDatabase`, DAOs, Room entities, or backup managers (enforced by `ScdArchitectureComplianceTest`).

---

## 2. Repository Pattern

**Problem solved:** Abstracts Room SQLite DAOs, SharedPreferences, permanent file storage, and backup/CSV codecs behind coherent domain-oriented interfaces.

**Key implementations (`app/src/main/java/com/example/pitstoppro/data/repository/`):**
- `VehicleRepository` — active/archived vehicles, selection state, odometer adjustments, derived KPIs.
- `TripRepository` — trip lifecycle, GPS `LocationSample` persistence, idempotent odometer updates.
- `FuelRepository` — 1:1 `ExpenseEntity` + `FuelRecordEntity` transactions, cycle recalculation, safe deletion.
- `ExpenseRepository` — ledger search/filter, category totals, monthly analytics.
- `MaintenanceRepository` — schedules, service history transactions, reminder evaluation/dispatch.
- `ReceiptRepository`, `DiagnosticRepository`, `SettingsRepository`.
- `AppDataRepository` — encapsulates `wipeAllUserData()`, ZIP backup export/import, and streaming RFC-4180 CSV exports (used by Settings SAF export) behind one persistence boundary.

---

## 3. Strategy Pattern

**Problem solved:** Allows runtime/test-time swapping of external data providers and caching mechanisms without modifying callers.

**Implementations:**
1. **Petrol station lookup strategy**
   - Strategy interface: `app/src/main/java/com/example/pitstoppro/service/StationLookupProvider.java`
   - Concrete strategies: `OverpassStationLookupProvider` (live OSM Overpass API + Room cache), `LocalStationDatasetProvider` (offline fallback dataset).
   - Context: `TripTrackingService` / `StationDwellDetector`.
2. **Fuel price retrieval strategy**
   - Strategy interface: `app/src/main/java/com/example/pitstoppro/data/remote/FuelPriceProvider.java`
   - Concrete strategy: `EklitreFuelPriceProvider` (HTTP + 6-hour cache + backoff); swappable via `RepositoryProvider.setFuelPriceProviderForTesting(...)`.
   - Context: `FuelController`.
3. **Fuel price cache strategy**
   - Strategy interface: `app/src/main/java/com/example/pitstoppro/data/remote/FuelPriceCache.java`
   - Concrete strategy: `SharedPrefsFuelPriceCache` (`pitstop_fuel_price_cache`).

---

## 4. Observer Pattern

**Problem solved:** Decouples state producers (tracking service, Room queries) from UI observers so screens update reactively without tight coupling or polling.

**Implementations:**
- `TripTrackingService.getLiveState()` exposes `LiveData<LiveTrackingState>` (`app/src/main/java/com/example/pitstoppro/service/TripTrackingService.java`), actively observed by `TripsFragment` (`boundary/TripsFragment.java`) and verified in `ScdArchitectureComplianceTest.test10_designPatternsParticipantsOperateCorrectly()`.

---

## 5. Singleton Pattern

**Problem solved:** Ensures a single shared database handle, HTTP/Retrofit client, and repository registry per application process, preventing duplicate SQLite connections and inconsistent caches.

**Implementations (double-checked locking / `volatile`):**
- `PitStopDatabase.getInstance(Context)` (`app/src/main/java/com/example/pitstoppro/data/database/PitStopDatabase.java`)
- `AiApiClient.getService()` (`app/src/main/java/com/example/pitstoppro/data/remote/AiApiClient.java`)
- `RepositoryProvider.init(Context)` / `get()` (`app/src/main/java/com/example/pitstoppro/data/repository/RepositoryProvider.java`)
- `MockDataProvider.getInstance()` (`app/src/main/java/com/example/pitstoppro/data/MockDataProvider.java`)

---

## 6. Adapter Pattern

**Problem solved:** Adapts PitStop Pro domain entities into Android `RecyclerView.ViewHolder` items for scrolling list UIs without embedding view-binding logic inside entities.

**Implementations (`app/src/main/java/com/example/pitstoppro/adapter/` — 12 adapters):**
`ArchivedVehicleAdapter`, `AssistantChatAdapter`, `ExpenseAdapter`, `FuelRecordAdapter`, `MaintenanceListAdapter`, `NotificationReminderAdapter`, `PendingTripAdapter`, `RecentActivityAdapter`, `ServiceHistoryAdapter`, `TripHistoryAdapter`, `VehicleChoiceAdapter`, `VehicleGarageAdapter`.

---

## 7. Static Factory Methods

**Problem solved:** Encapsulates complex object creation, safe defaults, and mapping between Room `*Entity` classes and pure domain entities.

**Implementations:**
- `AiApiClient.createService(...)` and `AiApiClient.createHttpClient(...)` (`data/remote/AiApiClient.java`)
- `OdometerRecalculationEngine.RecalculationResult.success(...)` and `.unsafe(...)` (`control/OdometerRecalculationEngine.java`)
- `VehicleAssociationPolicy.VehicleResolutionResult` factory methods (`control/VehicleAssociationPolicy.java`)
- `EntityMapper.toDomain(...)` / `toEntity(...)` (`data/mapper/EntityMapper.java`) — translates Room persistence models to/from pure SCD domain models.

---

## 8. Pattern Distinctions (Avoiding Misclassification)

- **`RepositoryProvider`:** Strictly classified as a **Service Locator / Repository Registry** with singleton lifecycle — *not* a GoF Facade, because it exposes individual repositories directly rather than providing a unified simplified workflow interface. (`AppDataRepository` comes closer to a domain boundary facade for reset/backup/CSV.)
- **OkHttp `Interceptor` in `AiApiClient.createHttpClient(...)`:** Structurally a **Chain of Responsibility** (request/response pipeline adding the `Authorization: Bearer` header), *not* a classic GoF Decorator wrapping a single polymorphic object hierarchy.
