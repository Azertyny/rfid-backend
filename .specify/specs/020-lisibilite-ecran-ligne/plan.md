# Implementation Plan: Lisibilité de l'écran de ligne quand les caisses s'enchaînent

**Branch**: `020-lisibilite-ecran-ligne` | **Date**: 2026-12-07 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `.specify/specs/020-lisibilite-ecran-ligne/spec.md`

**Note**: This template is filled in by the `/speckit-plan` command; its definition describes the execution workflow.

## Summary

The line screen (`front/reader.html`) shows 3 large cards instead of 5 identical ones, in the order the crates pass,
and stays still under the operator's finger:

1. **3 cards, order made obvious** (US1, FR-001–FR-003b): keep the first 3 of the 10 records the API already returns
   (R1, R2); slot 0 (newest, against SCAN) slightly smaller than slot 1, the largest (clarification
   2026-12-08), slot 2 smallest and dimmed, each with a rank label
   « Dernière » / « Avant-dernière » / « Précédente »; colour by status only (R7). Every card shows its status label
   (R8).
2. **Stable, safe tap** (US2, FR-004–FR-006, FR-008): keyed rendering by record id instead of rebuilding the track
   every change (R3); a tap acts on the record held by the touched element, even if the card slides during the tap,
   and the screen never pauses (R4); a toggle in flight is not overwritten by an older poll (R5); cards slide between
   fixed slots with CSS transforms, the new
   one pulses 2 s in white (R6).
3. **Readable at 2 m** (US3, FR-007): bigger cards, status label and colour on every card (R7).

No API, entity, security or Java change.

## Technical Context

**Language/Version**: front: plain JavaScript in static HTML, no build. Backend (Java 21) unchanged.

**Primary Dependencies**: `front/auth.js` (`apiFetch`, kiosk mode), `front/config.js` (`POLLING_INTERVAL` 500 ms).
No new dependency.

**Storage**: N/A (see [data-model.md](data-model.md)).

**Testing**: manual, [quickstart.md](quickstart.md) — no front test tooling in the repository; `mvn clean test` must
stay green (R9).

**Target Platform**: browser of the line touch screens (kiosk) and office browsers (pages served by `rfid-web`).

**Project Type**: web service (Spring Boot REST API) + static front (`/front`); only the front changes.

**Performance Goals**: card visible ~1 s after the scan (FR-010) with the 500 ms poll; ~300 ms transitions on
transforms only (no layout reflow), smooth on the kiosk hardware.

**Constraints**: colour = status only (FR-003b); rights unchanged (FR-009); no pause during or after a tap, no extra
delay (FR-005, FR-010); same API calls and rate.

**Scale/Scope**: one file (`front/reader.html`): CSS for slots/labels/pulse, `renderBoxes` rewritten as a keyed
update, tap handling; ~120 lines changed.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

`.specify/memory/constitution.md` is still the unfilled template: no ratified principle to check. Project rules from
`CLAUDE.md` checked instead:

- **API-first** (`api.yaml` before code): no endpoint change (R1). ✅
- **Security matrix** (specs 008, 015, 019): no route or role change; anomaly lift still Administrateur only, enforced
  by the API (FR-009). ✅
- **Front without build step**: plain JS + CSS, no framework (R3). ✅
- **Tests on the `test` profile**: no Java change; existing suite rerun. ✅

Post-design re-check (after Phase 1): unchanged, pass.

## Project Structure

### Documentation (this feature)

```text
.specify/specs/020-lisibilite-ecran-ligne/
├── plan.md              # This file
├── research.md          # Phase 0: R1–R9
├── data-model.md        # Phase 1: no change, fields used, client-side card state
├── quickstart.md        # Phase 1: manual validation with scan bursts
├── contracts/
│   └── ui-line-screen.md    # Phase 1: layout and behaviour of the line screen
├── checklists/
│   └── requirements.md
└── tasks.md             # Phase 2 (/speckit-tasks, not created here)
```

### Source Code (repository root)

```text
front/
└── reader.html          # CSS: 3 slots, scale/brightness, rank label, status label, pulse, transitions
                         # JS: keyed renderBoxes (create/update/move/remove by record id), tap bound to the
                         #     element (pointerdown/up, pointer capture), no hold, in-flight toggle guard,
                         #     drop unused tagUid/picker display code
```

**Structure Decision**: front-only change in the existing static page; no new file.

## Complexity Tracking

None: no constitution or project-rule violation.
