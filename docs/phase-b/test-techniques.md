# PitStop Pro SCD — Phase B Testing Techniques Matrix

This document maps concrete JUnit 4 `@Test` methods to **Equivalence Partitioning**, **Boundary-Value Analysis (BVA)**, **Black-Box vs White-Box Testing**, and **Exception / Specification Contract Testing**.

## 1. Equivalence Partitioning

| Target Class / Method | Valid Partitions | Invalid Partitions | Exact Test Class & Method |
|---|---|---|---|
| `FormatUtils.formatPkr(BigDecimal)` | Positive, zero, negative, fractional rounding | `null` (defaults to `"PKR 0"`) | `FormatAndMaintenanceBoundaryTest.formatPkr_nullZeroPositiveAndNegativeBigDecimal_formatsConsistently` |
| `AutoDriveDetector.evaluateCandidate` | `IN_VEHICLE`, `ON_BICYCLE`, `UNKNOWN` with valid GPS | `WALKING`, `ON_FOOT`, `RUNNING`, `STILL`, `null` obs, `hasSpeed=false`, `passedSampleFilter=false` | `AutoDriveDetectionTest.onFootWalkingAndRunning_suppressDrivingPromptsEvenAbove10Kmh`; `DetectorBoundaryAndPartitionTest.evaluateCandidate_nullMissingSpeedFilterFailAndOutOfOrderTimestamp` |
| `StationDwellDetector.evaluateFix` | Stationary (`0..2.5`), approaching (`>2.5..7.0`) | Passing (`>7.0`), `null` provider, `NaN`/`Infinity`, negative speed, teleport jump, out-of-order timestamp | `DetectorBoundaryAndPartitionTest.evaluateFix_speedPartitionsStationaryApproachingAndPassingBoundaries`; `evaluateFix_accuracyAndInvalidSensorInputs` |
| `FuelController.requireValidFuelEntry` | Positive finite amount/price, odometer `>= 0` (and vs baseline) | Zero, negative, `NaN`, `Infinity`, litres rounding to `0.00` | `FuelControllerBoundaryTest.requireValidFuelEntry_zeroNegativeNanAndInfinity_throwsValidationException` |
| `FuelPriceProductType.fromFuelType` | Petrol, Diesel | LPG, CNG, Electric, Other | `FuelDeletionPriceAndAiCleanupTest.fuelPrice_21_22_mapsPetrolAndDieselAndExcludesLpgCngElectricOther`; `FuelControllerBoundaryTest.validateAgainstSummaryAndFuelPriceHelpers_returnExpectedContracts` |
| `ReceiptTextParser.parse` | Fuel receipt, workshop receipt | Blank / noisy text | `ReceiptTextParserTest.parseFuelReceipt_extractsStationAmountRateLitresAndDate`; `parseWorkshopReceipt_extractsMerchantAmountWithoutFabricatingFuelFields`; `parseBlankOrNoisyReceipt_returnsZeroConfidence` |
| `VehicleController.validateVehicleInput` | Valid make/model/year/fuel/odo | Null/blank fields, `"Select fuel type"`, non-numeric year/odo, out-of-range year, negative/non-finite odo | `VehicleControllerAndRepositoryTest.validateVehicleInput_partitionsAndExactYearOdometerBoundaries` |
| `AIAdvisorController.sendDiagnosticQuestionAsync` | Valid non-empty question with active vehicle | Null/blank question (`INVALID`), repo uninitialized (`OFFLINE`), no active vehicle (`NO_VEHICLE`), HTTP 503 (`PROVIDER_UNAVAILABLE`), `IOException` (`OFFLINE`) | `ControllersAndRepositoriesBehaviorTest.aiAdvisor_blankPromptAndUninitializedRepo_returnInvalidAndOffline`; `aiAdvisor_missingActiveVehicle_returnsNoVehicle`; `aiAdvisor_http503AndIoException_persistProviderUnavailableAndOfflineFallback` |
| `EntityMapper.toDomain(ExpenseEntity)` | `TYPE_FUEL`, `TYPE_SERVICE`, `TYPE_GENERAL` | `null` entity, null `amountPkr`, blank `dateLabel` | `EntityMapperComprehensiveTest.expenseEntity_allThreeTypesAndNullInput` |
| `MaintenanceItem.updateStatus` | Km-only, date-only, combined km+date | Unconfigured (`0`/negative interval, `null` `intervalDays`) | `MaintenanceSchedulingTest`; `FormatAndMaintenanceBoundaryTest.intervals_missingZeroNegativeAndValidTransitions_updateDueTargetsCorrectly` |

