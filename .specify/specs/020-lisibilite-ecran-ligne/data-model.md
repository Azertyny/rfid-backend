# Data Model: Lisibilité de l'écran de ligne

No entity, column, API field or migration change (research R1).

## Data used (from `GET /api/records/readers/{uid}`, `RecordSummary`)

| Field          | Used for                                                              |
|----------------|-----------------------------------------------------------------------|
| `id`           | Key of the card element; the record a tap changes (R3, R4)            |
| `creationDate` | Order of passage (API order) and displayed time `HH:MM:SS` (R2)       |
| `status`       | Card colour, icon and status label (spec 015)                         |
| `isCompliant`  | Value sent by the toggle                                              |
| `activityName` | Activity line on the card                                             |
| `tagUid`, `pickerId` | No longer displayed (spec Assumptions)                          |

Only the first 3 records of the list are shown; slot = index in the list (0 = newest).

## Client-side state of the screen (in `reader.html`, not stored)

- **Card** — one per displayed record id: its slot (0–2), the fields last rendered (to update in place, FR-008),
  `new until` (end of the 2 s pulse), `leaving` (fading out, ignores taps).
- **Toggles in flight** — ids of records whose PATCH has not answered yet; polls do not overwrite those cards'
  content (R5). There is no hold state: the screen never pauses (spec Clarifications).

### Card life cycle

```text
(new id in top 3) ──► entering (slot 0, pulse 2 s) ──► shown (slot 0→1→2 as newer records arrive)
                                                          │
                       status/activity changed ──► updated in place (same slot)
                                                          │
                                   (id leaves top 3) ──► leaving (fade out, no tap) ──► removed
```
