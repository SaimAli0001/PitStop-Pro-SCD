# PitStop Pro SCD — Final v1.0.0 Release Evidence

**Release date:** 22 December 2026  
**Repository:** [SaimAli0001/PitStop-Pro-SCD](https://github.com/SaimAli0001/PitStop-Pro-SCD)  
**v1.0.0 tag commit:** `bd21572146da1bb9041297559886b54e85242c89`  
**Post-PR #21 main validation commit:** `130ec284ccb602bbae893b4cd5e65d8d7b8b87b8`  
**Tag:** `v1.0.0`

## 1. Verified GitHub workflows

| Workflow | Result | Evidence |
|---|---|---|
| v1.0.0 main Android CI Run #17 | Success | [Run #17](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51089428056) |  
| Post-PR #21 main Android CI Run #23 | Success | [Run #23](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51113294755) |
| Tag-triggered Release Run #1 | Success | [Release Run #1](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51092684061) |
| GitHub Release | Published | [v1.0.0](https://github.com/SaimAli0001/PitStop-Pro-SCD/releases/tag/v1.0.0) |

The v1.0.0 main CI Run #17 ran tests, core coverage verification, static analysis, Javadoc completeness/generation and debug packaging. Release Run #1 repeated verification, built debug and unsigned release APKs, generated checksums, uploaded the verification archive and published the release. After documentation PR #21 was merged, main CI Run #23 passed again on the updated main commit, including tests, the core coverage gate, static-analysis execution, Javadoc generation, debug packaging and artifact uploads.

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
- Main CI Run #23 artifacts: debug APK, Javadoc HTML and quality reports. At the time of the 23 December 2026 check, the Javadoc and quality-report artifacts expire on **5 January 2027**; the debug APK artifact expires on **21 January 2027**.
- Javadoc count verified in the downloaded artifact: 305 HTML files.

Download and retain the Run #23 Javadoc and quality-report ZIPs before their expiry if they are required as standalone hand-in files. The v1.0.0 APKs remain available as GitHub Release assets.
