# PitStop Pro SCD — Final v1.0.0 Release Evidence

**Release date:** 22 December 2026  
**Repository:** [SaimAli0001/PitStop-Pro-SCD](https://github.com/SaimAli0001/PitStop-Pro-SCD)  
**Main / tag commit:** `bd21572146da1bb9041297559886b54e85242c89`  
**Tag:** `v1.0.0`

## 1. Verified GitHub workflows

| Workflow | Result | Evidence |
|---|---|---|
| Main Android CI Run #17 | Success | [Run #17](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51089428056) |
| Tag-triggered Release Run #1 | Success | [Release Run #1](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51092684061) |
| GitHub Release | Published | [v1.0.0](https://github.com/SaimAli0001/PitStop-Pro-SCD/releases/tag/v1.0.0) |

Main CI ran tests, core coverage verification, static analysis, Javadoc completeness/generation and debug packaging. Release Run #1 repeated verification, built debug and unsigned release APKs, generated checksums, uploaded the verification archive and published the release.

## 2. Final tagged-run results

| Measure | Final result |
|---|---:|
| JUnit / Robolectric | **38 suites / 232 tests** |
| Failures / errors / skipped | **0 / 0 / 0** |
| Core line coverage | **5,294 / 6,403 = 82.68%** |
| Core branch coverage | **2,421 / 4,092 = 59.16%** |
| Full app line / branch | **57.42% / 42.90%** |
| Service layer line / branch | **26.27% / 19.88%** |
| Checkstyle | **0 errors / 91 warnings** |
| PMD | **171 findings: 6 intentional P1 contracts, 165 P3** |
| SpotBugs | **97 findings** |
| Generated Javadoc | **305 HTML files** |

**Interpretation:** The required core-logic line coverage threshold (70%) passed. Checkstyle had no error-severity findings. PMD and SpotBugs findings are not zero and remain documented technical debt. SpotBugs also reported unresolved external/JDK classpath references in its log; the static-analysis Gradle task was configured to retain findings rather than fail on them.

## 3. Published Android APK assets

The course accepted the native Android application as the executable package. No desktop JAR is required or claimed.

| Asset | Size | SHA-256 |
|---|---:|---|
| `pitstop-pro-v1.0.0-debug.apk` | 102,745,039 bytes | `31501c93f5289a08a7a9d927b9bb8d3eb981b9cb6f60680d8aa42fb8aa851ce5` |
| `pitstop-pro-v1.0.0-release-unsigned.apk` | 97,597,206 bytes | `632b2fbd617fe073b8e08bef5142fc51d0e6da3162f1b0fb4896aa0245e7ba66` |
| `SHA256SUMS.txt` | 201 bytes | Published with release |

The debug APK is debug-signed and installable for academic evaluation. The release APK is R8-optimized but unsigned; it requires external signing before installation. No private signing keystore is committed.

## 4. Retained report artifacts

- Release Run #1 artifact archive: JUnit XML, JaCoCo XML/HTML, Checkstyle, PMD and SpotBugs reports.
- Main CI Run #17 artifact archive: debug APK, Javadoc HTML and quality reports.
- Javadoc count verified in the downloaded artifact: 305 HTML files.

The workflow-artifact downloads have retention dates; the separate closeout handoff includes local copies of the Javadoc ZIP and release-report ZIP so they can be retained beyond GitHub Actions artifact expiry.