## 2. Boundary-Value Analysis (Exact `n-1`, `n`, `n+1` Checks)

| Component & Rule | Exact Boundaries Tested | Expected Result | Exact Test Method |
|---|---|---|---|
| `FormatUtils.formatPkrCompact` (`1000.0`) | `999.49`, `999.99`, `1000.00`, `1000.01`, `-1500.0` | `"PKR 999"`, `"PKR 1,000"`, `"PKR 1.0k"`, `"PKR 1.0k"`, `"PKR -1,500"` | `FormatAndMaintenanceBoundaryTest.formatPkrCompact_thresholdBoundariesAndNegative_formatsConsistently` |
| `MaintenanceItem` km schedule (due `15000`, early `500`) | `14499.99`, `14500.00`, `14999.99`, `15000.00`, `15000.01` | `ON_TRACK`, `DUE_SOON`, `DUE_SOON`, `OVERDUE`, `OVERDUE` | `FormatAndMaintenanceBoundaryTest.kmSchedule_exactBoundariesBelowAtAboveDueSoonAndOverdue` |
| `MaintenanceItem` date schedule (early `7d`, default `null`→`7d`, neg→`0`) | `dueAt - 8d`, `dueAt - 7d`, `dueAt - 1ms`, `dueAt`, `dueAt + 1ms` | `ON_TRACK`, `DUE_SOON`, `DUE_SOON`, `OVERDUE`, `OVERDUE` | `FormatAndMaintenanceBoundaryTest.dateSchedule_exactBoundariesAndDefaultEarlyAlertDays` |
| `MaintenanceItem.getUsedPercent` | `0` interval, `< last`, `== last`, midpoint, `== due`, `> due` | `0`, `0`, `0`, `50`, `100`, `100` | `FormatAndMaintenanceBoundaryTest.usedPercentAndDrivenSinceLastService_boundariesClampedBetweenZeroAndHundred` |
| `AutoDriveDetector` speed (`10.0` km/h & `MAX_IMPLIED_SPEED_KMH`) | `9.99`, `10.00`, `10.01`, `MAX`, `MAX + 0.1` | reject, accept, accept, accept, reject | `DetectorBoundaryAndPartitionTest.evaluateCandidate_speedExactBoundariesAndMaxImpliedSpeed` |
| `AutoDriveDetector` duration (fast `1200ms`, std `2000ms`) | `1199ms` vs `1200ms`; `1999ms` vs `2000ms` | `NONE` vs `TRIGGER_CANDIDATE` | `DetectorBoundaryAndPartitionTest.evaluateCandidate_fastAndStandardDurationExactBoundaries` |
| `AutoDriveDetector` accuracy (fast `20m`/`4`, unk `25m`, max `35m`/`8`, margin `5.0`) | `0f`, `20.0f`/`20.1f`, `25.0f`/`25.1f`, `35.0f`/`35.1f`, `4.0`/`4.1`, `8.1`, `-0.1`, margin `4.99`/`5.0` | reject/accept per exact threshold | `DetectorBoundaryAndPartitionTest.evaluateCandidate_horizontalAndSpeedAccuracyExactBoundaries` |
| `AutoDriveDetector.expireStaleStillIfDriving` | `19999ms` vs `20000ms`; `14.99` vs `15.0` km/h; `25.0f` vs `25.1f` | `false` vs `true` | `DetectorBoundaryAndPartitionTest.expireStaleStillIfDriving_exactTimeSpeedAndAccuracyBoundaries` |
| `AutoDriveDetector.shouldEndTrip` | `179999ms` vs `180000ms` (vehicle); `89999ms` vs `90000ms` (non-vehicle); speed `2.49` vs `5.0` | `false` vs `true`; reset at `5.0` | `DetectorBoundaryAndPartitionTest.shouldEndTrip_stationarySpeedAndDurationBoundariesForVehicleAndNonVehicle` |
| `StationDwellDetector` speed / proximity / duration / accuracy | `2.50`/`2.51`, `7.00`/`7.01`, `75.0m`/`75.1m`, `4999ms`/`5000ms`, `2` vs `3` samples, `0f`/`35.0f`/`35.1f`, drift `>20m` | Exact state transitions & re-anchoring | `DetectorBoundaryAndPartitionTest.evaluateFix_speedPartitionsStationaryApproachingAndPassingBoundaries`; `evaluateFix_exactDwellSamplesDurationProximityAndDriftReanchoring` |
| `FuelController.calculateLitres` | `-500`, `-0.01`, `0.0`, `2.50/250`, `100/3`, `200/3`, `NaN`, `±Infinity` | `0.0`, `0.01`, `33.33`, `66.67`, `0.0` (no throw) | `FuelControllerBoundaryTest.calculateLitres_zeroNegativeAndPositiveBoundaries_returnsExpectedRoundedValue`; `calculateLitres_nanAndInfinityInputs_returnZeroWithoutThrowing` |
| `FuelController.requireValidFuelEntry` baseline (`50000.0`) | Partial: `49999.99`/`50000.0`/`50000.01`; Full: `49999.99`/`50000.0`/`50000.01`; No baseline: `-0.01`/`0.0` | Exact throw vs return litres | `FuelControllerBoundaryTest.requireValidFuelEntry_fullTankBaselineExactBoundaries_enforcesOdometerRules` |
| `VehicleController.validateVehicleInput` | Year `1949`/`1950`/`2030`/`2031`; Odometer `-0.01`/`0`/`NaN`/`±Infinity` | Invalid/valid at exact edges | `VehicleControllerAndRepositoryTest.validateVehicleInput_partitionsAndExactYearOdometerBoundaries` |
| `AIAdvisorController` prompt truncation | `1000` chars vs `1001` chars | `1000` preserved, `1001` truncated to `1000` | `ControllersAndRepositoriesBehaviorTest.aiAdvisor_promptAt1000And1001Chars_truncatesExactlyTo1000AndPersistsSession` |

