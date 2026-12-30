---
name: multitouch-testing
description: Extend and verify Firsty's pure-Kotlin multiplayer engine and Compose input-adapter JVM tests. Use for 2–10-player eligibility, touch IDs, colours, random winner selection, timing, positions, or cancellation.
---

# Firsty touch and round tests

Read the approved product rules in [README.md](../../../README.md) and project constraints
in [AGENTS.md](../../../AGENTS.md). Keep `app/src/main/java/uk/co/cdrew/firsty/core/engine/`
independent of Android, Compose, and scheduling. `ui/` translates input and schedules
generation-tagged deadlines.
Use existing JUnit, fake time, and scripted winner selection rather than sleeps. The generic
`testing-setup` skill was deliberately removed; do not reinstall it or add DI, mocking,
Robolectric, screenshot testing, coverage, or instrumentation without explicit approval.

## Existing seams (paths relative to repository root)
- `core/engine/FirstyEngine.kt` beneath the main package: `PointerSnapshot` contains active
  `touches`, `newlyDown` IDs, and final `released` positions. Inject `MonotonicClock` and
  `WinnerPicker`; engine players own palette indices, not Compose colours.
- `app/src/test/java/uk/co/cdrew/firsty/core/engine/EngineFixture.kt`: `start` supplies two
  players (default IDs 17 and 99); reuse `pointers`, `select`, fake `now`, scripted
  `winnerIndex`, and recorded `randomBounds`.
- The same directory contains `FirstyTouchTest`, `FirstyTimingTest`,
  `FirstyCancellationTest`, and `FirstyWinnerPositionTest`.
- `app/src/test/java/uk/co/cdrew/firsty/ui/FirstyInputTest.kt` exercises `FirstyInputNode`
  and `FirstySession` with constructed Compose events, fake time, and scripted selection.

## Approved multiplayer regression matrix
1. Idle requires fresh downs. One player waits without a deadline or random draw; 2–10
   players get a three-second countdown. Movement follows stable IDs without restarting it.
2. Eligible joins/leaves restart the countdown, including replacement at unchanged count.
   Falling below two removes the deadline. Check staggered/simultaneous arrivals,
   first/middle/last removal, re-entry, sparse/reused IDs, and reordered snapshots.
3. IDs and colour slots are unique; colours stay with survivors, freed slots can be reused,
   and simultaneous arrivals use stable ID order. Check every supported count and palette
   coverage. Excess contacts stay ignored until a fresh down, even after a slot opens.
4. Script each eligible winner index for every count; assert exact candidate mapping and
   one random draw on selection only. No statistical pass/fail thresholds.
5. Check before/exactly at/after selection and result deadlines, early/duplicate/delayed
   callbacks, and stale generations with identical deadline times. Pointer events advance
   selection before applying contact changes; cancellation never does.
6. Result uses the winner's colour and position, follows only its ID, and freezes at final
   release coordinates (or last known position if absent). Losing/extra contacts and re-entry
   cannot move a released winner or extend the three-second reset timer. Held contacts cannot
   join after reset without fresh downs.
7. Cancellation clears participants/result/deadlines while collecting, counting down, or
   selected. It is repeatable and never draws a winner, including at/after the deadline.
   Old callbacks cannot resurrect a round or affect its replacement.
8. Adapter tests preserve all IDs/final up positions, distinguish cancel/detach from up,
   handle only the Main pass, and cancel consumed input. Lifecycle delivery needs hardware.

## Run from repository root
```bash
./gradlew :app:testDebugUnitTest \
  --tests 'uk.co.cdrew.firsty.core.engine.*' \
  --tests 'uk.co.cdrew.firsty.ui.FirstyInputTest' --quiet
./gradlew verify --quiet
```

The focused command is not the full gate. Use [firsty-verify](../firsty-verify/SKILL.md)
for failure triage and [firsty-device-smoke](../firsty-device-smoke/SKILL.md) for hardware
checks. JVM tests do not prove Android input delivery, physical colour distinction, or real
simultaneous touch handling. Request approval before new infrastructure or product-rule changes.
