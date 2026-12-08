# UI contract: écran de ligne (`front/reader.html`, main interface)

Applies to the kiosk (reader token) and to a logged-in user who picked a line. Header, activity banner, activity
chooser and line chooser are unchanged.

## Layout

```text
┌──────────────────────────────────────────────────────────────────────────────┐
│ Ligne L1            Activité : Fraise  [Changer]                  10:42:07   │
├──────┬─────────────────────────┬───────────────────────────────┬─────────────────┤
│      │ DERNIÈRE                │ AVANT-DERNIÈRE                │ PRÉCÉDENTE      │
│  S   │                         │                               │                 │
│  C   │      ✅  CONFORME        │       ⚠️ NON CONFORME          │  ✅ CONFORME    │
│  A   │        10:42:05         │          10:42:05             │   10:41:58      │
│  N   │         Fraise          │           Fraise              │    Fraise       │
│      │ (~85 %, bright, pulse)  │       (100 %, bright)         │ (~65 %, ~70 %)  │
└──────┴─────────────────────────┴───────────────────────────────┴─────────────────┘
```

## Cards

| Slot | Record (API order) | Rank label         | Scale | Brightness |
|------|--------------------|--------------------|-------|------------|
| 0    | newest             | « Dernière »       | ~85 % | 100 %      |
| 1    | 2nd                | « Avant-dernière » | 100 % | 100 %      |
| 2    | 3rd                | « Précédente »     | ~65 % | ~70 %      |

- The « Avant-dernière » card is the largest (clarification 2026-12-08, FR-003); the three cards fit side by side
  on the track without overlapping.
- Fewer than 3 records: only those slots are drawn, no empty card.
- Content: rank label, status icon + status label (every status), time `HH:MM:SS`, activity or « Sans activité »;
  on Doublon / perdu or Cheat for an Administrateur session, the « Conforme » / « Non conforme » lift buttons.
- Colour: by status only (spec 015: Conforme white border on black, Non conforme yellow, Doublon / perdu blue,
  Cheat red). Dimming must not change the hue. The "new" pulse is a white outline, not a background colour.

## Behaviour

| Event                                     | Screen                                                                    |
|-------------------------------------------|---------------------------------------------------------------------------|
| New record                                | Enters slot 0 from the SCAN side, others move one slot (~300 ms), the one in slot 2 fades out; new card pulses 2 s |
| Status/activity of a shown record changes | Card updated in place, no move                                            |
| Tap on a card (finger moved < ~20 px)     | Toggles **that** record (Conforme ⇄ Non conforme), decided from its status at release, even if the card slid during the tap; the screen never pauses |
| Touch cancelled (pointercancel) / swipe   | No toggle                                                                 |
| Card leaving                              | No toggle                                                                 |
| Tap on Doublon / perdu or Cheat           | Nothing for kiosk, Opérateur, Chef d'équipe; Administrateur uses the lift buttons |
| After a tap                               | No pause: new records keep coming and cards keep sliding; the touched card shows its new status at once, never overwritten by an older poll while the change is being saved |
| Toggle refused (403/error)                | Status line error as today; card returns to the server's status           |
| Link lost / back                          | As today; on return, the 3 latest records in order                        |

## Unchanged

API calls and their rate (`GET /records/readers/{uid}` every `CONFIG.POLLING_INTERVAL`), `PATCH
/records/{id}/conformity`, rights (spec 008, 015, 019).
