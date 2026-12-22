# Assignment 3 Design Deliverable — Index

**Project:** PitStop Pro  
**Course:** SE321 Software Construction & Development  
**Official team names:** Muhammad Saim Ali, Yumna Sajal, Wasif John (roll number pending official record)

The separately supplied 37-page `Assignment_3_PitStopPro_Solved.docx` (and its PDF rendering) contains the Assignment 3 UML design material. It is supplied as a submission handoff file and is not claimed as a committed binary in this documentation-only PR.

## Diagram inventory

| Document pages | Deliverable | Count |
|---|---|---:|
| 12–13 | Class model: Entity relationships and connected Boundary/Control view | 2 views |
| 15 | PitStop Pro use-case diagram | 1 |
| 16–22 | System Sequence Diagrams (UC-01 to UC-07) | 7 |
| 23–29 | Detailed sequence diagrams (UC-01 to UC-07) | 7 |
| 30–36 | Activity diagrams (UC-01 to UC-07) | 7 |
| 37 | MaintenanceItem state-transition diagram | 1 |

## Visual clean-up performed

The seven activity diagrams were redrawn with consistent swimlanes (Driver, Android App, Control/Services, Room/External), legible action boxes, decision diamonds, success/failure paths and flow connectors. The dashboard activity includes explicit fork/join bars to show parallel reads and aggregation. The DOCX was re-rendered after image replacement; all 37 pages were present in the output and the revised activity pages were visually reviewed.

## Viva checks before printing

- Confirm every detailed sequence diagram individually shows at least five lifelines, ten meaningful messages and two combined fragments as required by the Assignment 3 specification.
- Confirm actor names, class names and operation names align with the codebase.
- Confirm any missing external-actor wording (for example, station/map provider names) is explained as a platform-specific implementation adaptation.
- Keep the Android app and repository open for the live demonstration; do not present unimplemented behavior as complete.
