# PitStop Pro SCD — Phase B TDD & Test-First Evidence

## 1. Historical Honesty Note

Commits prior to Phase B (`5923817` → `09ac9a8`) combined implementation and regression tests in single commits (e.g., progressive module imports, stabilization PRs, and Phase A compliance). Those commits are listed below as **test-with-fix evidence**, not claimed as strict Red → Green commit pairs.

During Phase B on branch `feature/scd-phase-b-testing`, **three authentic Red → Green TDD cycles** were executed with separate `test:` (failing) and `fix:` (passing) commits authored by `M. Saim Ali <msaimali2045@gmail.com>`.

---

## 2. Authentic Phase B Red → Green Cycles

### TDD Cycle 1 — `FuelController.calculateLitres` Non-Finite Input Crash (DEF-005)

1. **RED Commit:** `a4a9a0b` — `test: add failing boundary tests for FuelController non-finite inputs`
   - File: `app/src/test/java/com/example/pitstoppro/FuelControllerBoundaryTest.java`
   - Command run:
     ```powershell
     .\gradlew.bat testDebugUnitTest --tests "com.example.pitstoppro.FuelControllerBoundaryTest" --no-daemon --console=plain
     ```
   - Observed result: **5 tests completed, 1 failed** (exit code `1`):
     ```text
     FuelControllerBoundaryTest > calculateLitres_nanAndInfinityInputs_returnZeroWithoutThrowing FAILED
         java.lang.NumberFormatException: Character N is neither a decimal digit number, decimal point, nor "e" notation exponential mark.
         at java.base/java.math.BigDecimal.valueOf(BigDecimal.java:1371)
         at com.example.pitstoppro.control.FuelController.calculateLitres(FuelController.java:177)
         at com.example.pitstoppro.FuelControllerBoundaryTest.calculateLitres_nanAndInfinityInputs_returnZeroWithoutThrowing(FuelControllerBoundaryTest.java:52)
     ```
2. **GREEN Commit:** `7631488` — `fix: guard FuelController.calculateLitres against non-finite inputs`
   - File: `app/src/main/java/com/example/pitstoppro/control/FuelController.java` (`+2/-1` lines)
   - Fix: added `!Double.isFinite(amountPkr) || !Double.isFinite(pricePerLitre)` guard before `BigDecimal.valueOf(...)`.
   - Observed result: **5 tests completed, 0 failed, 0 errors** (`BUILD SUCCESSFUL in 8s`).

### TDD Cycle 2 — Non-Finite Odometer Guards in `Vehicle`, `VehicleController`, and `VehicleRepository` (DEF-006)

1. **RED Commit:** `8d120a6` — `test: add VehicleController tests including failing non-finite odometer cases`
   - File: `app/src/test/java/com/example/pitstoppro/VehicleControllerAndRepositoryTest.java`
   - Command run:
     ```powershell
     .\gradlew.bat testDebugUnitTest --tests "com.example.pitstoppro.VehicleControllerAndRepositoryTest" --no-daemon --console=plain
     ```
   - Observed result: **4 tests completed, 2 failed** (exit code `1`):
     ```text
     VehicleControllerAndRepositoryTest > validateVehicleInput_partitionsAndExactYearOdometerBoundaries FAILED
         java.lang.AssertionError at VehicleControllerAndRepositoryTest.java:109

     VehicleControllerAndRepositoryTest > odometerUpdates_negativeAndNonFiniteValues_areRejectedAcrossEntityControllerAndRepository FAILED
         java.lang.AssertionError at VehicleControllerAndRepositoryTest.java:120
     ```
2. **GREEN Commit:** `d54e586` — `fix: reject non-finite odometer values in vehicle validation and updates`
   - Files: `Vehicle.java`, `VehicleController.java`, `VehicleRepository.java` (`+6/-3` lines total)
   - Fix: added `!Double.isFinite(...)` checks alongside `< 0` guards.
   - Observed result: **4 tests completed, 0 failed, 0 errors** (`BUILD SUCCESSFUL in 14s`).

### TDD Cycle 3 — `VehicleRepository.updateVehicleSync` Direct Boundary Guard (DEF-007)

1. **RED Commit:** `917597f` — `test: add failing regression test for VehicleRepository.updateVehicleSync non-finite odometers`
   - File: `app/src/test/java/com/example/pitstoppro/VehicleControllerAndRepositoryTest.java`
   - Command run:
     ```powershell
     .\gradlew.bat testDebugUnitTest --tests "com.example.pitstoppro.VehicleControllerAndRepositoryTest" --no-daemon --console=plain
     ```
   - Observed result: **5 tests completed, 1 failed** (exit code `1`):
     ```text
     VehicleControllerAndRepositoryTest > updateVehicleSync_rejectsNegativeAndNonFiniteOdometersAndPreservesValidUpdates FAILED
         android.database.sqlite.SQLiteConstraintException:
         [NOT NULL constraint failed: vehicles.current_odometer_km] (code 1299 SQLITE_CONSTRAINT_NOTNULL)
     ```
2. **GREEN Commit:** `d2395a9` — `fix: reject non-finite and negative odometers in VehicleRepository.updateVehicleSync`
   - File: `app/src/main/java/com/example/pitstoppro/data/repository/VehicleRepository.java` (`+1` line)
   - Fix: added `if (!Double.isFinite(newOdo) || newOdo < 0) return false;` before DB lookup, photo deletion, or adjustment insert.
   - Observed result: **5 tests completed, 0 failed, 0 errors** (`BUILD SUCCESSFUL in 14s`).

---

## 3. Summary of Test-First / Test-With-Fix Commits (7 Verified Examples)

| # | Commit(s) | Type | Module & Description |
|---|---|---|---|
| 1 | `a4a9a0b` → `7631488` | **TDD (Red → Green)** | `FuelController.calculateLitres` rejects `NaN`/`Infinity` without `NumberFormatException` |
| 2 | `8d120a6` → `d54e586` | **TDD (Red → Green)** | `Vehicle`, `VehicleController`, `VehicleRepository.correctOdometerSync` reject non-finite odometer values |
| 3 | `917597f` → `d2395a9` | **TDD (Red → Green)** | `VehicleRepository.updateVehicleSync` rejects non-finite/negative odometers before SQLite write |
| 4 | `76edca9` | Test-with-fix | Duplicate maintenance notification dispatch fix + `MaintenanceNotificationDispatchTest` |
| 5 | `24521dd` | Test-with-fix | Backup restore media safety & fail-safe cleanup + `BackupImportMediaSafetyTest` |
| 6 | `ce7e251` | Test-with-fix | Reset/restore lifecycle quiesce coordinator & race fixes + `ResetRestoreLifecycleTest` |
| 7 | `3454e2c` | Test-with-fix | Phase A compliance contracts, CSV, non-finite fuel economy, empty catch cleanup + `ScdPhaseAComplianceTest` |

## 4. Non-TDD Phase B Coverage Commits

The following commits added specification, boundary, partition, and behavioral tests that passed immediately against existing working code (accurately recorded as coverage additions, not fabricated Red → Green cycles):
- `1b63c2f` — `build: configure JaCoCo unit test coverage reporting`
- `7961a94` — `test: add Priority 1 boundary, partition, and EntityMapper unit tests` (`25/25` passed on first run after signature fixes)
- `2872573` — `test: add Priority 2 controller and repository behavioral tests` (`13/13` passed on first run after signature fixes)
