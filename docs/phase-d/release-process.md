# PitStop Pro SCD — Release Process and Published v1.0.0

**Release status:** Published successfully on 22 December 2026.

| Item | Final value |
|---|---|
| App version | `versionName = 1.0.0` |
| Android version code | `versionCode = 2` |
| Main commit | `bd21572146da1bb9041297559886b54e85242c89` |
| Tag | `v1.0.0` |
| GitHub Release | [PitStop Pro v1.0.0](https://github.com/SaimAli0001/PitStop-Pro-SCD/releases/tag/v1.0.0) |
| Main CI | [Run #17 - success](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51089428056) |
| Release workflow | [Run #1 - success](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51092684061) |

## 1. Platform-specific package

PitStop Pro is a native Android application written in Java and XML. The course accepted the Android application as the executable package for this project. The deliverable is therefore an Android APK; no desktop Java application or `java -jar` file is required or claimed.

The published release contains:

1. `pitstop-pro-v1.0.0-debug.apk` — debug-signed and installable for academic evaluation.
2. `pitstop-pro-v1.0.0-release-unsigned.apk` — R8-optimized release build; it must be signed externally before Android installation.
3. `SHA256SUMS.txt` — checksums for the two APK assets.

No private release signing keystore is committed or configured. This is intentional for the academic release.

## 2. Release verification

The tag-triggered workflow reran unit tests, the core-logic coverage gate, static analysis, and both APK builds before publishing the GitHub Release.

Final evidence:
- 38 JVM/Robolectric suites and 232 tests passed (0 failures, 0 errors, 0 skipped).
- Core business-logic line coverage: 82.68% (minimum required: 70%).
- Checkstyle: 0 errors and 91 warnings.
- PMD: 171 findings (6 intentional P1 null-contract findings and 165 P3).
- SpotBugs: 97 findings.
- Javadoc generated in main CI: 305 HTML files.

See [latest-release-run-evidence.md](../quality/latest-release-run-evidence.md) for exact APK sizes, SHA-256 digests and workflow run IDs.

## 3. Safe follow-up release process

Any future correction must be made on a short-lived branch from the latest `main`, reviewed in a pull request, and verified by CI before merge. A bug-fix release should increment the patch version and Android version code (for example, `1.0.1` / `versionCode = 3`) and use a new immutable tag. Do not replace the existing `v1.0.0` tag or silently overwrite its assets.

## 4. Optional production signing

A signed production APK is only needed if later distribution requirements demand it. If so, use encrypted GitHub Actions repository secrets for the signing keystore and passwords, never commit the keystore, and add a separate signing verification step. This optional configuration is outside the delivered academic v1.0.0 scope.
