# PitStop Pro SCD — Phase D CI/CD Report

**Branch:** `feature/scd-phase-d-cicd`
**Integration baseline:** `c7f9a71`
**Infrastructure commits:**
- `870ac0c` — `build: add CI-safe backend configuration and core coverage gate`
- `7c4dcdc` — `build: make Gradle wrapper executable`
- `87664db` — `ci: add Android CI and release workflows`

---

## 1. Executive Summary

Phase D introduces automated continuous integration, native core-logic coverage enforcement, static-analysis execution, downloadable APK artifacts, and a tag-driven release workflow using GitHub Actions — without committing credentials, `local.properties`, or signing keys.

---

## 2. Workflows Overview

| Workflow | File | Triggers | Permissions | Purpose |
|---|---|---|---|---|
| **Android CI** | `.github/workflows/android-ci.yml` | `push` (`integration/progressive-import`, `main`, `feature/**`, `release/**`), `pull_request` (`integration/progressive-import`, `main`), `workflow_dispatch` | `contents: read` | Runs unit tests, JaCoCo reports, ≥ 70% core coverage gate, static analysis, Checkstyle zero-error check, `assembleDebug`, job summary, and artifact uploads |
| **Release** | `.github/workflows/release.yml` | `push` tags `v*.*.*` | `contents: write` | Runs identical verification gates plus `assembleRelease`, stages labelled APKs + `SHA256SUMS.txt`, uploads artifacts, and publishes a GitHub Release |

---

## 3. Gradle & Android Toolchain

- **Runner OS:** `ubuntu-latest`
- **JDK:** Temurin `21` (`actions/setup-java@v6`) — satisfies Gradle `9.6.0` and the `JavaLanguageVersion.of(21)` unit-test toolchain without downloading a second JDK.
- **Android SDK:** `android-actions/setup-android@v4.0.4` installing `platform-tools`, `platforms;android-37.0`, and `build-tools;36.0.0` with `accept-android-sdk-licenses: true`.
- **Caching:** `gradle/actions/setup-gradle@v6` manages Gradle dependency and build/configuration caches safely.
- **Wrapper:** `gradlew` is tracked as executable (`100755`) in Git (`7c4dcdc`), plus an explicit `chmod +x ./gradlew` step in CI.
- **Actions pinned to current major/stable releases:** `actions/checkout@v7`, `actions/setup-java@v6`, `android-actions/setup-android@v4.0.4`, `gradle/actions/setup-gradle@v6`, `actions/upload-artifact@v7`, `softprops/action-gh-release@v3`.

---

## 4. Quality Gates

| Gate | Behavior | Threshold / Mechanism |
|---|---|---|
| **Unit tests (`testDebugUnitTest`)** | **Hard fail** | All JVM/Robolectric suites must pass (baseline: **37 suites / 225 tests**) |
| **Core-logic coverage (`jacocoCoreCoverageVerification`)** | **Hard fail** | Native Gradle `JacocoCoverageVerification` over the exact `coreLogicCoverageIncludes` / `generatedCoverageExcludes` sets; fails if `LINE` ratio `< 0.70` (current: **82.32%**) |
| **Static analysis (`staticAnalysis`)** | **Execution + Zero-Error Gate** | Checkstyle `14.5.0`, PMD `7.24.0`, and SpotBugs `4.10.5` must execute cleanly; inline parser verifies **0 Checkstyle `error`-severity violations** without breaking CI on the documented Phase C warning baseline (`91` Checkstyle warnings, `170` PMD, `97` SpotBugs) |
| **Debug APK build (`assembleDebug`)** | **Hard fail** | Required before uploading `pitstop-pro-debug-apk` |
| **Release APK build (`assembleRelease`)** | **Hard fail (Release workflow)** | Confirms R8/optimization packaging succeeds on version tags |
| **Emulator tests (`connectedDebugAndroidTest`)** | **Excluded** | Intentionally omitted from GitHub-hosted Linux runners |

---

## 5. Security & Environment Strategy

### Precedence Model (`app/build.gradle.kts`)
All four backend settings (`AI_BACKEND_BASE_URL`, `AI_BACKEND_ACCESS_TOKEN`, `AI_BACKEND_RELEASE_URL`, `AI_BACKEND_RELEASE_ACCESS_TOKEN`) now resolve via configuration-cache-safe `resolveBackendSetting(...)`:

1. `local.properties` *(gitignored — preserves local developer setup untouched)*
2. `providers.environmentVariable(key)` *(Gradle configuration-cache safe for CI)*
3. Existing non-sensitive defaults (`http://10.0.2.2:8000/`, `https://api.pitstoppro.invalid/`, `""`)

### Protecting Secrets & Uploaded APKs
- `BuildConfig.AI_BACKEND_ACCESS_TOKEN` is compiled directly into `classes.dex` inside assembled APKs.
- **No real production credentials are injected into CI workflows.** Workflows pass only safe non-sensitive test placeholders:
  - `AI_BACKEND_BASE_URL: https://ci.example.invalid/`
  - `AI_BACKEND_ACCESS_TOKEN: ci-test-placeholder-token`
  - `AI_BACKEND_RELEASE_URL: https://release.example.invalid/`
  - `AI_BACKEND_RELEASE_ACCESS_TOKEN: ci-release-placeholder-token`
- `AiApiClientAuthTest` (`870ac0c`) validates HTTPS scheme, trailing slash, parsed host, absence of legacy LAN IP `192.168.1.6`, and non-blank token — requiring no private hostname or live network access.
- Backend values are never echoed or printed by Gradle or workflows.
- `android-ci.yml` runs with minimal `permissions: contents: read`; `contents: write` is restricted solely to `release.yml`.

---

## 6. Phase D Compliance Summary

| Requirement | Status |
|---|---|
| CI workflow on pushes (`integration/progressive-import`, `main`, `feature/**`, `release/**`) & PRs | **Implemented** (awaiting first live GitHub Actions run) |
| Configuration-cache-safe env fallback + non-secret CI values | **Implemented & verified locally** (`870ac0c`) |
| Native ≥ 70% core-logic coverage gate (`jacocoCoreCoverageVerification`) | **Implemented & verified locally** (`870ac0c`, 82.32%) |
| Executable `gradlew` (`100755`) | **Implemented & verified** (`7c4dcdc`) |
| Downloadable debug APK & diagnostic report artifacts + job summary | **Implemented** (awaiting first live GitHub Actions run) |
| Tag-triggered release workflow (`v*.*.*`), labelled APKs, `SHA256SUMS.txt` | **Implemented** (`87664db`; tag not yet created) |
| `CHANGELOG.md` and `docs/phase-d/` | **Implemented** |
| Release signing keystore | **Not configured (documented intentionally)** — debug APK installable, release APK unsigned |
| Live GitHub Actions run verification | **Pending** (branch not yet pushed) |
