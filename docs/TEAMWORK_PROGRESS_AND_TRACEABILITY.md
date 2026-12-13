# PitStop Pro — Teamwork Progress & Traceability Record

- **Authoritative Source Snapshot:** `c:\Users\saima\Desktop\University\5th Sem\PitStop Pro\PitStop Pro` (untouched; copied cleanly at `2026-12-05T19:16:00+05:00`).
- **Isolated Teamwork Working Copy:** `c:\Users\saima\Desktop\University\5th Sem\PitStop Pro\PitStop Pro - Teamwork`

## Milestone Tracker
| Milestone | Status | Implemented Components & Verification |
|---|---|---|
| M0: Workspace Isolation & Governance | Done | Isolated working copy created; `AGENTS.md`, `.agents/skills/pitstop-android-development/SKILL.md`, `backend-ai-specialist` & `code-auditor` configured. |
| M1: Room Database Foundation | Done | 12 Room `@Entity` tables, 8 DAOs, `PitStopDatabase` (`version = 1`, schema `1.json` exported), 8 Repositories, `RepositoryProvider`, `PitStopApplication`, async Controllers & `MainThreadHelper`, `BOUNDARY_MOCK_LEAKS: 0`. |
| M2: Vehicle Archive & Permanent Deletion | Done | `ArchivedVehiclesActivity`, `ArchivedVehicleAdapter`, restore to Garage, irreversible delete permanently confirmation + cascade DB cleanup + local photo/receipt deletion. |
| M3: Maintenance Alerts & Expense Analytics | Done | `AddMaintenanceDialogHelper` (km + optional calendar day intervals + presets), `NotificationHelper` (3 channels), `MaintenanceAlertWorker` (WorkManager), `NotificationPreviewActivity` + `NotificationReminderAdapter` (Snooze/Dismiss), `MonthlySpendingChartView` (`MonthTotalRow` dynamic chart) + `etExpenseSearch`. |
| M4: Local SAF Backup & Export | Done | `BackupExportManager` exporting `backup.json` (12 tables + settings) + `vehicle_photos/` + `receipts/` into SAF ZIP from `SettingsActivity` and `ArchivedVehiclesActivity`. |
| M5: Automatic GPS Tracking & Station Prompt | Done | `TripTrackingService` Foreground Service (`FusedLocationProviderClient`), `LocationSampleFilter`, `odometer_applied` guard, `StationLookupProvider` + `LocalStationDatasetProvider`, `StationDwellDetector`, `StationPromptActionReceiver` (`Yes, refuelled`/`No`/`Later`), `ActivityTransitionManager`/`Receiver`, `LiveRouteMapView`/`TripPreviewMapView` Canvas coordinate plotting, manual trip fallback, `SettingsActivity` runtime permissions. |
| M6: On-Device ML Kit Receipt OCR | Done | `ReceiptTextParser`, `ReceiptOcrProcessor` (ML Kit Text Recognition), `ReceiptScannerActivity` DRAFT Room persistence + editable review + `AddExpenseDialogHelper.showPrefilled` / `AddFuelRecordActivity` explicit confirmation. |
| M7: FastAPI AI Backend & Android Integration | Done | Python FastAPI service (`backend/app/` with Cohere + Gemini provider adapters, safety escalation, rate limiting; 28 pytest tests) + Android Retrofit client (`AiApiClient`, `AiApiService`, `VehicleContextBuilder` PII/GPS sanitization, `network_security_config.xml`, `AIAdvisorController`, `AssistantChatAdapter`, `AssistantFragment`). |
| M8: Full Integration Audit & Emulator Verification | Verified | Independent read-only `code-auditor` audit + unit/pytest verification + `emulator-5554` verification. |

## SCD & MAD Requirement Traceability Matrix
| Req ID | Requirement Summary | Backend Implementation | Verification Artifact / Test |
|---|---|---|---|
| FR-01..03 | Vehicle registration, edit, active selection & odometer adjustment | `VehicleDao`, `VehicleRepository`, `VehicleController`, `OdometerAdjustmentEntity` | `RoomMapperAndConvertersTest`, `VehicleDeletionTest`, Emulator persistence |
| FR-04 | Vehicle archiving, restoration & cascade permanent delete | `ArchivedVehiclesActivity`, `VehicleRepository.permanentlyDeleteArchivedVehicleSync` | `VehicleDeletionTest`, Emulator Archive/Delete check |
| FR-05..06 | Full-tank / partial-fill fuel economy (`6.67 km/L`) & fuel logs | `FuelEconomyCalculator`, `FuelDao.insertFuelTransaction`, `FuelRepository` | `FuelEconomyCalculatorTest` (6/6) |
| FR-07..09 | Maintenance km + calendar intervals, 4 states, due alerts & WorkManager notifications | `MaintenanceItem.updateStatus`, `MaintenanceAlertWorker`, `NotificationHelper`, `NotificationPreviewActivity` | `MaintenanceAndExpenseTest` |
| FR-10..11 | Categorized expenses, search filtering & monthly bar analytics | `ExpenseDao.searchExpensesSync`, `getMonthlyTotalsSync`, `MonthlySpendingChartView`, `ExpensesTabFragment` | `MaintenanceAndExpenseTest` |
| FR-12..14 | Foreground GPS tracking, sample filter, idempotent `odometer_applied`, manual fallback & station dwell prompt | `TripTrackingService`, `LocationSampleFilter`, `StationDwellDetector`, `StationPromptActionReceiver`, `ActivityTransitionManager`, `TripsFragment` | `TripTrackingLogicTest` |
| FR-15 | On-device ML Kit receipt OCR with user-reviewed DRAFT->CONFIRMED workflow | `ReceiptOcrProcessor`, `ReceiptTextParser`, `ReceiptRepository`, `ReceiptScannerActivity` | `ReceiptTextParserTest` |
| FR-16..17 | AI Care Assistant (FastAPI Cohere + Gemini, safety rules, sanitized context, Room chat) | `backend/app/main.py`, `safety.py`, `AiApiClient`, `VehicleContextBuilder`, `AIAdvisorController`, `DiagnosticRepository` | `backend/tests/test_api.py` (28 tests), `VehicleContextBuilderTest` |
| FR-18..19 | Manual local SAF ZIP backup & runtime permissions management | `BackupExportManager`, `SettingsActivity`, `ArchivedVehiclesActivity` | `BackupSerializationTest` |
| NFR-01..08 | Local-first Room (off UI thread, exported schema, no destructive migration), privacy sanitization, zero sample data | `PitStopDatabase` (`DB_EXECUTOR`, `1.json`), `network_security_config.xml`, `VehicleContextBuilder` | `code-auditor` audit + build/test suite |

## Documented External Credential Blockers (Sandbox/Unprovided Keys)
1. **`COHERE_API_KEY` / `GEMINI_API_KEY` (AI Care Assistant LLM calls):** No API keys are hardcoded or bundled; `.env` is excluded. Without a runtime env var key in `backend/`, FastAPI returns honest `"status": "NOT_CONFIGURED"` and Android displays `"API Key Needed"` while safety-rule fallback and offline notice remain functional.
2. **Google Maps / Places API Key:** No API key was supplied; Canvas map views render real local `LocationSample` GPS coordinates and `StationLookupProvider` uses `LocalStationDatasetProvider` (Pakistani stations) with an extensible interface for live Google Places.
