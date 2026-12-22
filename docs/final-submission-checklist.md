# SE321 Final Submission Checklist

**Project:** PitStop Pro SCD  
**Release:** v1.0.0 (published 22 December 2026)  
**Main commit:** `bd21572146da1bb9041297559886b54e85242c89`

This checklist distinguishes repository/release evidence from manual presentation and identity tasks that still require team action.

## Phase A — Construction and design

| Deliverable | Status | Evidence |
|---|---|---|
| Working application source | Complete | Android application on `main` |
| Pattern documentation (3+ patterns) | Complete | `docs/phase-a/patterns.md` documents seven implemented patterns |
| Specifications / contracts | Complete | `docs/phase-a/specifications.md` |
| Custom exceptions and logging | Complete | `docs/phase-a/error-handling.md` |
| Concurrency description | Complete | `docs/phase-a/concurrency.md` |
| Assignment 3 diagrams | Prepared in handoff | 37-page Word/PDF design attachment; see `docs/design/assignment-3-design-index.md` |

## Phase B — Testing and coverage

| Deliverable | Status | Evidence |
|---|---|---|
| JUnit test suite | Complete | 38 suites / 232 tests in final tagged run |
| Test plan and test-first evidence | Complete | `docs/phase-b/test-plan.md`, `tdd-evidence.md` |
| JaCoCo core coverage ≥70% | Complete | 82.68% core line coverage |
| Defect log | Complete | `docs/phase-b/defect-log.md` |

## Phase C — Refactoring and quality

| Deliverable | Status | Evidence |
|---|---|---|
| 3+ code smells/refactorings | Complete | `docs/phase-c/refactoring-report.md` |
| Before/after metrics | Complete | `docs/phase-c/before-after-metrics.md` |
| Static-analysis before/after | Complete | Phase C comparison plus final v1.0.0 report archive; latest snapshot in `docs/quality/latest-release-run-evidence.md` |

## Phase D — CI and Android release

| Deliverable | Status | Evidence |
|---|---|---|
| CI workflow with green build | Complete | Main CI Run #17 |
| Executable JAR / Package | Complete by course-approved Android adaptation | Android APK package; no desktop JAR required |
| Tag v1.0.0, release notes and changelog | Complete | Tag and [GitHub Release](https://github.com/SaimAli0001/PitStop-Pro-SCD/releases/tag/v1.0.0) published |
| APKs and checksums | Complete | Debug APK, unsigned R8 release APK and SHA256SUMS.txt |

## Phase E — Documentation, demo and viva

| Deliverable | Status | Evidence / remaining action |
|---|---|---|
| README and user guide | Complete | Repository root and `docs/user-guide.md` |
| Javadoc | Complete | 305 HTML files generated and uploaded in main CI Run #17; preserved in handoff |
| Final report (8–10 pages) | Prepared | 9-page Word/PDF report in handoff |
| Group cover sheet | Prepared, not final-print ready | Fill the group number only; all member names and roll numbers are confirmed |
| Demo (10–12 minutes) | **To perform live** | Follow `docs/demo-script.md`; rehearse on the final debug APK |
| Individual contribution evidence | Complete based on repository history and member confirmation | Asif Jan confirms the historic `Asif` / `Asif Khattak` Git identities; see contribution evidence |

## Final manual actions

1. Fill in the group number and verify Wasif John’s roll number from an official university record.
2. Ask Wasif to confirm his GitHub account/commit identity. Do not assign the historical `Asif` account commits to him until confirmed.
3. Rehearse and perform the 10–12 minute Android demo, ensuring each member can explain their own contributions and the code they present.
4. Before printing, cross-check every detailed sequence diagram against Assignment 3's lifeline/message/combined-fragment rules.

The Android APK is the executable package accepted for this project; no `java -jar` artifact is part of this submission.
