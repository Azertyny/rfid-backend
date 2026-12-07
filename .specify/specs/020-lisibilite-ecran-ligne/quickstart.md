# Quickstart: Lisibilité de l'écran de ligne

Manual validation (no front test tooling, research R9). Expected screen: see
[contracts/ui-line-screen.md](contracts/ui-line-screen.md).

## Prerequisites

```zsh
mvn clean test   # backend unchanged: must stay green
APP_BOOTSTRAP_ADMIN_USERNAME=admin APP_BOOTSTRAP_ADMIN_PASSWORD=change-me mvn spring-boot:run
```

As the Administrateur: on `readers.html` create a `PRODUCTION` reader `L1` and copy its token; on `pickers.html`
and `buckets.html` create pickers and packets and register enough reference tags
(`src/main/resources/tags/rfid_tag_list.csv`) for ~15 crates, one tag per packet (two in one packet for the Cheat
check). Open `reader.html` on `L1` (kiosk link or logged in), ideally on the line's touch screen.

Burst helper (one read every 0.5 s; pass the tags as arguments):

```zsh
burst() { for uid in "$@"; do
  curl -s -o /dev/null -X POST http://localhost:8080/api/tags/scan \
    -H "x-api-token: $TOKEN" -H 'Content-Type: application/json' \
    -d "{\"uid\":\"$uid\",\"isCompliant\":true}"; sleep 0.5; done; }
```

## Scenarios

1. **Three cards, order** (US1-1, US1-3, FR-001–FR-003a): `burst` 4 tags → 3 cards only, newest against SCAN,
   labels « Dernière » / « Avant-dernière » / « Précédente », decreasing size and brightness; the 1st tag left.
2. **Same second** (US1-1): send 3 scans without `sleep` → 3 distinct cards in send order.
3. **Same colour** (US1-4, FR-003b): 3 Conforme cards have the same colour; only place, size and label differ.
4. **Smooth + new** (US2-3, FR-006): during a burst, cards slide (no jump), the new card pulses ~2 s in white.
5. **Tap during burst** (US2-1, SC-002): `burst` 20 tags; tap the « Avant-dernière » card mid-burst → on
   `anomalies.html`/dashboard or by reloading, only that record changed; repeat ~10 times, never another record.
6. **No pause** (US2-2, FR-005): tap a card during a burst → the screen keeps updating, the touched card slides on
   with its new status, never showing the old one again; tap a card just as it slides → that card's record changes.
7. **In-place update** (FR-008): toggle a shown record from another session (Opérateur on another browser) → the card
   changes status without moving.
8. **Statuses readable** (US3, SC-003): produce Conforme, Non conforme, Doublon / perdu (rescan a counted tag after
   the re-read delay, lowered on `settings.html`) and Cheat (two tags of one packet without `sleep`) → each readable
   at 2 m, label on every card; kiosk taps on Doublon / Cheat do nothing; Administrateur sees the lift buttons.
9. **Fewer than 3** (edge case): fresh reader with 1 record → one card, no empty card.
10. **Latency** (FR-010): a single scan appears within ~1 s, also right after a tap.
11. **Link loss**: stop the backend mid-burst → « ERREUR LIAISON »; restart → the 3 latest records, in order.