## 3. Black-Box vs White-Box Testing

- **Black-Box (requirements / input-output without relying on internal state):**
  - `FuelEconomyCalculatorTest` (`test1`–`test5`): full-tank/partial-fill MPG specifications.
  - `OverpassStationLookupTest`: Overpass QL query format and JSON parsing specs.
  - `FuelControllerBoundaryTest.validateAgainstSummaryAndFuelPriceHelpers_returnExpectedContracts`: contract-level validation outputs.
  - `ControllersAndRepositoriesBehaviorTest.settingsController_togglesBackupExportImportAndCsvDelegation_worksEndToEnd`: end-to-end export → clear → inspect → restore round-trip.
- **White-Box (internal branches, commit boundaries, generation counters, concurrency):**
  - `BackupImportMediaSafetyTest`: exercises `dbCommitted == false` vs `true`, `null` vs empty reference set, and outer-catch post-commit cleanup branches.
  - `ResetRestoreLifecycleTest` & `ControllersAndRepositoriesBehaviorTest.aiAdvisor_staleLifecycleGeneration_dropsPersistenceAndCallback`: exercises `AppLifecycleQuiesceCoordinator` generation checks before/after async operations and `finally` lock release.
  - `EntityMapperComprehensiveTest`: exercises every `if`/`else` branch inside `EntityMapper` (`TYPE_FUEL`, `TYPE_SERVICE`, `TYPE_GENERAL`, `deriveBucket` for Today / This Week / This Month, `expenseId > 0` vs `serviceId` fallback, null-default branches), achieving **100.0% line / 87.5% branch coverage** on `EntityMapper`.
  - `DetectorBoundaryAndPartitionTest`: exercises high-confidence fast streak disqualification, stale `STILL` expiry, stationary re-anchoring, and out-of-order timestamp resets.

## 4. Exception and Specification Contract Testing

| Contract / Exception | Verified Behavior | Exact Test Method |
|---|---|---|
| `ValidationException` (`FuelController.requireValidFuelEntry`) | Throws with field name and message on invalid amount, price, litres underflow, negative/non-finite odometer, or baseline violation | `ScdPhaseAComplianceTest.fuelController_requireValidFuelEntry_enforcesContractsWithValidationException`; `FuelControllerBoundaryTest.requireValidFuelEntry_zeroNegativeNanAndInfinity_throwsValidationException` |
| `BackupPersistenceException` (`BackupExportManager.parseBackupJsonOrThrow`) | Wraps `JsonSyntaxException` preserving original cause | `ScdPhaseAComplianceTest.backupExport_parseBackupJsonOrThrow_preservesCauseInBackupPersistenceException` |
| `OdometerRecalculationEngine.recalculateOrThrow` | Enforces preconditions while preserving compatibility | `ScdPhaseAComplianceTest.odometerEngine_recalculateOrThrow_enforcesPreconditionsAndPreservesCompatibility` |
| `PitStopException` hierarchy | All 4 classes in `exception` package hit **100%** line coverage | Verified in JaCoCo report |
