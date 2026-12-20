# PitStop Pro — Concurrency and Race-Condition Prevention (SCD Phase A)

## 1. Thread Ownership Model

| Thread / Executor | Owner | Responsibilities |
|---|---|---|
| Android Main Thread | UI / `MainThreadHelper` | Rendering Activities/Fragments, handling clicks, posting `LiveData` updates, foreground service callbacks. Never executes Room queries or blocking I/O. |
| `PitStopDatabase.DB_EXECUTOR` | `data/database/PitStopDatabase.java` | Single-threaded executor serializing all Room reads/writes, transactions, backup export/restore, CSV export, and Clear Data so SQLite operations never race across threads. |
| `AIAdvisorController.NETWORK_EXECUTOR` | `control/AIAdvisorController.java` | Cached thread pool executing Retrofit/OkHttp calls to the FastAPI AI backend off the main thread. |
| Overpass `networkExecutor` | `service/OverpassStationLookupProvider.java` | Single-thread executor querying OSM Overpass API with `AtomicBoolean queryInFlight` deduplication. |
| Fuel price `networkExecutor` | `data/remote/EklitreFuelPriceProvider.java` | Single-thread executor fetching fuel prices with `synchronized` refresh and `volatile` retry backoff fields. |
| `WorkManager` background worker | `service/MaintenanceAlertWorker.java` | Periodic background evaluation of maintenance reminders. |

---

## 2. Key Concurrent Workflow: Live Tracking vs. Clear Data / Backup Restore

**Problem:** While `TripTrackingService` receives GPS fixes and queues asynchronous `DB_EXECUTOR` sample writes, `ActivityTransitionReceiver` / `AutoTripPromptReceiver` receive intents, and `AIAdvisorController` / `OverpassStationLookupProvider` perform network calls, the user can trigger **Clear Data** or **Backup Restore**. Without coordination, late callbacks could write stale pre-reset records into the newly wiped or restored Room database.

**Solution — `AppLifecycleQuiesceCoordinator`** (`app/src/main/java/com/example/pitstoppro/service/AppLifecycleQuiesceCoordinator.java`):
- Maintains two atomic coordinators:
  - `ACTIVE_QUIESCE_COUNT` (`AtomicInteger`): blocks new tracking starts, receivers, transition registrations, notifications, and workers while `> 0`.
  - `LIFECYCLE_GENERATION` (`AtomicLong`): monotonically incremented on both `beginQuiesce(...)` and `QuiesceToken.close()`.
- Any async workflow captures `capturedGen = currentGeneration()` before leaving its entry point and checks `isGenerationActive(capturedGen)` before performing Room writes, cache writes, notification posts, or Activity launches.
- `beginQuiesce(context, reason)` executes 5 ordered, fault-isolated steps before any DB wipe or restore:
  1. `stopTrackingService` (`TripTrackingService.forceQuiesceNow`)
  2. `unregisterActivityTransitions` (`ActivityTransitionManager.unregister` + `ActivityTransitionReceiver.resetState`)
  3. `cancelAppNotifications` (`NotificationHelper.cancelAllAppNotifications`)
  4. `cancelPendingBackgroundWork` (`WorkManager.cancelUniqueWork` when initialized)
  5. `clearRuntimeCaches` (`FuelPriceProvider.clearCache`, `SharedPrefsFuelPriceCache.clear`, `SettingsRepository.clearTransientRuntimeState`, `AutoDriveDiagnostics.reset`)
- `QuiesceToken` is always released in `try-with-resources` / nested `try-finally` blocks so even cleanup exceptions cannot leave lifecycle coordination permanently locked.

---

## 3. Additional Race-Condition Protections

- **Overlapping backup restores:** `BackupImportManager.RESTORE_IN_PROGRESS` (`AtomicBoolean.compareAndSet(false, true)`) guarantees at most one restore runs at a time; nested `try / finally` guarantees both `quiesceToken.close()` and `RESTORE_IN_PROGRESS.set(false)` execute on every exit path.
- **Activity transition registration race:** `ActivityTransitionManager.registerIfPermitted(...)` captures `capturedGen` at entry, rechecks before submitting the Play Services request, and unregisters immediately inside `onSuccess` if a quiesce cycle occurred while registration was in flight.
- **Queued prompt receiver actions:** `AutoTripPromptReceiver` and `StationPromptActionReceiver` capture `capturedGen` on receipt and recheck before mutating `SettingsRepository`, launching Activities, or executing queued `DB_EXECUTOR` discards/confirmations.
- **Location callback teardown:** `TripTrackingService` protects `locationCallback` registration and removal with `locationLock`, and guards `acceptedPoints` with `synchronized (acceptedPoints)`.
- **Station & fuel caches:** `OverpassStationLookupProvider` uses `CopyOnWriteArrayList` + `AtomicBoolean queryInFlight` + generation check before persisting stations; `EklitreFuelPriceProvider` uses `volatile` backoff fields and generation-guarded `cache.saveSnapshot(...)`.
- **Single maintenance notification dispatch:** `MaintenanceRepository.evaluateDueAlertsSync()` owns single dispatch and checks `isGenerationActive(capturedGen)` between evaluations, inserts, and notification dispatch.

---

## 4. Verification Tests

- `app/src/test/java/com/example/pitstoppro/ResetRestoreLifecycleTest.java` (10 tests covering quiesce ordering, blocked starts, notification/WorkManager cancel, cache clearing, stale GPS/prompt callbacks, delayed transition registration success, cleanup-exception lock release, and clean restart).
- `app/src/test/java/com/example/pitstoppro/ScdPhaseAComplianceTest.java` (concurrent overlapping restore mutual exclusion and multi-threaded `persistSampleIfActive` across a quiesce cycle).
