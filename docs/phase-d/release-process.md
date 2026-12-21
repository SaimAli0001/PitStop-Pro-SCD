# PitStop Pro SCD — Release Process & Branch Protection

**Target milestone:** `v1.0.0` (not yet bumped, tagged, or published)
**Current app config:** `versionCode = 1`, `versionName = "1.0"` (`app/build.gradle.kts`)

---

## 1. Signing Status & Distribution Policy

The repository intentionally contains **no release signing keystore** (`*.jks` / `*.keystore` / `*.p12` / `secrets.properties` are blocked by `.gitignore`).

For academic release `v1.0.0`, the release workflow publishes **three assets**:
1. **`pitstop-pro-v1.0.0-debug.apk`** — Installable debug-signed APK suitable for direct sideloading and evaluation (built with non-sensitive CI placeholder backend configuration; no production tokens embedded).
2. **`pitstop-pro-v1.0.0-release-unsigned.apk`** — Unsigned release APK proving full release compilation and R8 optimization (`optimization.enable = true`). Android requires signing before installation.
3. **`SHA256SUMS.txt`** — SHA-256 checksums for verifying downloaded asset integrity.

### Optional Future Production Signing (Not Required for Academic `v1.0.0`)
If signed release APKs are later required, store the following strictly as encrypted **GitHub Actions Repository Secrets** (never commit keys):
- `RELEASE_KEYSTORE_BASE64`
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

Decode the keystore to a temporary path on the runner during the release job, pass it to Gradle `signingConfigs.release` via `providers.environmentVariable(...)`, and delete it in an `if: always()` cleanup step.

---

## 2. Step-by-Step `v1.0.0` Release Procedure

Execute these steps **only after** `feature/scd-phase-d-cicd` is merged into `integration/progressive-import` and CI is green:

1. **Create release branch:**
   ```bash
   git checkout integration/progressive-import
   git pull origin integration/progressive-import
   git checkout -b release/v1.0.0
   ```
2. **Bump version & finalize changelog:**
   - Update `versionName = "1.0.0"` (and `versionCode` if needed) in `app/build.gradle.kts`.
   - Move `[Unreleased] — Planned 1.0.0` entries in `CHANGELOG.md` under `## [1.0.0] - YYYY-MM-DD`.
   - Commit: `chore(release): prepare v1.0.0`.
3. **Verify via Pull Request:**
   - Open PR `release/v1.0.0 → integration/progressive-import` (and promote to `main` if desired).
   - Confirm `Android CI` (`Verify, Analyze, and Build Debug APK`) passes all gates.
4. **Merge & tag:**
   ```bash
   git checkout integration/progressive-import
   git pull origin integration/progressive-import
   git tag -a v1.0.0 -m "PitStop Pro SCD v1.0.0"
   git push origin v1.0.0
   ```
5. **Automated publication:**
   - Pushing `v1.0.0` triggers `.github/workflows/release.yml`.
   - Verify the GitHub Release page contains generated release notes, both clearly labelled APKs, and `SHA256SUMS.txt`.
6. **Verify downloaded checksums:**
   ```bash
   sha256sum -c SHA256SUMS.txt
   ```

---

## 3. Rollback Procedure

If a critical defect is found after publishing `v1.0.0`:
1. Mark the GitHub Release as a pre-release or add a warning notice at the top of the release notes (do not silently overwrite tagged binaries).
2. Fix the defect on a `hotfix/v1.0.1` branch from `v1.0.0`, merge through PR + CI gates, bump `versionName = "1.0.1"` / `versionCode`, and tag `v1.0.1`.

---

## 4. Required Manual GitHub Branch-Protection Settings

GitHub branch protection rules cannot be configured from inside the repository alone. Configure them in **GitHub → Settings → Branches → Branch protection rules** for both `integration/progressive-import` and `main`:

1. Enable **Require a pull request before merging** (minimum 1 approving review recommended).
2. Enable **Require status checks to pass before merging**:
   - Select required check: **`Verify, Analyze, and Build Debug APK`** *(from `android-ci.yml`; appears after the first workflow run)*.
   - Enable **Require branches to be up to date before merging**.
3. Enable **Require conversation resolution before merging**.
4. Disable force pushes and branch deletion on protected branches.
