# Tasks: Lisibilité de l'écran de ligne quand les caisses s'enchaînent

**Input**: Design documents from `.specify/specs/020-lisibilite-ecran-ligne/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md), [data-model.md](data-model.md),
[contracts/ui-line-screen.md](contracts/ui-line-screen.md), [quickstart.md](quickstart.md)

**Tests**: no automated test task — no front test tooling in the repository and no Java change (research R9).
Validation is manual, per [quickstart.md](quickstart.md).

**Organization**: one phase per user story. Every task edits the single file `front/reader.html`, so tasks run in
sequence (no [P] inside the file); the stories still deliver separately on top of the keyed rendering of Phase 2.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an incomplete task)
- **[Story]**: user story of the task (US1, US2, US3)

## Phase 1: Setup

- [X] T001 Create and switch to branch `020-lisibilite-ecran-ligne` from `dev` (`git switch -c 020-lisibilite-ecran-ligne dev`), carrying the uncommitted `.specify/specs/020-lisibilite-ecran-ligne/` folder and `.specify/feature.json`; if `dev` does not yet contain spec 019, branch from `019-role-chef-equipe` instead and say so in the PR.

## Phase 2: Foundational (blocks every story)

**Purpose**: replace the rebuild-everything rendering with one DOM element per record id (research R3). Every story
needs it: US1 places these elements in slots, US2 animates them and binds taps to them, US3 sizes them.

- [X] T002 In `front/reader.html`, replace `currentRecordsHash` and the body of `renderBoxes(records)` with a keyed
  update: keep a `Map` `cards` from record id to `{ el, record, slot }`; take `records.slice(0, 3)` (FR-001); for each
  record create the element if its id is new, otherwise update its content only if a displayed field changed
  (`status`, `isCompliant`, `activityName` — FR-008); remove the elements whose id is no longer in the 3. Build the
  card content in a helper `fillCard(el, record)` (status icon, time `HH:MM:SS`, activity or « Sans activité », lift
  buttons for an Administrateur on DOUBLON_PERDU / CHEAT as today) and set `el.dataset.recordId = record.id`. Drop the
  unused `title` / `subtitle` (tag uid, picker) variables (research R8). Keep `STATUSES`, `escapeHtml`, the anomaly
  rule and the lift buttons' behaviour unchanged.
- [X] T003 In `front/reader.html`, make the toggle use the record held by the card: `toggleCompliance(el)` reads
  `cards.get(el.dataset.recordId).record` (never a list index or a closure over an old record) and calls
  `setCompliance(record, !record.isCompliant)`; keep the optimistic UI and, on error, the status-line message and the
  refresh from `setCompliance` (replace the `currentRecordsHash = ""` reset by forcing the next `renderBoxes` to
  refill the cards). Keep a `Set` `togglesInFlight` of record ids: add the id before the PATCH, remove it when the
  PATCH answers (success or error) just before the forced refresh; `renderBoxes` does not update the content of a card
  whose id is in it (the card still moves), so a poll that predates the change cannot flip the optimistic status back
  (research R5, FR-005).

**Checkpoint**: the screen shows the 3 newest records; a status change made elsewhere updates its card without
rebuilding the others (quickstart scenario 7).

---

## Phase 3: User Story 1 - Rattacher chaque caisse à sa carte par l'ordre de passage (Priority: P1) 🎯 MVP

**Goal**: 3 cards in order of passage, the newest against SCAN and clearly first, rank labels, colour by status only
(FR-001, FR-002, FR-003, FR-003a, FR-003b).

**Independent Test**: burst 4 tags → 3 cards, « Dernière » / « Avant-dernière » / « Précédente » from SCAN outwards,
decreasing size and brightness, same colour for same status; 3 scans in the same second → 3 cards in send order
(quickstart scenarios 1, 2, 3, 9).

- [X] T004 [US1] In the `<style>` of `front/reader.html`, turn `#track-area` into a positioned area holding up to 3
  absolutely positioned `.box-container` cards placed by slot class `.slot-0`, `.slot-1`, `.slot-2` (contract
  "Cards"): slot 0 next to the SCAN zone with `transform: scale(~0.85)`, slot 1 to its right at full size (~38 % of
  the belt width, most of its height, the largest card since the 2026-12-08 clarification), slot 2 with
  `scale(~0.65)` and `filter: brightness(0.7)` (research R7);
  remove the fixed `280px` width / `60vh` height rules. Do not use `opacity` for dimming and do not add any colour per
  slot (FR-003b).
