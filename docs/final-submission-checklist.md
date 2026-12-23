# SE321 Final Submission Checklist

**Project:** PitStop Pro SCD  
**Release:** v1.0.0 (published 22 December 2026)  
**v1.0.0 tag target:** `bd21572146da1bb9041297559886b54e85242c89`  
**Post-PR #21 main CI:** Run #23 passed on `130ec284ccb602bbae893b4cd5e65d8d7b8b87b8`

This checklist distinguishes repository/release evidence from manual presentation and identity tasks that still require team action.

## Phase A — Construction and design

| Deliverable | Status | Evidence |
|---|---|---|
| Working application source | Complete | Android application on `main` |
| Pattern documentation (3+ patterns) | Complete | `docs/phase-a/patterns.md` documents seven implemented patterns |
| Specifications / contracts | Complete | `docs/phase-a/specifications.md` |
| Custom exceptions and logging | Complete | `docs/phase-a/error-handling.md` |
| Concurrency description | Complete | `docs/phase-a/concurrency.md` |
| Assignment 3 diagrams | Complete (inspected) | Two class-diagram views, use case, 7 SSDs, 7 detailed sequences (all meet 5 lifelines / 10 messages / 2 fragments), 7 activity diagrams and 4-state diagram verified in the 37-page handoff |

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
| CI workflow with green build | Complete | Post-PR #21 main CI Run #23 passed; [workflow evidence](https://github.com/SaimAli0001/PitStop-Pro-SCD/actions/runs/51113294755) |
| Executable JAR / Package | Complete by course-approved Android adaptation | Android APK package; no desktop JAR required |
| Tag v1.0.0, release notes and changelog | Complete | Tag and [GitHub Release](https://github.com/SaimAli0001/PitStop-Pro-SCD/releases/tag/v1.0.0) published |
| APKs and checksums | Complete | Debug APK, unsigned R8 release APK and SHA256SUMS.txt |

## Phase E — Documentation, demo and viva

| Deliverable | Status | Evidence / remaining action |
|---|---|---|
| README and user guide | Complete | Repository root and `docs/user-guide.md` |
| Javadoc | Complete | 305 HTML files verified in the v1.0.0 release evidence; the later main CI Run #23 also uploaded a Javadoc artifact |
| Final report (8–10 pages) | Prepared | 9-page Word/PDF report in handoff |
| Group cover sheet | Complete | Updated cover sheet marks the group/project number N/A because none was assigned in the course handout |
| Physical-device testing | Complete (team-confirmed) | Team confirms the final APK was tested on a physical device and works as expected (23 December 2026) |
| Demo (10–12 minutes) | **To perform live** | 11-minute script is prepared; rehearse and deliver the live demonstration |  
| Individual contribution evidence | Complete with review-status disclosure | Official roster and contribution mapping are documented; PR approvals and PRs without submitted reviews are distinguished in `docs/contribution-evidence.md` |

## Final manual actions

1. Print the updated group cover sheet; the group/project number is marked **N/A (not assigned by the course)**.
2. Rehearse and perform the 10–12 minute Android demo, ensuring each member can explain their own contributions and the code they present.
3. Download and retain the Run #23 Javadoc and quality-report artifacts before their 5 January 2027 expiry.
4. Bring the Assignment 3 design handoff, application, repository and reports open before the presentation.

The Android APK is the executable package accepted for this project; no `java -jar` artifact is part of this submission.
