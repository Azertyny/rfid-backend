# Research: Lisibilité de l'écran de ligne quand les caisses s'enchaînent

Spec: [spec.md](spec.md). Current screen: `front/reader.html` (`renderBoxes`, `toggleCompliance`, `setCompliance`).

## R1 — Front-only change, API untouched

- **Decision**: keep `GET /api/records/readers/{uid}` as is (last 10 records, newest first,
  `RecordRepository.findTop10ByReader_NameOrderByCreationDateDesc`) and keep the first 3 on the client.
- **Rationale**: FR-001 needs 3 records, the API already sends 10. Nothing new is shown (spec Assumptions: no uid,
  packet or picker on the card), so no field is added. The 7 extra records also let the screen fill back up when a
  card is lifted elsewhere. No `api.yaml`, security matrix or Java change.
- **Alternatives considered**: a `limit` query parameter (saves ~7 small objects per 500 ms poll; not worth an API
  change, regenerated delegates and tests).

## R2 — Order of passage

- **Decision**: the API order (`creationDate` desc) is the order of passage; slot 0 = newest, against the SCAN zone.
- **Rationale**: `creationDate` is set at scan time with sub-second precision (microseconds stored on H2 and
  PostgreSQL), so two crates read "in the same second" still have distinct, ordered dates. A Cheat keeps one record
  (spec 015), so it takes one slot. The displayed time stays to the second; the rank label (R7) carries the order.
- **Alternatives considered**: sorting on the client by id or arrival time in the poll (wrong when two records arrive
  in the same poll).

## R3 — Keyed rendering instead of rebuilding the track

- **Decision**: replace `area.innerHTML = ''` + rebuild with a keyed update: one DOM element per record id, kept
  while the record is among the 3 shown. On each poll, per record: create (new id), update content in place
  (status, activity changed — FR-008), move to its new slot, or remove (left the top 3). The change check moves from
  one JSON hash of the whole list to a per-record comparison of the displayed fields.
- **Rationale**: today every change rebuilds all cards, which is what makes them "jump" and lets a card be replaced
  between the finger going down and up. A kept element is what a tap is bound to (R4), what can be moved smoothly
  (R6) and what can be updated without reordering (FR-008).
- **Alternatives considered**: keep the rebuild and only add CSS (cannot animate elements that are destroyed);
  a front framework (the front has no build step, CLAUDE.md).

## R4 — A tap acts on the touched card, with no hold (FR-004, FR-005)

- **Decision**: each card element holds its record id. On `pointerdown` the card calls `setPointerCapture` so the
  release is delivered to that same card even if it slides away under the finger (implicit for touch, explicit for a
  mouse). The toggle happens at `pointerup` on that card if the finger moved less than ~20 px on screen (a tap, not a
  swipe) and the card is not `.leaving`. What it does is decided at `pointerup` from the card's **current** record
  status, not when the card was created: cards are kept, and a Conforme card can turn Cheat in place (second tag of
  the crate) or an anomaly can be lifted. A press starting on the Administrateur's lift buttons is not a card tap
  (`stopPropagation` on `click` would not stop the card's `pointerup`). `pointercancel` does nothing. Rendering never
  waits for the finger: cards keep moving during and after a tap (spec Clarifications, FR-005). The PATCH carries the
  id held by the element, never a list index.
- **Rationale**: with the track rebuilt every 500 ms, a `click` could fire on an element that now shows another
  record. Binding to the element id and capturing the pointer make "a tap on card X changes record X or nothing" true
  by construction, without freezing the screen (edge case "carte qui glisse ou sort de l'écran").
- **Alternatives considered**: holding the screen while the finger is down, or for 3 s after a tap (rejected by the
  user, spec Clarifications: no pause); a confirmation step (slows every correction).

## R5 — In-flight toggle (FR-005)

- **Decision**: while a PATCH for a card is pending, polls do not update that card's content (they may predate the
  change); the forced refresh after the PATCH answer applies the server's status. The card still moves with the
  others.
- **Rationale**: FR-005 wants the new status shown at once and never replaced, even briefly, by the old one; with a
  500 ms poll, a response fetched just before the PATCH would otherwise flip the card back for one poll.
- **Alternatives considered**: no optimistic UI (the status would show only after the PATCH and next poll, up to ~1 s
  late).

## R6 — Smooth movement and "new" signal (FR-006)

- **Decision**: three fixed slots; each card is positioned by slot through CSS `transform` with a transition of
  ~300 ms (move + scale). A new card enters from the SCAN zone side (slide + fade in); a card leaving slot 2 fades
  out and is removed when its transition ends. A new card gets a neutral white outline pulse for 2 s (CSS
  animation), never a background colour (FR-003b).
- **Rationale**: transforms animate cheaply on the kiosk's browser; 300 ms is short enough to keep the ~1 s latency
  (FR-010) at a 500 ms poll and long enough for the eye to follow. With 3 slots there is no layout reflow, only
  transforms.
- **Alternatives considered**: FLIP on a flex row (more code for the same result with fixed slots); no animation and
  only the pulse (the jump is what the spec removes).

## R7 — Size, brightness and rank label (FR-003, FR-003a, FR-003b, FR-007)

- **Decision**:

  | Slot | Rank label        | Scale | Brightness |
  |------|-------------------|-------|------------|
  | 0    | « Dernière »      | ~85 % | 100 %      |
  | 1    | « Avant-dernière »| 100 % | 100 %      |
  | 2    | « Précédente »    | ~65 % | ~70 %      |

  Since the 2026-12-08 clarification, slot 1 (« Avant-dernière ») is the largest card: about 38 % of the belt width
  and most of its height; slot 0 stays against the SCAN zone, a little smaller, and carries the 2 s "new" pulse;
  slot 2 is the smallest and the only dimmed one. The label sits at the top of each card in large type (≥ 2 rem
  before scaling). The status label (« Conforme », « Non conforme », « Doublon / perdu », « Cheat ») is now
  shown on every card, not only on anomalies, in large type, with the icon. Background and border colours stay those
  of spec 015 per status; dimming uses `filter: brightness()` so the hue is kept.
- **Rationale**: the spec forbids colour per crate or rank; size, place, brightness and words carry the order. At
  2 m, the colour alone is not enough for the operator who does not know the code by heart (FR-007: colour **and**
  label).
- **Alternatives considered**: numbers 1 · 2 · 3 (allowed by FR-003a; words are clearer for new operators, kept as
  the default, numbers a one-line change); opacity (lets the black belt show through, greying the status colour).

## R8 — Card content

- **Decision**: keep on each card: rank label, status icon + label, time (`HH:MM:SS`), activity (or « Sans
  activité »), and the Administrateur's lift buttons on an anomaly (spec 015). Drop the unused `title`/`subtitle`
  (tag uid, picker) variables from the code.
- **Rationale**: spec Assumptions; nothing on the crate matches a uid or picker.

## R9 — Testing

- **Decision**: manual validation ([quickstart.md](quickstart.md)) with bursts generated by a shell loop on
  `POST /api/tags/scan` with a production reader's token; `mvn clean test` must stay green (no Java change).
- **Rationale**: the repository has no front test tooling (same as specs 013, 016, 017). SC-001 and SC-004 need a
  person in front of the line screen anyway.