- [X] T005 [US1] In `renderBoxes` of `front/reader.html`, set each card's slot from its index in `records.slice(0, 3)`
  (0 = newest, API order `creationDate` desc — research R2) by switching its `slot-N` class; draw no card for missing
  records (fewer than 3, edge case).
- [X] T006 [US1] In `fillCard` of `front/reader.html`, add a rank label at the top of the card from a constant
  `RANK_LABELS = ['Dernière', 'Avant-dernière', 'Précédente']` (FR-003a), updated when the card changes slot; style
  `.rank-label` uppercase, white on dark / black on yellow-blue-red backgrounds per status as `.status-label` does
  today, ≥ 2rem before scaling (full size in slot 1).
- [X] T007 [US1] In `fillCard` of `front/reader.html`, show the status label (`STATUSES[...].label`) on every card,
  not only on anomalies (research R8), keeping the per-status colours of spec 015 (`.defect`, `.doublon`, `.cheat`).

**Checkpoint**: quickstart scenarios 1, 2, 3, 9 pass. Cards still jump without animation (US2).

---

## Phase 4: User Story 2 - Un écran stable qui ne bouge pas sous le doigt (Priority: P1)

**Goal**: a tap always acts on the touched card's record, with no pause of the screen; cards slide and the
new one pulses (FR-004, FR-005, FR-006, FR-008, FR-010).

**Independent Test**: one read every 0.5 s for 10 s while tapping a designated card → only that record changes; it
keeps sliding with its new status, the screen never pauses (quickstart scenarios 4, 5, 6, 10).

