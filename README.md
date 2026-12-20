# PitStop Pro

> **Your car. Your care. Your control.**

PitStop Pro is a local-first Android application designed to help vehicle owners keep track of trips, fuel consumption, maintenance schedules, and vehicle-related expenses. It combines phone-based trip estimation, user-confirmed fuel logging, configurable maintenance reminders, vehicle records, and an AI-assisted vehicle-care information feature in one application.

This README is the working project specification and the main reference for implementation. It records the current product direction, planned behaviour, proposed technical design, known constraints, and decisions that still need to be made. Where a detail is not finalized, it is marked as **TBD** rather than treated as an implemented feature.

---

## Table of contents

1. [Project overview](#1-project-overview)
2. [Project information](#2-project-information)
3. [Problem statement and objectives](#3-problem-statement-and-objectives)
4. [Scope](#4-scope)
5. [Target users and core scenarios](#5-target-users-and-core-scenarios)
6. [Application structure and screens](#6-application-structure-and-screens)
7. [Functional requirements](#7-functional-requirements)
8. [Important business rules](#8-important-business-rules)
9. [Proposed technology stack](#9-proposed-technology-stack)
10. [High-level architecture](#10-high-level-architecture)
11. [Data model](#11-data-model)
12. [Location, tracking, and Android permissions](#12-location-tracking-and-android-permissions)
13. [Privacy and security](#13-privacy-and-security)
14. [Non-functional requirements](#14-non-functional-requirements)
15. [Testing strategy](#15-testing-strategy)
16. [Development roadmap](#16-development-roadmap)
17. [Suggested repository structure](#17-suggested-repository-structure)
18. [Development setup](#18-development-setup)
19. [Configuration and secrets](#19-configuration-and-secrets)
20. [Acceptance criteria](#20-acceptance-criteria)
21. [Known risks and mitigations](#21-known-risks-and-mitigations)
22. [Open decisions](#22-open-decisions)
23. [Team and responsibilities](#23-team-and-responsibilities)
24. [Glossary](#24-glossary)
25. [Project status](#25-project-status)
26. [SCD Assignment 03 alignment](#26-scd-assignment-03-alignment)

---

## 1. Project overview

Vehicle owners commonly maintain trip, fuel, service, and expense information in separate places or rely on memory. This makes it difficult to understand running costs, keep service history organized, and anticipate upcoming maintenance.

PitStop Pro aims to bring these activities together. A user can register one or more vehicles, select an active vehicle, review its estimated distance travelled, inspect trip history, record refuelling, monitor fuel economy, set maintenance intervals, and review expenses. Optional AI and receipt-reading features are intended to reduce the effort needed to understand vehicle symptoms and enter information from receipts.

### Product principles

- **Local-first:** core vehicle information and records are stored on the user's device. An account is not required for the planned core experience.
- **User-confirmed records:** detecting a location or a possible refuelling stop must never create a fuel or expense record by itself.
- **Transparent estimates:** GPS-based distance is an estimate derived from the phone, not a reading from the car's ECU or instrument cluster.
- **Configurable maintenance:** intervals belong to the user's vehicle and can be changed. Example intervals in mockups are illustrative, not universal service recommendations.
- **Assisted, not authoritative, AI:** AI output is general guidance and must not be presented as a confirmed mechanical diagnosis.
- **Clear permission use:** the application must explain why location, activity recognition, camera, and notification permissions are needed.

## 2. Project information

| Item | Details |
|---|---|
| Project name | PitStop Pro |
| Tagline | Your car. Your care. Your control. |
| Project type | Android mobile application |
| Academic context | Mobile Application Development semester project |
| Program / semester | BS Software Engineering, 5th semester |
| Institution | Air University Islamabad |
| Development environment | Android Studio |
| Planned implementation language | Java |
| Planned UI technology | XML layouts and Android Views |
| Planned local database | SQLite, likely accessed through a repository/DAO layer |
| Initial product model | Local-first; no account required for core features |
| Group number | TBD |

### Team

| Member | Student ID |
|---|---:|
| Muhammad Saim Ali | 242288 |
| Yumna Sajal | 242250 |
| Umaymah Gul | 242274 |

The final group number, instructor details, and any required course metadata should be added when confirmed.

### Separate SCD Assignment 03 group

The uploaded `SCD_Assignment03.docx` identifies a separate SCD assignment group. Keep this roster distinct from the MAD project roster above unless the course teams are formally changed.

| Member | Student ID |
|---|---:|
| Muhammad Saim Ali | 242288 |
| Yumna Sajal | 242250 |
| Muhammad Asif Jan | 242256 |

| SCD assignment detail | Value |
|---|---|
| Assignment | SCD Assignment 03 |
| Submitted to | Ma’am Hina Khan |

## 3. Problem statement and objectives

### Problem statement

Vehicle information is often scattered across fuel receipts, workshop invoices, notes, trip histories, and personal estimates. Owners may forget service dates or odometer readings, may not know their actual fuel economy, and may find it difficult to calculate how much they spend on a vehicle over time. Existing manual methods also require repeated data entry.

### Objectives

1. Provide one place to manage information for multiple vehicles.
2. Estimate trip distance using the Android phone's location services when the user enables tracking.
3. Maintain trip history and show how estimated trips affect the application's odometer estimate.
4. Make fuel entry simple while requiring the user to confirm every transaction.
5. Calculate fuel economy only when enough valid full-tank information is available.
6. Let users configure kilometre-based and date-based maintenance intervals.
7. Remind users about upcoming and overdue maintenance.
8. Organize fuel, maintenance, repair, and other vehicle expenses.
9. Provide basic vehicle-care guidance using vehicle context and the user's question.
10. Reduce receipt data entry through on-device text recognition, subject to user review.

## 4. Scope

### 4.1 Planned core scope

- First-time vehicle setup and vehicle profile management.
- Multiple vehicles with one active vehicle selected at a time.
- GPS-based trip estimation with a visible tracking notification while tracking is active.
- Trip history and trip details.
- Manual odometer correction.
- Petrol-station stop prompt, followed by a separate fuel-entry form after user confirmation.
- Fuel history and full-tank-to-full-tank economy calculation.
- Configurable maintenance items, service history, and reminders.
- Expense records and summary analytics.
- Local data persistence.
- Settings and permission controls.

### 4.2 Planned supporting features

- AI Care Assistant using selected vehicle details, mileage, maintenance history, and a user-described symptom.
- Receipt scanner using on-device text recognition, with a review-and-confirm step before saving.
- Map and station information through Google Maps Platform APIs, subject to API key setup, billing requirements, quotas, and current terms.

### 4.3 Outside the current scope

Unless the team deliberately expands the project, the following are not part of the initial build:

- Reading actual odometer, fuel level, engine codes, or other live telemetry from a vehicle ECU.
- Remote vehicle control, immobilization, or anti-theft functionality.
- Guaranteed mechanical diagnosis or repair instructions.
- Automatic creation of financial records from GPS, station detection, or OCR without user confirmation.
- Mandatory account creation or cloud synchronization.
- A guaranteed live petrol-price feed. Any displayed suggested price must have a clear source and an editable/manual fallback.

## 5. Target users and core scenarios

### Target users

Private vehicle owners who want a simple way to understand how much they drive, when maintenance is approaching, how much they spend, and how their fuel economy changes.

### Core scenarios

**A. Registering a vehicle**

1. The user opens the application for the first time.
2. The user enters vehicle details and the current odometer reading.
3. The application saves the vehicle locally and selects it as the active vehicle.
4. The dashboard displays the vehicle and its starting odometer baseline.

**B. Reviewing the dashboard**

1. The user opens Home.
2. The dashboard shows the active vehicle, estimated odometer, distance tracked, available fuel-economy information, recent spending, and the next maintenance item.
3. The user can navigate to trips, records, maintenance, or the vehicle profile.

**C. Recording a trip**

1. The user enables automatic trip tracking and grants the required permissions.
2. The application detects a likely driving activity and starts an opt-in tracking session.
3. A persistent Android notification indicates that trip recording is active.
4. The application records filtered location samples and estimates distance.
5. The trip is finalized when the vehicle is considered stationary for the configured period, or when the user ends it manually.
6. The estimated trip distance is added to the application's estimated odometer.

**D. Recording fuel after a station stop**

1. The application detects that the user has stopped near a petrol station for the configured dwell period.
2. It sends a notification asking whether the user refuelled.
3. **Yes, refuelled** opens the separate Add Fuel Entry screen.
4. The form may be prefilled with the selected vehicle, station, date/time, and estimated odometer.
5. The user enters the amount paid, verifies or edits the price per litre, reviews the calculated litres, and marks whether the tank was filled completely.
6. The application saves one fuel record and one linked expense when the user submits the form.
7. **No, didn't refuel** dismisses the prompt without creating a record. **Later** snoozes the prompt.

**E. Managing maintenance**

1. The user opens Records and selects Maintenance.
2. The application groups items into overdue, due soon, and upcoming categories.
3. The user opens an item to view its interval, last service information, and next due reading.
4. The user can edit the interval or log a completed service.
5. Logging a service updates the maintenance baseline and records the associated expense when an amount is provided.

**F. Reviewing expenses and asking the assistant**

1. The user reviews spending by category and month.
2. The user opens the AI Care Assistant and asks a question about the active vehicle.
3. The application sends only the context needed for the request to the selected AI service.
4. The assistant provides preliminary information and safety cautions where relevant.

## 6. Application structure and screens

The current UI mockups define the visual direction: a dark interface, a lime accent colour, compact cards, clear status indicators, and a five-item bottom navigation. The mockups are design references. Their sample numbers, vehicle details, dates, and transaction values are demonstration content and must not be treated as actual application records or fixed defaults.

### Main navigation

| Destination | Purpose |
|---|---|
| Home | Dashboard, active vehicle summary, quick actions, recent activity |
| Garage | Vehicle list and vehicle profiles |
| Trips | Live tracking, trip history, and trip details |
| Records | Fuel, maintenance, and expenses |
| AI | AI Care Assistant |

Settings and notifications are accessible from the relevant screen headers. The receipt scanner and Add Fuel Entry are separate task screens rather than bottom-navigation destinations.

### Screen inventory

| # | Screen / mockup | Main responsibilities |
|---:|---|---|
| 1 | First-Time Vehicle Setup | Vehicle photo/type, manufacturer, model, year, fuel type, optional registration/engine, starting odometer |
| 2 | Main Dashboard | Active vehicle, estimated odometer, tracked distance, fuel economy when available, spending, next service, quick actions, recent activity |
| 3 | My Garage | List vehicles, identify active vehicle, add/select a vehicle |
| 4 | Vehicle Profile | Vehicle details, odometer estimate/correction, vehicle statistics, recent logs |
| 5 | Live Trip Tracking | Map/route preview, trip distance, duration, estimated speed, tracking status, end-trip control |
| 6 | Trip History | Filter trips by period, show distance and duration, open trip details |
| 7 | Trip Details | Route, start/end, distance, duration, odometer impact, estimate disclaimer |
| 8 | Fuel Overview | Fuel economy trend, total litres/spend, refuelling history |
| 9 | Add Fuel Entry | Amount paid, price per litre, calculated litres, full-tank option, odometer, fuel type, station, date/time |
| 10 | Maintenance Overview | Overdue, due soon, and upcoming service items |
| 11 | Maintenance Item Details | Interval, last service, due reading, alert threshold, service history, log service |
| 12 | Expenses & Analytics | Category totals, monthly spending, cost per kilometre, expense history and filters |
| 13 | AI Care Assistant | Vehicle-aware question and answer, basic inspection suggestions, safety warning |
| 14 | Receipt Scanner | Capture/import a receipt and review extracted values |
| 15 | Settings & Permissions | Tracking, permissions, station prompts, maintenance alerts, units, local-data controls |
| 16 | Android Notification Shade Preview | Example of the station prompt, trip-recording notification, and maintenance alerts |

### Navigation and screen behaviour

- The active vehicle should remain clear when the user moves between vehicle-related screens.
- A vehicle switch should update the displayed trips, fuel records, maintenance items, and expenses to that vehicle.
- Add Fuel Entry must be reachable from the station notification and from Records.
- The notification-shade mockup represents Android system notifications. It is not a conventional in-app screen.
- Receipt scanning must lead to a review state. Extracted text must not be saved as a confirmed record until the user accepts or edits it.

## 7. Functional requirements

The following IDs should be retained in implementation notes, test cases, and issue tracking.

| ID | Requirement | Priority |
|---|---|---|
| FR-01 | The application shall allow the user to add, edit, view, and remove a vehicle. | Must |
| FR-02 | The application shall support multiple vehicles and one active vehicle selection. | Must |
| FR-03 | The application shall store a starting odometer reading for each vehicle. | Must |
| FR-04 | The user shall be able to correct the estimated odometer manually. | Must |
| FR-05 | The application shall allow the user to enable or disable automatic trip tracking. | Must |
| FR-06 | When tracking is enabled and permissions are granted, the application shall estimate trip distance from phone location samples. | Must |
| FR-07 | The application shall show when trip tracking is active and provide a way to end a trip. | Must |
| FR-08 | The application shall save trip history with dates, duration, estimated distance, and available route data. | Must |
| FR-09 | The application shall identify a possible petrol-station stop and ask the user whether refuelling occurred. | Should |
| FR-10 | The station prompt shall provide Yes, No, and Later actions. | Should |
| FR-11 | Selecting Yes shall open a separate fuel-entry screen. | Must |
| FR-12 | The user shall confirm the amount paid, price per litre, litres, odometer, and full/partial tank status before saving. | Must |
| FR-13 | Saving a fuel entry shall create exactly one fuel record and one linked expense. | Must |
| FR-14 | The application shall show fuel history and fuel spending. | Must |
| FR-15 | The application shall calculate fuel economy only when valid full-tank data is available. | Must |
| FR-16 | The user shall be able to create and configure maintenance items for a vehicle. | Must |
| FR-17 | Maintenance items shall support kilometre-based and/or date-based due conditions. | Should |
| FR-18 | The application shall display overdue, due-soon, and upcoming maintenance items. | Must |
| FR-19 | The user shall be able to log a completed service and update the service baseline. | Must |
| FR-20 | The application shall create and categorize vehicle expenses. | Must |
| FR-21 | The application shall display monthly and category-based expense summaries. | Should |
| FR-22 | The application shall provide an AI Care Assistant using relevant vehicle context. | Could |
| FR-23 | The application shall allow a user to scan/import a receipt and review extracted fields before saving. | Could |
| FR-24 | The application shall provide settings for permissions, tracking, alerts, and units. | Must |
| FR-25 | The application shall retain core vehicle and record data locally without requiring account registration. | Must |

Priority meanings: **Must** = required for the core build; **Should** = important if time and integration allow; **Could** = optional enhancement if the core features are stable.

## 8. Important business rules

These rules are central to data correctness and should be implemented before polishing the UI.

### 8.1 Odometer estimate

- The app's odometer is an **estimated application value**, initialized from the value entered by the user.
- A completed GPS trip can add its accepted estimated distance to the vehicle's application odometer.
- A manual correction updates the odometer baseline and should be recorded with a timestamp and, where useful, the previous value.
- The app must not label this value as an ECU reading or claim that it is the vehicle's instrument-cluster reading.
- If GPS data is missing, inaccurate, or rejected, the user must be able to correct the value.

### 8.2 Trip distance

- Trip distance is calculated from phone location data and may differ from the vehicle's actual distance.
- Location samples should be filtered to reduce errors caused by poor accuracy, stationary GPS drift, and unrealistic jumps.
- The app should avoid starting or finalizing repeated trips from noisy activity transitions.
- Trip start/end points and route display should be optional when location data is unavailable or the user denies permission.

### 8.3 Station prompt and fuel transaction

- A station match is only a possible refuelling event, not proof of a purchase.
- The prompt should appear only after the vehicle is believed to have stopped within the configured station area for a dwell period.
- The user must explicitly choose to add a fuel entry.
- No and Later must not create a fuel record or expense.
- The Yes action opens the Add Fuel Entry screen; it does not immediately save a transaction.
- Submission creates one FuelRecord and one linked Expense. The two records must be linked by an ID or relationship to prevent duplicate spending totals.
- If a price per litre is suggested from a previous entry or an external source, it must be editable and clearly identified as suggested.
- If a reliable price is unavailable, the user can enter it manually. The app should not invent a current fuel price.

### 8.4 Fuel economy calculation

Use a full-tank-to-full-tank method rather than deriving economy from arbitrary partial refuels.

1. A full-tank entry establishes or refreshes the full-tank reference point.
2. Litres added by partial fills after that reference are accumulated.
3. At the next confirmed full-tank entry, calculate distance since the previous full-tank reference.
4. Divide that distance by the total litres added since the previous full-tank reference, including the litres in the final fill.
5. Reset the accumulation for the next interval.
6. If there is no valid full-tank reference or the odometer values are invalid, show that more data is needed rather than displaying a misleading economy value.

Formula:

```text
Distance travelled = Current full-tank odometer - Previous full-tank odometer
Fuel used (approx.) = Sum of litres added between the two full-tank entries
Fuel economy (km/L) = Distance travelled / Fuel used
```

The method assumes the tank is filled to a comparable full level at both reference entries. The UI should make this limitation understandable.

### 8.5 Maintenance intervals

- Each maintenance interval is configurable per vehicle and item.
- Items may be due based on distance, date, or both.
- Example values visible in design mockups are sample content, not universal manufacturer recommendations.
- The app should encourage users to follow their vehicle's owner manual or qualified service provider for suitable intervals.
- Brake condition and other wear-based components may require physical inspection; a kilometre counter alone cannot establish their actual condition.
- Logging a service updates the last-service date/odometer and recalculates the next due point.

### 8.6 Expense integrity

- Fuel entries should appear in fuel history and in expense totals through one linked transaction, not as two independent charges.
- Service entries may link to one expense. Avoid double counting when the user records service and cost in the same workflow.
- The UI should distinguish a missing amount from a zero-cost transaction.
- Cost-per-kilometre calculations should be hidden or marked unavailable until a valid distance and expense range exists.

### 8.7 AI output

- AI output is informational and not a diagnosis.
- Responses should use relevant context only and should not invent service history or vehicle facts.
- Potentially dangerous symptoms must produce clear advice to stop driving when appropriate and seek professional inspection.
- API keys must not be embedded in the Android application.

## 9. Proposed technology stack

The following is the current implementation direction. Exact dependency versions and service choices should be confirmed when the Android project is initialized.

| Layer | Planned technology | Purpose / notes |
|---|---|---|
| IDE | Android Studio | Android development and debugging |
| Language | Java | Main application code |
| UI | XML layouts with Android Views | Screens, forms, cards, navigation |
| Lists | RecyclerView; ListView only where appropriate | Trips, vehicles, fuel, maintenance, expenses |
| Local persistence | SQLite | Store core data locally; a structured DAO/repository layer should isolate database operations |
| Location | Fused Location Provider | Receive location updates for trip estimation |
| Activity detection | Activity Recognition APIs | Help infer driving start/stop transitions |
| Background tracking | Android foreground service | Keep an active trip session visible to the user |
| Maps | Google Maps SDK for Android | Display routes and map context, subject to setup and quotas |
| Places / station lookup | Google Places API or a justified alternative | Identify nearby petrol stations; must have manual fallback |
| Notifications | Android notification APIs | Trip status, station prompt, maintenance reminders |
| Receipt text recognition | Google ML Kit Text Recognition | Extract candidate text on-device for user review |
| AI service | Cohere or Gemini, final provider TBD | Generate preliminary vehicle-care guidance |
| Optional AI backend | Python + FastAPI | Keep provider keys off the device and mediate AI requests |
| Version control | Git and GitHub | Source control and team collaboration |

### Technology notes

- Google Maps Platform services may require a billing-enabled Cloud project, API-key restrictions, and quota controls. A free allowance, if available, is not a guarantee of zero cost. Confirm current pricing and terms before enabling a service.
- Keep an offline/manual path for important functions such as adding trips or fuel records when map or station services are unavailable.
- AI provider free tiers, rate limits, model availability, and terms can change. The core app must remain usable if the AI service is unavailable.
- ML Kit is intended for on-device receipt text recognition. OCR results are suggestions and require user review.

## 10. High-level architecture

The Android application should be divided into clear layers so the UI does not directly own database, location, or API logic.

```text
Presentation Layer
  Activities / Fragments / XML Views / RecyclerView Adapters
                 |
                 v
Application / Domain Layer
  Use Cases / Validation / Calculations / Business Rules
                 |
       +---------+-----------+
       |         |           |
       v         v           v
Repository   Tracking     Integration
Interfaces   Controller   Interfaces
       |         |           |
       v         v           +------------------+
SQLite / DAO  Location &    Maps / Places APIs  |
              Activity APIs                  AI Backend
                                            (FastAPI)
```

### Architectural responsibilities

- **Presentation:** renders screens, collects input, shows validation/errors, and observes state.
- **Domain:** owns calculations and rules such as fuel economy, maintenance due status, and expense aggregation.
- **Repository:** provides a consistent interface for reading and writing vehicles, trips, fuel records, maintenance, and expenses.
- **Tracking controller/service:** manages trip state, location updates, activity transitions, and tracking notification.
- **Integration layer:** wraps Maps/Places, OCR, and AI calls so service-specific code does not spread across the app.
- **Local database:** the source of truth for core records in the local-first design.

The team may use Activities only or a combination of Activities and Fragments. Choose one navigation pattern early and keep it consistent. Avoid placing all business logic inside one Activity.

## 11. Data model

The domain model discussed for PitStop Pro contains the following entities. It is a starting point for the SQLite schema, not a final migration script. Attribute names, keys, cardinalities, and normalization should be finalized before database implementation.

| Entity | Purpose | Likely key information |
|---|---|---|
| Vehicle | A vehicle managed by the user | vehicle ID, make, model, year, registration, fuel type, engine details, starting/current estimated odometer, active status |
| Trip | A recorded journey | trip ID, vehicle ID, start/end time, estimated distance, duration, start/end locations, tracking source/status |
| LocationSample | A location point collected during a trip | sample ID, trip ID, latitude, longitude, timestamp, accuracy, optional speed |
| FuelRecord | A user-confirmed refuelling event | fuel ID, vehicle ID, station ID if known, date/time, amount paid, unit price, litres, odometer, full-tank flag |
| PetrolStation | A detected or selected station | station ID, provider/place ID, name, location, optional address |
| MaintenanceItem | A configured service component | item ID, vehicle ID, name, interval distance/date, last-service baseline, alert threshold, enabled status |
| ServiceRecord | A completed maintenance event | service ID, vehicle ID, maintenance item ID, date, odometer, workshop, notes, optional expense link |
| Reminder | A due/overdue notification record or schedule | reminder ID, vehicle ID, related item, due condition, trigger state, scheduled date/status |
| Expense | A financial entry | expense ID, vehicle ID, category, amount, date, description, optional source-record link |
| GeneralExpense | A possible specialization or category-specific expense model | relationship to Expense is TBD; avoid storing the same expense twice |
| DiagnosticSession | An AI assistance interaction | session ID, vehicle ID, user question, context snapshot, response, date/time, provider metadata where appropriate |
| ReceiptData | Extracted receipt fields awaiting or supporting confirmation | receipt ID, image/file reference if retained, extracted merchant/date/amount/litres/price, review status, linked record ID |

### Relationship direction (draft)

- One Vehicle can have many Trips, FuelRecords, MaintenanceItems, ServiceRecords, Reminders, Expenses, and DiagnosticSessions.
- One Trip can have many LocationSamples.
- One PetrolStation can be associated with many FuelRecords; a FuelRecord may have no station if entered manually.
- One MaintenanceItem can have many ServiceRecords and Reminders over time.
- A ServiceRecord may link to one Expense.
- A FuelRecord should link to exactly one Expense when the fuel transaction is saved through the fuel form.
- A ReceiptData item may be linked to a confirmed FuelRecord or Expense after user review; unconfirmed OCR data should not count as a transaction.

### Data-model decisions to resolve

1. Decide whether `GeneralExpense` is a subtype of `Expense`, a category, or an unnecessary duplicate. Do not create parallel expense rows for the same payment.
2. Decide how a service cost is linked to an Expense and how that relationship is displayed in total spending.
3. Decide how location samples are retained and whether raw samples are removed after trip processing.
4. Define deletion behaviour when a Vehicle is removed. The UI should explain whether its related records are deleted or retained.
5. Add database indexes for common lookups such as records by vehicle and date.
6. Use stable primary keys and foreign-key constraints where supported by the selected SQLite approach.

## 12. Location, tracking, and Android permissions

Automatic tracking is one of the most technically sensitive parts of the project. It must be transparent, opt-in, and resilient to Android background restrictions.

### Planned tracking flow

1. The user enables Automatic Trip Tracking in Settings.
2. The application explains why location and activity recognition are needed.
3. The application requests permissions at the point they are needed and handles denial gracefully.
4. Activity recognition can signal a likely driving transition.
5. A tracking component starts an active trip and obtains location updates through the selected location provider.
6. An ongoing notification indicates that trip recording is active and provides an accessible control to end tracking.
7. The application filters samples and calculates estimated distance.
8. A stop/dwell rule or user action finalizes the trip.
9. The trip and its accepted distance are saved locally.

### Permission checklist

| Permission / capability | Reason | Fallback if denied |
|---|---|---|
| Location while in use | Map display and foreground trip tracking | Manual trip entry or no route tracking |
| Background location, if required by the final tracking design | Continue opt-in tracking when the app is not visible | Explain reduced automatic tracking and offer manual start/stop |
| Activity recognition | Help detect likely driving transitions | User starts/stops tracking manually |
| Notifications | Show active tracking, station prompts, and maintenance alerts | In-app status and reminder history; explain that system alerts are unavailable |
| Camera | Capture a receipt | Import a supported image or enter details manually |
| Network | Maps/Places and AI requests | Core local records remain available; show service unavailable state |

The exact permission declarations and request sequence depend on the Android target SDK and operating-system version selected for the project. Verify the current platform rules during implementation. Do not assume a permission is granted just because it was granted on a development device.

### Tracking safeguards

- Clearly indicate when GPS tracking is active.
- Provide a visible stop control and an ongoing notification.
- Avoid collecting location when tracking is disabled, except for a clearly explained feature that the user has enabled.
- Handle GPS loss, low accuracy, denied permissions, battery restrictions, process death, and device restart.
- Do not claim that phone GPS distance is equivalent to the car's odometer.
- Test on a physical Android phone; emulator-only testing is insufficient for reliable location and activity-transition behaviour.

## 13. Privacy and security

- Core vehicle and expense records should be stored locally on the device.
- No account is required for the planned core experience.
- Explain location use before enabling automatic tracking.
- Do not hide ongoing location tracking. Maintain the Android-required notification while an active foreground tracking service runs.
- Keep API keys and provider secrets out of source control and the APK.
- If an AI backend is used, send only the data required to answer the user's request.
- Do not upload receipt images unless a later, explicit design decision requires it. On-device OCR is preferred for the current plan.
- Provide a clear application-data deletion action and explain what it removes.
- Avoid logging sensitive information, exact routes, receipts, or API secrets in debug logs.
- Define retention for raw GPS samples and receipt images before release.

## 14. Non-functional requirements

| ID | Requirement |
|---|---|
| NFR-01 | Core features such as viewing vehicles and saved records should work without an internet connection. |
| NFR-02 | The interface should remain usable on common Android phone screen sizes. |
| NFR-03 | Forms should validate required values and reject impossible or inconsistent inputs. |
| NFR-04 | Data should remain consistent when a user changes the active vehicle. |
| NFR-05 | The application should prevent duplicate linked fuel and expense entries. |
| NFR-06 | Permission denial or third-party service failure should not crash the application. |
| NFR-07 | Background tracking should be visible and controlled by the user. |
| NFR-08 | Calculated values should disclose when they are estimates or unavailable due to insufficient data. |
| NFR-09 | UI, database, business logic, and external integrations should be separated enough to support testing and maintenance. |
| NFR-10 | Sensitive data and service credentials should not be exposed in logs, the APK, or the repository. |

## 15. Testing strategy

Testing should cover calculations, persistence, workflows, Android permissions, and device behaviour. Do not rely only on visual inspection.

### Unit tests

- Fuel litres = amount paid / price per litre.
- Fuel economy for valid full-tank intervals.
- Partial-fill accumulation between full-tank entries.
- Behaviour when no full-tank reference exists.
- Odometer correction and trip-distance addition.
- Maintenance status: upcoming, due soon, overdue.
- Monthly expense totals and cost-per-kilometre availability.
- Input validation for negative values, zero price, invalid dates, and decreasing odometer values.

### Integration tests

- Add/edit/select vehicle and reload it from SQLite.
- Save trip and associated location samples.
- Complete a trip and update the estimated odometer once only.
- Station prompt Yes opens the form; No and Later do not write records.
- Submitting Add Fuel Entry creates exactly one FuelRecord and one linked Expense.
- Log service and verify maintenance baseline and expense linking.
- Delete data and verify the documented deletion behaviour.
- AI unavailable/offline state does not block local functionality.
- Receipt OCR review does not save a transaction before confirmation.

### Device and permission tests

- Location permission granted, denied, and revoked while the app is in use.
- Background location behaviour on the chosen Android versions.
- Activity recognition unavailable or denied.
- Notifications disabled by the user.
- GPS loss and recovery during a trip.
- App moved to the background during tracking.
- Device battery-saving restrictions.
- Station prompt while stationary and while passing a station.
- Screen rotation and process recreation where applicable.

### Manual acceptance checks

- A new user can register a vehicle and reach the dashboard.
- All five bottom-navigation destinations open correctly.
- Selecting another vehicle changes all vehicle-scoped data.
- A fuel prompt never creates a record until the user submits the form.
- Fuel and expense totals do not double-count linked records.
- Unavailable economy and analytics are not replaced by invented values.
- Tracking state is visible and can be stopped.

## 16. Development roadmap

Implement the project in vertical slices so that each phase leaves a working application.

| Phase | Work | Completion outcome |
|---|---|---|
| 0. Project foundation | Create Android Studio project, package ID, Git repository, app theme, navigation shell, database setup | App builds and opens with the agreed navigation structure |
| 1. Vehicle management | Setup form, validation, Garage, Vehicle Profile, active-vehicle handling | User can save and switch vehicles locally |
| 2. Records foundation | SQLite entities/DAOs/repositories, fuel form, expense form, record lists | Records can be created, displayed, edited, and retained |
| 3. Maintenance | Configurable maintenance items, due calculations, service history, local reminders | Maintenance overview and service logging work |
| 4. Trip tracking | Permission flow, activity detection, location updates, foreground service, trip history, manual correction | A physical-device trip can be recorded and reviewed |
| 5. Station-assisted fuel workflow | Station lookup/dwell logic, notification actions, Add Fuel Entry hand-off, duplicate prevention | A detected stop leads to a user-confirmed fuel entry |
| 6. Dashboard and analytics | Dashboard summaries, fuel economy, expense trends, recent activity | Dashboard values derive from saved records and valid calculations |
| 7. Optional enhancements | Receipt OCR and AI Care Assistant/backend | Optional services work with graceful offline/error states |
| 8. Hardening and delivery | Device testing, bug fixing, documentation, screenshots, demo preparation | Stable academic submission build and supporting documentation |

Prioritize Phases 0–6 before spending significant time on optional AI polish or receipt scanning.

## 17. Suggested repository structure

This is a suggested structure for a Java/XML Android application. Adjust package names and module paths to match the actual Android Studio project.

```text
PitStopPro/
├── README.md
├── .gitignore
├── docs/
│   ├── design/
│   ├── diagrams/
│   ├── test-cases/
│   └── decisions/
├── app/
│   ├── build.gradle
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/<package-name>/
│       │   │   ├── data/
│       │   │   │   ├── database/
│       │   │   │   ├── dao/
│       │   │   │   ├── model/
│       │   │   │   └── repository/
│       │   │   ├── domain/
│       │   │   │   ├── model/
│       │   │   │   ├── usecase/
│       │   │   │   └── calculation/
│       │   │   ├── tracking/
│       │   │   ├── notifications/
│       │   │   ├── integrations/
│       │   │   │   ├── maps/
│       │   │   │   ├── places/
│       │   │   │   ├── ai/
│       │   │   │   └── receipt/
│       │   │   └── ui/
│       │   │       ├── home/
│       │   │       ├── garage/
│       │   │       ├── trips/
│       │   │       ├── records/
│       │   │       ├── assistant/
│       │   │       └── settings/
│       │   └── res/
│       │       ├── layout/
│       │       ├── drawable/
│       │       ├── mipmap/
│       │       ├── values/
│       │       └── navigation/   # only if Navigation Component is selected
│       ├── test/
│       └── androidTest/
├── backend/                    # optional FastAPI service for AI requests
│   ├── app/
│   ├── requirements.txt
│   └── README.md
└── .github/                    # optional workflows/templates
```

### Code organization rules

- Keep Activities/Fragments focused on UI coordination.
- Put calculations in testable Java classes that do not depend on Android Views.
- Use repositories for database access; do not issue SQL directly from click listeners.
- Keep API clients behind integration interfaces.
- Use resource files for user-facing text, dimensions, and colours rather than hardcoding them throughout layouts.
- Use descriptive names and small methods. Avoid one oversized Activity or database helper containing the entire application.

## 18. Development setup

### Prerequisites

- Android Studio installed.
- A compatible JDK as required by the selected Android Gradle Plugin.
- Android SDK platform and build tools selected by the project.
- Git installed and a shared GitHub repository created.
- A physical Android phone for testing GPS, activity detection, notifications, and background behaviour.
- Optional Google Cloud project and API keys if Maps/Places is integrated.
- Optional Python environment if the FastAPI AI backend is used.

### Initial setup checklist

1. Create a new Android Studio project using Java and XML Views.
2. Choose and record the application ID/package name.
3. Select the minimum and target SDK after checking the course/device requirements and current Android platform requirements.
4. Create the Git repository and commit the clean project skeleton.
5. Add the agreed theme, colour resources, typography, and bottom navigation.
6. Add the local database layer and implement the Vehicle model first.
7. Run the application on an emulator and at least one physical Android device.
8. Add third-party services only when the corresponding core workflow is ready to integrate.

### Build and run

Open the project root in Android Studio, allow Gradle sync to complete, select the `app` run configuration, choose an emulator or connected device, and run the application.

Typical command-line checks, once the Gradle wrapper exists:

```bash
# Windows Command Prompt / PowerShell
.\gradlew.bat assembleDebug
.\gradlew.bat test
.\gradlew.bat connectedAndroidTest

# macOS / Linux
./gradlew assembleDebug
./gradlew test
./gradlew connectedAndroidTest
```

These commands are standard Gradle tasks; whether connected tests run depends on a connected device/emulator and the test configuration.

## 19. Configuration and secrets

Do not commit credentials to GitHub.

| Configuration | Handling |
|---|---|
| Google Maps API key | Restrict to the Android application/package and signing certificate as supported; enable only required APIs; set quotas and billing alerts |
| Google Places API key | Restrict separately or use an appropriately secured key strategy; enable only the required Places features |
| AI provider key | Store on the FastAPI server in an environment variable or deployment secret, never in the APK |
| Backend base URL | Use a build configuration or non-secret environment-specific config |
| Local database | Store in app-private storage; do not commit generated database files containing user data |

A billing alert is not necessarily a hard spending cap. Verify current provider controls, pricing, and terms before enabling billable APIs.

## 20. Acceptance criteria

The initial project can be considered functionally ready for demonstration when the following are satisfied:

- [ ] A user can add at least one vehicle and select it as active.
- [ ] Vehicle data survives application restart.
- [ ] The dashboard shows values derived from stored data, with unavailable values labelled appropriately.
- [ ] The user can add and view trip records.
- [ ] Automatic trip tracking is opt-in, visibly active, and can be stopped.
- [ ] GPS-derived distance is labelled as an estimate.
- [ ] The user can manually correct the estimated odometer.
- [ ] A station notification provides Yes, No, and Later actions.
- [ ] Yes opens a separate Add Fuel Entry form.
- [ ] No and Later do not create fuel or expense records.
- [ ] Submitting a fuel entry creates one fuel record and one linked expense, without double counting.
- [ ] Fuel economy is calculated only when valid full-tank data is available.
- [ ] Maintenance items can be configured and show correct due status.
- [ ] A completed service updates the maintenance baseline.
- [ ] Expense totals correctly aggregate categories and months.
- [ ] AI and OCR failures do not prevent access to core local records.
- [ ] Permissions and data usage are explained to the user.

## 21. Known risks and mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| GPS errors in dense areas or indoors | Incorrect estimated trip distance | Filter poor samples, label estimates, allow correction, test real journeys |
| Android background restrictions | Trips may stop or fail to start automatically | Use the appropriate foreground-service design, explain permissions, test multiple OS versions and device settings |
| Battery usage | User may disable tracking | Make tracking opt-in, use appropriate update intervals, expose tracking state and controls |
| False petrol-station detection | Unwanted notifications | Require station proximity plus stationary dwell, deduplicate prompts, allow snooze/disable |
| Incorrect fuel economy | Misleading dashboard value | Use full-tank logic and hide results until enough valid data exists |
| Duplicate expense records | Inflated spending totals | Link FuelRecord/ServiceRecord to Expense and test exactly-once creation |
| External API cost or quota limits | Maps/Places features may stop working or incur charges | Restrict keys, set quotas, monitor usage, provide manual fallback, verify current pricing |
| AI provider changes or limits | Assistant unavailable | Keep AI optional, isolate provider integration, show graceful error state |
| OCR misreads receipt | Incorrect financial details | Require field-by-field review and explicit confirmation |
| Scope growth | Core app remains unfinished | Complete core slices first; treat AI/OCR as optional enhancements |

## 22. Open decisions

These items should be resolved as the project is initialized. Do not guess them in code or documentation.

| Decision | Current status |
|---|---|
| Android application ID / package name | TBD |
| Minimum SDK and target SDK | TBD; verify course requirements and current Android rules |
| Android Gradle Plugin and dependency versions | TBD at project creation |
| Activity-only or Activity + Fragment navigation | TBD |
| SQLite implementation approach (SQLiteOpenHelper or another approved abstraction) | TBD |
| Google Maps and Places integration | Planned; billing, API selection, and quota setup to be verified |
| Petrol-station detection radius and stationary dwell duration | TBD; configurable values should be tested in real locations |
| Exact automatic trip start/stop thresholds | TBD; must be validated on a physical device |
| AI provider (Cohere or Gemini) | TBD |
| FastAPI hosting/deployment method | TBD; optional for AI integration |
| Receipt image retention policy | TBD; on-device processing preferred |
| Backup/export/import requirement | TBD |
| Group number and final academic metadata | TBD |

## 23. Team and responsibilities

The team should divide work by feature ownership while agreeing on shared models, database contracts, naming conventions, and Git workflow before parallel implementation.

| Member | Current assignment |
|---|---|
| Muhammad Saim Ali | TBD |
| Yumna Sajal | TBD |
| Umaymah Gul | TBD |

Suggested collaboration practices:

- Agree on entity fields and repository method signatures before separate screens are implemented.
- Use feature branches and meaningful commits.
- Do not have multiple team members independently modify the same database schema without coordination.
- Review pull requests for build success, data consistency, and UI behaviour.
- Keep task status and known bugs in GitHub Issues or the team's chosen tracker.

## 24. Glossary

| Term | Meaning in PitStop Pro |
|---|---|
| Active vehicle | The vehicle currently selected for dashboard and record views |
| Application odometer | The app's estimated distance reading, initialized or corrected by the user and updated using accepted trip estimates |
| GPS estimate | Distance calculated from phone location samples; not a direct vehicle reading |
| Full-tank reference | A user-confirmed full refill used as an anchor for a fuel-economy interval |
| Partial fill | A fuel entry where the user did not fill the tank completely |
| Station dwell | The time the device/vehicle remains near a station before a prompt can be considered |
| Linked expense | An expense entry associated with a fuel or service record so the same payment is not counted twice |
| Foreground service | An Android service used for user-visible ongoing work such as active trip tracking |
| OCR | Optical character recognition; in this project, text extraction from a receipt image |
| AI Care Assistant | A feature that provides preliminary vehicle-care information, not a certified mechanical diagnosis |

## 25. Project status

**Current stage:** Product definition and UI mockup review. Implementation has not been documented as complete in this file.

### Completed planning/design work

- [x] Project name and product direction selected.
- [x] Local-first, no-account-required core experience established.
- [x] Main navigation and screen inventory outlined.
- [x] High-fidelity UI mockups prepared for the main workflows.
- [x] Separate Android notification-shade mockup prepared for the petrol-station prompt and other alerts.
- [x] Core fuel, trip, maintenance, and expense workflows described.
- [ ] Android Studio project initialized.
- [ ] Package name, SDK levels, and dependency versions recorded.
- [ ] Database schema finalized and implemented.
- [ ] Vehicle setup and Garage implemented.
- [ ] Core records and maintenance implemented.
- [ ] Automatic trip tracking implemented and tested on a physical device.
- [ ] Petrol-station prompt and user-confirmed fuel workflow implemented.
- [ ] Dashboard analytics validated against stored records.
- [ ] AI and receipt scanning evaluated for time and integration feasibility.
- [ ] Final test pass and academic demo completed.

### Change log

| Date | Change |
|---|---|
| 2026-12-05 | Created the initial project README and consolidated the current product, design, workflow, and implementation plan. |
| 2026-12-05 | Added the SCD Assignment 03 functional/non-functional requirements, OOA class inventory, UML deliverable constraints, state model, and implementation traceability checklist. |

---

## 26. SCD Assignment 03 alignment

This section records the requirements in the uploaded `SCD_Assignment03.docx` and connects them to the actual Android implementation. The SCD assignment is a design and modelling deliverable for the same PitStop Pro system. It must remain aligned with the code we build; it should not become a separate, contradictory description of the application.

### Implemented persistence, backup & SCD Phase A documentation

The implemented Android application uses a local-first persistence stack with **Room SQLite** as the single source of truth, complemented by **JSON** (full backup archive) and **CSV** (spreadsheet-compatible fuel and expense export/parsing):

- **Room SQLite (v1, exported schema):** `PitStopDatabase` (`app/src/main/java/com/example/pitstoppro/data/database/PitStopDatabase.java`) manages 12 entities and 8 DAOs with foreign-key constraints enabled and all writes serialized on `DB_EXECUTOR`.
- **JSON SAF ZIP Backup & Restore (v1):** `BackupExportManager` / `BackupImportManager` package all Room tables into `backup.json` alongside `vehicle_photos/` and `receipts/` media files with pre-restore snapshots, atomic transactions, rollback-safe media cleanup, and lifecycle quiescing.
- **CSV Export (RFC-4180, Spreadsheet Ledger):** `SettingsActivity` exposes **Export Fuel Records (CSV)** and **Export Expenses Ledger (CSV)** via Android's Storage Access Framework (`CreateDocument("text/csv")`), streaming rows directly from Room via `SettingsController` → `AppDataRepository` → `CsvRecordCodec` (`app/src/main/java/com/example/pitstoppro/data/backup/CsvRecordCodec.java`). CSV is intentionally export-only in the UI because it does not preserve relational IDs (`stationId`, `receiptId`, `receiptUri`), fuel `dateLabel`, or `Expense` subtype identity (`FuelRecord`/`ServiceRecord`); use the JSON ZIP backup for lossless full restore. The validated CSV parser is retained as codec functionality.
- **Phase A Technical Documentation:**
  - [Design Patterns (`docs/phase-a/patterns.md`)](docs/phase-a/patterns.md)
  - [Method Contracts & Specifications (`docs/phase-a/specifications.md`)](docs/phase-a/specifications.md)
  - [Error Handling & Logging (`docs/phase-a/error-handling.md`)](docs/phase-a/error-handling.md)
  - [Concurrency & Race-Condition Prevention (`docs/phase-a/concurrency.md`)](docs/phase-a/concurrency.md)

**Important:** SCD and MAD have separate course records and different group rosters in the supplied documents. Do not silently combine their member lists or instructor details. See Section 2 for the SCD assignment roster and Section 23 for the MAD project roster.

### 26.1 Required SCD assignment structure

The uploaded assignment is organized into two main questions:

**Question 1: Object-Oriented Analysis and UML Class Diagram**

- Introduce the system and state its functional and non-functional requirements.
- Identify major classes and categorize them as **Entity**, **Boundary**, or **Control** classes.
- Specify class attributes with visibility and data types.
- Specify operations with visibility, parameter names/types, and return types.
- Provide a complete UML class model. The supplied submission presents the domain entity model and the Boundary/Control view as two connected diagrams for readability.
- Explain class relationships and multiplicities, the abstract class and inheritance, composition and aggregation, coupling, and cohesion.

**Question 2: UML Behavioural Diagrams**

- Create one use case diagram for the system.
- Create System Sequence Diagrams (SSDs) for the seven major use cases.
- Create detailed sequence diagrams for those use cases.
- Create activity diagrams for those use cases.
- Create a state transition diagram for the `MaintenanceItem` entity.

### 26.2 SCD functional requirements (source baseline)

Keep these IDs as a separate namespace from the product requirement IDs in Section 7. These are the functional requirements stated in the SCD assignment and should be traceable to code and tests.

| SCD ID | Functional requirement |
|---|---|
| SCD-FR-01 | The system shall allow the user to create, view, update, and select a vehicle profile. |
| SCD-FR-02 | The system shall store the selected vehicle’s current odometer value and allow a manual correction with confirmation. |
| SCD-FR-03 | The system shall request permission before using activity recognition and location services for trip tracking. |
| SCD-FR-04 | When a vehicle activity transition is detected and tracking is enabled, the system shall offer or start a tracked trip according to the user’s tracking settings. |
| SCD-FR-05 | During an active trip, the system shall collect location samples, filter samples using accuracy and plausibility checks, and estimate the distance travelled. |
| SCD-FR-06 | When a trip is completed, the system shall save the trip distance and update the selected vehicle’s estimated odometer. |
| SCD-FR-07 | The system shall display a trip route on a map when location samples are available and the user opens the trip details. |
| SCD-FR-08 | The system shall detect a possible stop near a petrol station using station proximity and dwell conditions, then ask the user to confirm refuelling. |
| SCD-FR-09 | After confirmation, the system shall validate fuel transaction fields and save the fuel purchase as a fuel record and an expense. |
| SCD-FR-10 | The system shall calculate fuel economy only when consecutive full-tank records are available and shall show the calculation as pending otherwise. |
| SCD-FR-11 | The system shall allow the user to create maintenance items with a component name, last-service odometer, interval, and early-alert distance. |
| SCD-FR-12 | The system shall calculate the next due odometer and remaining kilometres for each maintenance item. |
| SCD-FR-13 | The system shall update maintenance status after odometer changes and schedule a local notification when configured thresholds are reached. |
| SCD-FR-14 | The system shall allow the user to record completed maintenance and recalculate the next due odometer. |
| SCD-FR-15 | The system shall allow manual expense entry and receipt-assisted expense entry. |
| SCD-FR-16 | The system shall use on-device text recognition to extract receipt text and shall allow the user to review and correct extracted fields before saving. |
| SCD-FR-17 | The system shall allow the user to submit a vehicle-related question to an AI service and display informational suggestions with a safety disclaimer. |
| SCD-FR-18 | The system shall display a dashboard containing the selected vehicle’s odometer, trip totals, fuel economy, expenses, and maintenance alerts. |
| SCD-FR-19 | The system shall display lists of trips, fuel records, maintenance records, and expenses using a list-based interface such as RecyclerView. |

### 26.3 SCD non-functional requirements (source baseline)

| SCD ID | Category | Requirement |
|---|---|---|
| SCD-NFR-01 | Usability | Screens shall use consistent labels, clear validation messages, and a small number of steps for common record-entry tasks. |
| SCD-NFR-02 | Reliability | The system shall not silently treat a missing or inaccurate GPS sample as a valid distance. Users shall be able to correct odometer values. |
| SCD-NFR-03 | Privacy | Location tracking shall be opt-in, clearly indicated while active, and limited to trip recording. AI requests shall send only the context needed for the question. |
| SCD-NFR-04 | Performance | Local vehicle, fuel, and maintenance records shall be available without a network connection. External maps and AI functions may require connectivity. |
| SCD-NFR-05 | Compatibility | The interface shall support common Android phone screen sizes and handle permission differences across supported Android versions. |
| SCD-NFR-06 | Maintainability | UI, control logic, entities, and data access shall be separated so changes in one layer do not require rewriting unrelated modules. |
| SCD-NFR-07 | Data integrity | Amounts, odometer readings, fuel quantities, and maintenance intervals shall be validated before persistent storage. |
| SCD-NFR-08 | Safety | AI output shall be labelled as informational guidance and shall recommend professional inspection for urgent or safety-related symptoms. |

### 26.4 Required object-oriented class inventory

The following names and categories are taken from the SCD class model. They are the reference inventory for the assignment and should guide the Java package and class design. The attribute and operation tables immediately below capture the SCD model’s stated fields and method signatures; update this README if a deliberate model change is approved.

**Entity classes**

| Class | Responsibility in the SCD model |
|---|---|
| `Vehicle` | Stores the vehicle profile and estimated odometer. |
| `Trip` | Stores a journey, its timestamps, distance, and status. |
| `LocationSample` | Stores a sampled location point and supports validity and distance checks. |
| `Expense` *(abstract)* | Stores common expense data and defines category behaviour. |
| `FuelRecord` | Stores a refuelling event, fuel quantity, price, odometer, and full-tank status. |
| `ServiceRecord` | Stores a completed maintenance/service event. |
| `GeneralExpense` | Stores a non-fuel/general expense and optional receipt reference. |
| `MaintenanceItem` | Stores a component's interval, last-service baseline, due reading, and status. |
| `ReceiptData` | Stores receipt image/text and extracted candidate fields for review. |
| `DiagnosticSession` | Stores the user's vehicle-care question, context, response, and status. |
| `Reminder` | Stores a maintenance reminder and its trigger/status. |
| `PetrolStation` | Stores station identity, location, and address information. |

**Boundary classes**

| Class | Main interface responsibility |
|---|---|
| `DashboardActivity` | Display the selected vehicle summary and allow vehicle selection. |
| `VehicleActivity` | Display and submit the vehicle form. |
| `TripActivity` | Display an active trip, render available route points, and end tracking. |
| `FuelActivity` | Display the station prompt and submit a confirmed fuel entry. |
| `MaintenanceActivity` | Display maintenance items and submit service details. |
| `ExpenseActivity` | Capture/choose a receipt and confirm expense details. |
| `AssistantActivity` | Send the user's question and display informational advice. |

**Control classes**

| Class | Main orchestration responsibility |
|---|---|
| `DashboardController` | Load dashboard summary and analytics for a vehicle and period. |
| `VehicleController` | Register and update vehicle profiles. |
| `TripTrackingController` | Start/finish trips, accept location samples, and update estimated odometer. |
| `FuelController` | Find nearby stations, save confirmed fuel entries, and calculate mileage. |
| `MaintenanceController` | Evaluate due status, record service, and create reminders. |
| `ExpenseController` | Scan receipts, validate expense input, and save expenses. |
| `AIAdvisorController` | Build vehicle context, request guidance, and save diagnostic sessions. |

#### Class attributes and operations from the SCD model

The visibility notation below follows the assignment: `-` means private and `+` means public. Keep the declared parameter types and return types visible in the UML and use them as the starting contract when implementing the Java classes. Where the assignment uses supporting types such as `TripStatus`, `MaintenanceStatus`, `VehicleInput`, `FuelInput`, `ExpenseInput`, `ServiceInput`, `DateRange`, or `ExpenseDraft`, define the corresponding type or an implementation-equivalent model deliberately rather than leaving unexplained placeholders.

**Entity class definitions**

| Entity class | Private attributes (`-`) | Public operations (`+`) |
|---|---|---|
| `Vehicle` | `vehicleId: long`; `make: String`; `model: String`; `modelYear: int`; `registrationNo: String`; `currentOdometerKm: double` | `updateOdometer(km: double): boolean`; `totalDistanceKm(): double` |
| `Trip` | `tripId: long`; `startedAt: LocalDateTime`; `endedAt: LocalDateTime`; `distanceKm: double`; `status: TripStatus` | `start(): void`; `addDistance(km: double): void`; `complete(): void` |
| `LocationSample` | `sampleId: long`; `latitude: double`; `longitude: double`; `speedKmh: double`; `accuracyM: float`; `recordedAt: LocalDateTime` | `isValid(): boolean`; `distanceFrom(p: LocationSample): double` |
| `Expense` *(abstract)* | `expenseId: long`; `vehicleId: long`; `date: LocalDateTime`; `amountPKR: BigDecimal`; `description: String` | `validate(): boolean`; `getCategory(): String` *(abstract)* |
| `FuelRecord` | `odometerKm: double`; `litres: double`; `pricePerLitre: BigDecimal`; `isFullTank: boolean` | `calculateLitres(): double`; `getCategory(): String`; `validate(): boolean` |
| `ServiceRecord` | `maintenanceItemId: long`; `odometerKm: double`; `serviceType: String`; `notes: String` | `getCategory(): String`; `validate(): boolean` |
| `GeneralExpense` | `category: String`; `receiptUri: String` | `getCategory(): String`; `validate(): boolean` |
| `MaintenanceItem` | `itemId: long`; `componentName: String`; `intervalKm: double`; `earlyAlertKm: double`; `lastServiceOdometerKm: double`; `dueAtOdometerKm: double`; `status: MaintenanceStatus` | `remainingKm(currentKm: double): double`; `updateStatus(currentKm: double): MaintenanceStatus`; `markServiced(km: double): void` |
| `ReceiptData` | `receiptId: long`; `imageUri: String`; `extractedText: String`; `amountText: String`; `dateText: String`; `confidence: float` | `hasRequiredFields(): boolean`; `toExpenseDraft(): ExpenseDraft` |
| `DiagnosticSession` | `sessionId: long`; `question: String`; `vehicleContext: String`; `response: String`; `createdAt: LocalDateTime`; `status: String` | `setResponse(text: String): void`; `markFailed(): void` |
| `Reminder` | `reminderId: long`; `title: String`; `triggerOdometerKm: double`; `status: String` | `markSent(): void`; `snooze(days: int): void` |
| `PetrolStation` | `placeId: String`; `name: String`; `latitude: double`; `longitude: double`; `address: String` | `distanceFrom(lat: double, lng: double): double` |

**Boundary class definitions**

| Boundary class | Private attributes (`-`) | Public operations (`+`) |
|---|---|---|
| `DashboardActivity` | `selectedVehicleId: long` | `displaySummary(): void`; `selectVehicle(id: long): void` |
| `VehicleActivity` | `selectedVehicleId: long` | `showVehicleForm(): void`; `submitVehicle(data: VehicleInput): void` |
| `TripActivity` | `activeTripId: long` | `showActiveTrip(): void`; `renderRoute(points: List): void`; `endTrip(): void` |
| `FuelActivity` | `vehicleId: long` | `showStationPrompt(s: PetrolStation): void`; `submitFuel(data: FuelInput): void`; `displayMileage(kmL: double): void` |
| `MaintenanceActivity` | `vehicleId: long` | `showMaintenanceList(): void`; `submitService(data: ServiceInput): void` |
| `ExpenseActivity` | `vehicleId: long` | `captureReceipt(): void`; `confirmExpense(data: ExpenseInput): void` |
| `AssistantActivity` | `vehicleId: long` | `sendQuestion(text: String): void`; `displayAdvice(text: String): void` |

**Control class definitions**

| Control class | Private dependency (`-`) | Public operations (`+`) |
|---|---|---|
| `DashboardController` | `repository: LocalDataRepository` | `loadSummary(vehicleId: long): DashboardSummary`; `loadAnalytics(vehicleId: long, period: DateRange): AnalyticsData` |
| `VehicleController` | `repository: VehicleRepository` | `registerVehicle(data: VehicleInput): Vehicle`; `updateVehicle(v: Vehicle): boolean` |
| `TripTrackingController` | `locationClient: FusedLocationClient` | `startTrip(v: Vehicle): Trip`; `addSample(p: LocationSample): void`; `finishTrip(): Trip`; `updateOdometer(t: Trip): double` |
| `FuelController` | `placesClient: PlacesClient` | `findStations(lat: double, lng: double): List`; `saveFuel(data: FuelInput): FuelRecord`; `calculateMileage(): double` |
| `MaintenanceController` | `notificationService: NotificationService` | `evaluateDue(v: Vehicle): List`; `recordService(data: ServiceInput): ServiceRecord`; `createReminder(item: MaintenanceItem): Reminder` |
| `ExpenseController` | `textRecognizer: TextRecognizer` | `scanReceipt(uri: String): ReceiptData`; `saveExpense(data: ExpenseInput): Expense`; `validateExpense(data: ExpenseInput): boolean` |
| `AIAdvisorController` | `aiGateway: AIGateway` | `buildContext(v: Vehicle): String`; `requestAdvice(q: String, ctx: String): DiagnosticSession`; `saveSession(s: DiagnosticSession): void` |

The class model is an academic design baseline. During coding, some dependencies may be represented by Android SDK types or interfaces rather than literal classes with the exact names above. Preserve the responsibilities and behaviour, and record any intentional difference in the class diagram and this README so the implementation and SCD submission remain consistent.

### 26.5 Class relationships and design constraints

The implementation and UML model should preserve and explain these relationships from the SCD assignment:

- `Vehicle` to `Trip`: one vehicle can have zero or many trips; each trip belongs to one vehicle. The assignment models trip history using aggregation.
- `Vehicle` to `Expense`: one vehicle can have zero or many expenses; each expense belongs to one vehicle. The assignment uses aggregation so historical expense information can remain meaningful if a vehicle profile is archived.
- `Vehicle` to `MaintenanceItem`: one vehicle can have zero or many maintenance items. The assignment models the maintenance configuration as composition.
- `Trip` to `LocationSample`: one trip contains one or more location samples; the assignment models samples as composition.
- `MaintenanceItem` to `ServiceRecord`: one maintenance item can have zero or many service records. Service history is retained separately from the current reminder configuration.
- `Vehicle` to `Reminder` and `DiagnosticSession`: each is linked to one vehicle, and a vehicle may have zero or many of each.
- `GeneralExpense` to `ReceiptData`: a general expense may have zero or one associated receipt data record.
- `Expense` is abstract and defines shared expense information plus an abstract category operation. `FuelRecord`, `ServiceRecord`, and `GeneralExpense` inherit from it in the submitted class model.

The class diagram must show multiplicities, visibility, attribute types, operation parameters, and return types. The accompanying explanation must cover why `Expense` is abstract, why the subclasses inherit from it, where composition and aggregation are used, and how the separation of UI, controls, entities, and data access supports low coupling and high cohesion.

### 26.6 Required use cases and external actors

The SCD use case diagram identifies the **Driver** as the primary actor. Supporting external actors are **Android OS**, **Google Maps / Places**, **ML Kit OCR**, and the **AI Provider**.

The seven use cases are:

1. `UC-01 Register and Manage Vehicle`
2. `UC-02 Track Trip Automatically`
3. `UC-03 Detect Station and Record Refuelling`
4. `UC-04 Manage Maintenance and Alerts`
5. `UC-05 Scan Receipt and Record Expense`
6. `UC-06 Request AI Vehicle Guidance`
7. `UC-07 View Dashboard and Analytics`

Use these same use-case names/IDs when naming SSDs, detailed sequence diagrams, activity diagrams, tests, and development tasks. This keeps the assignment diagrams traceable to the implementation.

### 26.7 System Sequence Diagram requirements

Create one SSD for each of the seven use cases. Each SSD must:

- Treat PitStop Pro as a single system black box.
- Show the actor's input events and relevant parameters.
- Show the system's return messages and results.
- Keep the sequence at system boundary level; internal classes and object collaboration belong in the detailed sequence diagrams.

### 26.8 Detailed sequence diagram requirements

Create one detailed sequence diagram for each of the seven use cases. Every diagram must contain:

- At least **five lifelines**, representing the actor and relevant Boundary, Control, Entity, and supporting-service participants.
- At least **ten messages** that describe the interaction in a meaningful order.
- At least **two combined fragments**, selected from `alt`, `opt`, or `loop` as appropriate.
- Relevant success, validation-failure, cancellation, permission-denied, unavailable-service, or other alternate paths where they apply.

The diagrams should use the same class names and responsibilities as the class model. Do not add a participant to a sequence diagram whose responsibility does not exist in the class design or implementation plan.

### 26.9 Activity diagram requirements

Create one activity diagram for each of the seven use cases. Each diagram must:

- Use swimlanes to show which actor, Android app, controller, database, or external service is responsible for an action.
- Include decision nodes for user choices and validation conditions.
- Include fork/join nodes where activities genuinely proceed independently and later synchronize.
- Show alternate and exception paths, not only the ideal success path.
- Finish with clear outcomes, such as a saved record, cancelled operation, validation feedback, or unavailable-service message.

### 26.10 MaintenanceItem state transition diagram

The SCD assignment models `MaintenanceItem` with four states:

1. `Not Configured`
2. `On Track`
3. `Due Soon`
4. `Overdue`

The state diagram must label transitions using the form `event [guard] / action` where applicable. The source model includes these main behaviours:

- Creating/configuring an item with a valid interval moves it from Not Configured to On Track and calculates its due odometer.
- An odometer update with a positive remaining distance at or below the early-alert threshold moves it to Due Soon and triggers a notification.
- An odometer update when the remaining distance is zero or negative moves it to Overdue.
- Recording a valid service recalculates the due odometer and returns the item to On Track.

The application's maintenance calculation and reminder logic must implement the same state meanings so that the diagram is not merely decorative.

### 26.11 Mapping the SCD design into the Android codebase

Use the following mapping as the implementation guide. Package names can be adjusted, but responsibilities should remain recognizable.

| SCD responsibility | Suggested Android code location | Rule |
|---|---|---|
| Boundary classes | `ui` package (Activities, Fragments, adapters, form/dialog components) | Handle display and user input; delegate business operations. |
| Control classes | `controller` or `usecase` package | Coordinate workflows, validate inputs, invoke repositories/services. |
| Entity classes | `model` or `domain` package | Represent vehicle, trip, expense, fuel, maintenance, receipt, and diagnostic data. |
| Data access | `repository` and database/DAO classes | Own SQLite queries and persistence; do not put SQL in Activities. |
| Android integrations | `service` package | Encapsulate location, activity recognition, notifications, Maps/Places, and OCR. |
| AI integration | AI client/repository and optional FastAPI backend | Keep API credentials out of the Android application. |

Implementation rules:

- A button click in a Boundary class should call a Control class or use case, not contain the whole workflow itself.
- Controllers should coordinate repositories and Android/external services rather than directly manipulating view widgets.
- Entity classes should not depend on Activities or Android UI classes.
- Database operations should be isolated so the schema can be tested and changed without rewriting screens.
- Keep the `Expense` inheritance model consistent with the SCD class diagram, or document and agree any required adjustment before implementation.
- Keep all seven use cases recognizable in the code structure and test plan.
- Use RecyclerView for the record lists required by SCD-FR-19. The exact adapters and layouts can be implemented as part of the relevant screens.

### 26.12 SCD-to-implementation completion checklist

- [ ] Confirm the SCD class inventory and each class's attributes, types, visibility, operations, parameters, and return types.
- [ ] Finalize the two connected class-diagram views: domain entities, and Boundary/Control classes.
- [ ] Confirm class relationships, multiplicities, inheritance, composition, and aggregation before creating database tables.
- [ ] Implement the seven use cases with the same names and intended behaviour as the assignment.
- [ ] Complete and review all seven SSDs.
- [ ] Complete and review all seven detailed sequence diagrams against the Java classes.
- [ ] Complete and review all seven activity diagrams, including alternate and exception paths.
- [ ] Implement and test the four `MaintenanceItem` states and their transitions.
- [ ] Trace SCD-FR-01 through SCD-FR-19 to at least one implementation component and test.
- [ ] Review SCD-NFR-01 through SCD-NFR-08 during UI, data, permission, and AI implementation.
- [ ] Ensure the diagrams and code still describe the same system before the final SCD submission/demo.

---

## Final implementation reminder

Build the data and business rules before relying on dashboard sample values. Every number displayed in the dashboard, fuel history, maintenance overview, and expense analytics should come from a saved record or a clearly labelled estimate. Keep the core application useful even when location, Maps/Places, AI, or OCR services are unavailable.
