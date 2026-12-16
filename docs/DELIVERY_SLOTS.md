# Delivery slots — GDS-12, first increment

Work item: [#12](https://github.com/uzunbugra/grocery-delivery-site/issues/12). Requirements: UR-04, SR-06 and assumption A3 in the [SRS](SRS.md). Client input: interview of 2026-12-01, questions 9–11 ([STAKEHOLDERS.md](STAKEHOLDERS.md), section 7.3).

This increment lists the bookable delivery windows and lets the customer choose one. Choosing a slot reserves nothing. The place is taken only at placement (GDS-09, [#29](https://github.com/uzunbugra/grocery-delivery-site/pull/29)).

## Rules (A3)

| Rule | Value |
| --- | --- |
| Windows | One hour, from 10:00 to 20:00 (first 10:00–11:00, last 19:00–20:00) |
| Time zone | Europe/Istanbul. The API sends times with their offset (`+03:00`). |
| Booking horizon | Today and the next 2 days, by the Istanbul date |
| Lead time | A window is offered only if it starts at least 1 hour after the current server time. Exactly 1 hour is offered; 1 hour minus 1 second is not. |
| Capacity | 3 active orders for windows starting at 17:00, 18:00 and 19:00; 4 otherwise (CR-02, Europe/Istanbul) |
| Full | A window is full when its active orders reach the capacity |

The list is recomputed from the server clock on every request.

## API

`GET /api/slots` returns `200` with `Cache-Control: no-store`:

```json
{
  "timeZone": "Europe/Istanbul",
  "slots": [
    { "slotId": "S-20261203-18", "start": "2026-12-03T18:00:00+03:00", "end": "2026-12-03T19:00:00+03:00", "available": true },
    { "slotId": "S-20261203-19", "start": "2026-12-03T19:00:00+03:00", "end": "2026-12-03T20:00:00+03:00", "available": false }
  ]
}
```

- `slotId` is stable: `S-` + Istanbul date + start hour.
- Full windows stay in the list with `available: false`. Capacity and usage counts are not exposed, like stock counts (A6).
- Other methods return `405` with `Allow: GET`.

## UI

| Situation | What the customer sees |
| --- | --- |
| Loading | "Loading delivery slots…", the region is `aria-busy`, Refresh slots is disabled |
| Reload after a confirmed cancellation ([#71](https://github.com/uzunbugra/grocery-delivery-site/issues/71)) | The slots are requested again without pressing Refresh slots. The current list stays in place and the region is `aria-busy` until the answer arrives, so the page does not jump. A chosen slot stays selected if the server still offers it. If the reload fails, the usual failure box with Try again is shown, and the cancellation message is not replaced. |
| Slots loaded | One `fieldset` per day with a legend such as "Thursday 3 December" and one radio per window ("18:00–19:00"). Nothing is pre-selected. |
| Full window | Listed, disabled, and labelled "(full)", so the state is not shown by colour alone |
| A window is chosen | "Selected: Thursday 3 December, 19:00–20:00" in a polite status |
| After a refresh, the chosen window is full | The choice is cleared. Alert: "… is now full. Choose another slot." |
| After a refresh, the chosen window is no longer offered | The choice is cleared. Alert: "… can no longer be booked. Choose another slot." |
| A refresh fails after a window was chosen | The choice is kept, because placement rechecks it. The status adds "(not rechecked; refresh the slots to confirm it is still free)" until a refresh succeeds. |
| The page stays open past the lead time of the chosen window | One second after slot start − 1 h by the browser clock, the list is refreshed. The lead time uses the server time (SR-06), so the server's answer decides: if it no longer offers the window, the choice is cleared with "… can no longer be booked. Choose another slot."; if it still does (browser clock ahead), the choice stays and is rechecked once a minute ([#48](https://github.com/uzunbugra/grocery-delivery-site/issues/48)). Placement rechecks with the server time in any case. |
| No windows | "No delivery slots are available today or in the next 2 days." |
| Error status, network error or malformed answer | "We could not load delivery slots. Please try again." with a Try again button |

Times are shown as the API sends them (Istanbul time), whatever the browser's time zone is.

## Integration with placement (#29)

The production server synchronizes the current bookable windows into SQLite before serving them and reads availability from persisted slot usage. Placement uses those same stored capacities. Synchronization also seeds newly bookable dates as time advances. It preserves orders, stock, usage and order IDs; if an existing window has more reservations than its new capacity, the entire update rolls back and startup fails for explicit operator resolution. Historical windows outside the booking horizon are not rewritten. See [GDS-14 verification and operating instructions](GDS14_VERIFICATION.md).

## Not in this increment

- Showing a full slot after real orders: needs placement (#29).
- Order details with completion or cancellation: needs the placement and cancellation routes (#29, #25) and the error format (Q-02).

## TDD evidence — 3 December 2026

Commands: `mvn --batch-mode clean verify` (Java 25 runtime, Maven 3.9.16) and `node --test frontend/tests/*.test.mjs` (Node.js 26.14.0), Windows 11.

| Stage | Commit | Result |
| --- | --- | --- |
| Red | `9b80ea5` | Java: 71 tests, 5 failures and 2 errors, all in `SlotScheduleTest` and `SlotApiTest` (`expected: <30> but was: <0>`, `expected: <200> but was: <404>`). The method test already passed through the existing `405` handler. Frontend: 29 tests, 9 failures (`app.loadSlots is not a function`). |
| Green | `da6be12` | Java 71/71, frontend 29/29 |
| Refactor | `1434de8` | The "Selected" status moved above the slot list so it is visible on a narrow screen. Java 71/71, frontend 29/29. |
| Red (review of #39) | `feb8b67` | Frontend: 32 tests, 2 failures: the status still read "Selected: …" after a failed refresh, and the choice stayed after 17:00:01 for an 18:00 slot. |
| Green | `9fca468` | Java 71/71, frontend 32/32 |
| Red (#48) | `d29eb44` | Frontend: 33 tests, 1 failure: with the browser clock at 17:00:01 and the server still offering 18:00, the choice was cleared (`actual: null`). |
| Green | this commit | Java 71/71, frontend 33/33 |

Key boundary tests:

- `offersAWindowThatStartsExactlyOneHourFromNow` and `dropsAWindowThatStartsLessThanOneHourFromNow` (lead time)
- `aWindowIsAvailableBelowCapacityAndFullFromCapacity` (usage 3 available, 4 and 5 full)
- `usesTheIstanbulDateWhenItDiffersFromTheUtcDate` (22:30 UTC is already the next day in Istanbul)
- frontend: "a full slot is listed but cannot be chosen" and "when the chosen slot fills up, the choice is cleared with a reason"
- frontend, with a fake clock: "a chosen slot is cleared once it falls inside the one-hour lead time" (kept at 17:00:00, cleared at 17:00:01 for 18:00 when the server stops offering it)
- frontend: "when the browser clock is ahead, the server answer decides whether the choice stays" (kept while offered, no refresh loop, rechecked a minute later)

## Manual check

Packaged JAR on `http://localhost:8080`, 2026-12-03 at 16:26 Istanbul time:

1. `GET /api/slots` returned 200, `no-store`, 22 windows from `S-20261203-18` to `S-20261205-19`. 17:00 was not offered because it starts less than an hour later.
2. The cart showed three days (Thursday 3, Friday 4, Saturday 5 December).
3. Choosing 18:00 and pressing the Down arrow moved the choice to 19:00. The status read "Selected: Thursday 3 December, 19:00–20:00".

A full window could not be shown against the real server, because no orders exist yet. It is covered by the tests above.

AI assistance: tests, implementation and this note were drafted with AI assistance for Uğur Kurt. The test runs and the manual check above were actually executed.