- [X] T008 [US2] In `front/reader.html`, replace the card `click` listener by `pointerdown` / `pointerup` handling
  (research R4), attached once when the card element is created: on `pointerdown` ignore the press if
  `event.target.closest('.lift-actions')` (the Administrateur's lift buttons keep their own `click` handler), else
  call `el.setPointerCapture(event.pointerId)` and remember the start `clientX/clientY`; on `pointerup` on that card
  act only if the finger moved less than 20 px from the start and the card is not `.leaving`, and decide **then** from
  `cards.get(id).record.status`: CONFORME / NON_CONFORME → `toggleCompliance(el)`, DOUBLON_PERDU / CHEAT → nothing (a
  card can turn Cheat in place, or be lifted back, after it was created — FR-009). `pointercancel` does nothing.
  Nothing in the tap handling delays or blocks `renderBoxes`: no hold (spec Clarifications, FR-005). Set the card's
  `cursor` / `.anomaly` class from its current status in `fillCard`.
- [X] T009 [US2] In `front/reader.html`, check that no code path pauses the screen around a tap (FR-005, FR-010):
  `renderBoxes` runs on every poll whatever the pointer state, a card that slides during a tap still receives its
  `pointerup` (pointer capture from T008), and the only per-card exception is the content freeze of `togglesInFlight`
  (T003); remove any leftover `heldUntil` / `pendingRecords` / `#pending-hint` code if present.
- [X] T010 [US2] In the `<style>` of `front/reader.html`, animate slot changes: `transition: transform 300ms ease,
  filter 300ms ease` on `.box-container`; a `.entering` state that starts from the SCAN side (translated left, scaled
  down, transparent) and is removed on the next frame; a `.leaving` state (fade out, `pointer-events: none`) after
  which `renderBoxes` removes the element on `transitionend` (with a timeout fallback) (research R6). Wire these
  classes in `renderBoxes`.
- [X] T011 [US2] In `front/reader.html`, add the "new" signal: a `.is-new` class on a card created by `renderBoxes`
  (not on the first render after page load), with a 2 s CSS `@keyframes` pulse of a white `outline` / `box-shadow`,
  removed after 2 s; never change the background colour (FR-003b, FR-006).

**Checkpoint**: quickstart scenarios 4, 5, 6, 10 pass; scenario 1 now slides instead of jumping.

---

## Phase 5: User Story 3 - Des cartes lisibles de loin (Priority: P2)

**Goal**: every card's status and rank readable at 2 m on the line's kiosk screen, all 3 cards without scrolling
(FR-007, SC-003).

**Independent Test**: show the 4 statuses on the kiosk screen and read them from 2 m (quickstart scenario 8).

- [X] T012 [US3] In the `<style>` of `front/reader.html`, size card content for distance: status icon and status
  label ≥ 3rem before scaling (they scale down with the slot), time ≥ 2rem, activity ≥ 1.4rem; check that the 3 slots fit
  without scrolling at the kiosk resolution and at 1366×768 (no horizontal overflow of `#track-area`, header and
  activity banner unchanged).
- [X] T013 [US3] In `front/reader.html`, check the contrast of the rank label, status label and time on each status
  background (black/white border, yellow, blue, red) once dimmed in slots 1 and 2; adjust only text colours / weight,
  not the status background colours of spec 015.

**Checkpoint**: quickstart scenario 8 passes.

---

## Phase 6: Polish & Cross-Cutting Concerns

- [ ] T014 Run every scenario of `.specify/specs/020-lisibilite-ecran-ligne/quickstart.md` in the kiosk (token link)
  and as a logged-in Opérateur and Administrateur (lift buttons still work, kiosk taps on Doublon / Cheat do nothing —
  FR-009); fix what fails in `front/reader.html`.
- [X] T015 Run `mvn clean test` from the repository root; it must stay green (no Java change).
- [X] T016 [P] In `CLAUDE.md`, in the "Line kiosk" bullet, add one sentence: the line screen shows the 3 latest
  records in order of passage, colour by status only, and a tap acts on the touched card without pausing the screen (spec 020).
- [ ] T017 [P] Set **Status** of `.specify/specs/020-lisibilite-ecran-ligne/spec.md` to "Delivered (date) — see
  [plan.md](plan.md) and [tasks.md](tasks.md)" once T014 passes.

---

## Dependencies & Execution Order

- **Setup (T001)** → **Foundational (T002, T003)** → stories.
- **US1 (T004–T007)** needs Phase 2. **US2 (T008–T011)** needs Phase 2 and the slot classes of T004/T005 (it
  animates slot changes). **US3 (T012–T013)** needs T004–T007 (sizes and labels to tune).
- **Polish**: T014 after all stories; T015, T016, T017 independent of each other.
- Within `front/reader.html`, tasks run in ID order (same file).

### Parallel opportunities

- T016 (`CLAUDE.md`) and T017 (`spec.md`) in parallel with each other and with T015.
- No two `front/reader.html` tasks in parallel.

```text
# After T014:
T015  mvn clean test
T016  CLAUDE.md note          [P]
T017  spec.md status          [P]
```

## Implementation Strategy

### MVP (US1)

T001 → T002 → T003 → T004–T007, then quickstart scenarios 1, 2, 3, 9: 3 bigger cards, clear order, status label —
already a large readability gain, deployable alone (cards still jump on update).

### Incremental delivery

1. MVP above.
2. US2 (T008–T011): the safety part (tap on the right record, smooth movement) — ship it before relying on the
   screen during peak bursts.
3. US3 (T012–T013): fine-tuning for distance on the real kiosk.
4. Polish (T014–T017), PR to `dev`.

## Phase 7: Convergence

- [X] T018 In `fetchRecords` / `renderBoxes` of `front/reader.html`, ignore a records response whose `requestedAt` is older than the last response already applied (keep a `lastAppliedRequestedAt`), so that overlapping 500 ms polls (and the extra refresh after a PATCH) answering out of order never slide cards back or make a card that left re-enter with a pulse, per FR-002, FR-006 (partial)
