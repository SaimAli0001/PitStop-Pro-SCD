# PitStop Pro SCD — Pipeline Architecture

This document describes the execution flow, caching, permissions, and artifact retention of the two GitHub Actions workflows introduced in Phase D (`87664db`).

---

## 1. CI & Release Flow Diagram

```mermaid
flowchart TD
    A["Push to integration/main/feature/release<br/>or PR to integration/main<br/>or workflow_dispatch"] --> CI["android-ci.yml (contents: read)"]
    T["Push tag v*.*.*"] --> REL["release.yml (contents: write)"]

    subgraph CI_JOB["Job: verify-and-build (ubuntu-latest, max 25m)"]
        CI --> C1["Checkout v7 + JDK 21 + Android SDK 37 + Gradle Cache"]
        C1 --> C2["chmod +x ./gradlew"]
        C2 --> C3["./gradlew testDebugUnitTest jacocoTestReport<br/>jacocoCoreCoverageVerification staticAnalysis assembleDebug"]
        C3 --> C4["Parse XML reports + SHA-256<br/>Write GITHUB_STEP_SUMMARY<br/>Fail if Checkstyle errors > 0"]
        C4 -->|"if: success()"| C5["Upload pitstop-pro-debug-apk (30d)"]
        C4 -->|"if: always()"| C6["Upload pitstop-pro-quality-reports (14d)"]
    end

    subgraph REL_JOB["Job: build-and-release (ubuntu-latest, max 30m)"]
        REL --> R1["Checkout v7 + JDK 21 + Android SDK 37 + Gradle Cache"]
        R1 --> R2["chmod +x ./gradlew"]
        R2 --> R3["./gradlew testDebugUnitTest jacocoTestReport<br/>jacocoCoreCoverageVerification staticAnalysis<br/>assembleDebug assembleRelease"]
        R3 --> R4["Verify 0 Checkstyle errors + Summary"]
        R4 --> R5["Stage labelled debug & unsigned release APKs<br/>+ generate SHA256SUMS.txt"]
        R5 --> R6["Upload release assets (90d) & reports (30d)"]
        R6 --> R7["Publish GitHub Release (action-gh-release@v3)"]
    end
```

---

## 2. Concurrency & Trigger Policy

| Workflow | Concurrency Group | `cancel-in-progress` | Rationale |
|---|---|---|---|
| `android-ci.yml` | `android-ci-${{ github.ref }}` | `true` | Cancels superseded runs on rapid branch pushes to save runner minutes |
| `release.yml` | `release-${{ github.ref }}` | `false` | Protects tagged release jobs from accidental cancellation mid-publish |

---

## 3. Caching & Execution Efficiency

- **Single cohesive job per workflow:** Avoids checking out, initializing SDK 37, and compiling Android bytecode multiple times across separate jobs.
- **Gradle cache (`gradle/actions/setup-gradle@v6`):** Persists downloaded Maven dependencies, wrapper distributions, and Gradle cache state across workflow runs.
- **`--no-daemon --console=plain`:** Ensures predictable memory usage and readable CI logs on ephemeral runners.

---

## 4. Artifact Inventory & Retention

| Workflow | Artifact Name | Contents | Condition | Retention |
|---|---|---|---|---|
| `android-ci.yml` | `pitstop-pro-debug-apk` | `app/build/outputs/apk/debug/app-debug.apk` | `if: success()` | `30 days` |
| `android-ci.yml` | `pitstop-pro-quality-reports` | JUnit XML, JaCoCo Core/Full/Service XML+HTML, Checkstyle/PMD/SpotBugs XML+HTML | `if: always()` | `14 days` |
| `release.yml` | `pitstop-pro-release-assets-<tag>` | `pitstop-pro-<tag>-debug.apk`, `pitstop-pro-<tag>-release-unsigned.apk`, `SHA256SUMS.txt` | `if: success()` | `90 days` |
| `release.yml` | `pitstop-pro-release-reports-<tag>` | JUnit XML, JaCoCo, Checkstyle, PMD, SpotBugs reports | `if: always()` | `30 days` |

*(Release assets are also attached permanently to the corresponding GitHub Release.)*

---

## 5. Permission Boundaries

- **`android-ci.yml`:** `permissions: contents: read` — cannot push commits, tags, or create releases.
- **`release.yml`:** `permissions: contents: write` — triggered exclusively on version tags matching `v*.*.*` so ordinary PRs and feature branches never receive write permissions.
