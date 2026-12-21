# PitStop Pro — User Guide

> **One-page quick reference for vehicle owners** (Android 8.0+ / API 26+). No account is required; all records are stored locally on your device.

---

## 1. First-Time Setup & Navigation

1. Launch the app and complete **Vehicle Setup** (`make`, `model`, `year`, `fuel type`, optional registration/engine details, and **starting odometer**).
2. Navigate using the five bottom tabs:
   - **Home** — Active vehicle summary, KPIs, recent activity, and next maintenance item.
   - **Garage** — Vehicle list, active selection, profiles, and archive access.
   - **Trips** — Live GPS tracking, pending confirmations, and trip history.
   - **Records** — Sub-tabs for **Fuel**, **Maintenance**, and **Expenses**.
   - **AI** — Optional vehicle-care assistant.
3. Open **Settings** from the header for tracking permissions, alerts, backups, CSV exports, and data controls.

---

## 2. Garage & Vehicle Profiles

- Tap a vehicle in **Garage** to make it the **active vehicle** — Home, Trips, Records, and AI update immediately to that vehicle's data.
- Open a **Vehicle Profile** to edit details, update the vehicle photo, or record a **manual odometer correction** (saved with an audit entry).
- Open **Settings → Archived Vehicles** to **restore** an archived car or **permanently delete** it and its dependent records/photos.

---

## 3. Dashboard & Trip Tracking

- **Home** summarizes your estimated odometer, tracked distance, fuel economy (when available), spending, next service alert, and recent activity.
- **Automatic tracking:** Enable automatic trip tracking in **Settings**. When driving is detected, confirm the notification prompt (or choose the right vehicle when multiple vehicles exist) to record the trip.
- **Manual fallback:** Start/stop tracking directly in **Trips**, or add a manual trip if GPS was unavailable.
- **Trip History & Details:** Filter by period (`Today`, `Last 3 Days`, `This Week`/`Last 7 Days`, `This Month`, `Last 30/90 Days`, or custom range) and open **Trip Details** to view the **MapLibre** route map.
- *Important:* **GPS trip distance is a phone-based estimate, not an ECU or instrument-cluster odometer reading.** Use manual odometer correction whenever needed.

---

## 4. Fuel Logging & Fuel Economy

- After stopping near a petrol station, a prompt offers **Yes, refuelled**, **No**, or **Later**. Only **Yes** opens **Add Fuel Entry** — notifications never create financial records automatically.
- Verify the **amount paid**, **price per litre** (suggested from the cached/live Pakistan fuel price when available, always editable), **odometer**, and **full-tank** toggle. Saving creates **one** fuel record and **one** linked expense (no double counting).
- Deleting a fuel record removes its paired expense and recalculates the vehicle odometer and economy cycles.
- *Important:* **Fuel economy (km/L) requires valid full-tank-to-full-tank records.** Partial fills accumulate until the next confirmed full refill; without a baseline, economy remains pending rather than showing a guess.

---

## 5. Maintenance Schedules & Reminders

- Open **Records → Maintenance** to add service items with a **kilometre interval**, **calendar-day interval**, or both, plus early-alert thresholds.
- Items are grouped by status: **Overdue**, **Due Soon**, and **On Track** (`Not Configured` when no interval is set).
- Tap an item to inspect history, **log a completed service** (refreshing the next due reading/date and optionally saving a linked expense), or snooze/dismiss reminders in **Notifications**.

---

## 6. Expenses & Receipt Scanning

- Open **Records → Expenses** to view categorized totals, search/filter entries, inspect the monthly spending bar chart, or add a general expense.
- Open **Receipt Scanner** to capture or pick a receipt image. On-device **ML Kit OCR** extracts candidate amount, date, merchant, litres, and price text as a **DRAFT**.
- *Important:* **Always review, edit, and confirm extracted OCR fields before saving** — unconfirmed drafts are never counted in spending totals.

---

## 7. AI Care Assistant

- Open **AI** to ask vehicle-specific care questions using your active vehicle's profile, odometer, fuel, and maintenance context (no precise GPS coordinates or personal data are sent).
- Responses provide **informational guidance and safety warnings only** — never a certified mechanical diagnosis. For urgent or dangerous symptoms, stop driving safely and consult a qualified mechanic.
- *Offline/backend note:* AI depends on a **separate external FastAPI backend**. If it is offline or unconfigured, PitStop Pro shows an unavailable message while all local features keep working.

---

## 8. Backup, Export & Settings

| Action in **Settings** | Purpose |
|---|---|
| **Export Local Backup (ZIP)** | Lossless archive of all 12 database tables, settings, vehicle photos, and receipt images. |
| **Import Local Backup (ZIP)** | Validates and restores a ZIP backup atomically with pre-restore rollback safety. |
| **Export Fuel Records (CSV)** | Spreadsheet-ready fuel ledger for the active vehicle (**export-only**). |
| **Export Expenses Ledger (CSV)** | Spreadsheet-ready expense ledger for the active vehicle (**export-only**). |
| **Clear App Data** | Permanently wipes local records after stopping active tracking and notifications. |

*Note:* Use **ZIP backup** for full backup and restore; CSV files do not include internal relational IDs or photo attachments.

---

## 9. Permissions & Quick Troubleshooting

- **Location & Activity Recognition:** Required for automatic driving detection and route tracking. If denied, enter trips manually or re-grant under **Settings**.
- **Notifications:** Required for driving prompts, station prompts, and maintenance alerts. If disabled, check status inside the app instead.
- **Camera:** Required only to capture receipts; you can also import an existing image or enter details manually.
- **GPS drift / indoor gaps:** Move outdoors with a clear sky view, or correct the odometer manually from **Vehicle Profile**.
- **Offline maps / stations / prices:** Map tiles and Overpass station lookups require internet; cached stations, the local station dataset, cached fuel prices, and manual entry remain available offline.
