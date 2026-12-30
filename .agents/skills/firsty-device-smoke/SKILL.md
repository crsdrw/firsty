---
name: firsty-device-smoke
description: Check Firsty's 2–10-player touch UI on a physical device after engine, input, drawing, or lifecycle changes. Verify distinct rings, countdown membership, winner colour/movement, release/reset, ignored contacts, and interruptions; distinguish injected input from real fingers. No new test frameworks.
---

# Firsty device smoke checks

Read [README.md](../../../README.md) for current product rules and the reference device,
and [AGENTS.md](../../../AGENTS.md) for signing scope. Use
[multitouch-testing](../multitouch-testing/SKILL.md) and [firsty-verify](../firsty-verify/SKILL.md)
first; device checks supplement JVM coverage. This skill is functional testing, not a startup
or touch-latency benchmark.

## Prepare and verify the actual app window
1. Run `adb devices -l` and set `ANDROID_SERIAL` to the reference device's adb serial;
   ask before substituting another device. If absent/locked, ask the user to connect/unlock
   it; never silently change security, rotation, navigation, or other device settings.
2. Install the intended artifact and record revision/dirty status, APK identity, variant,
   device/model/API, and input method. Use [startup-benchmark](../startup-benchmark/SKILL.md)
   for exact installed-APK hash comparison and local release-signing guidance. A debug build
   is fine for functionality, not performance claims. Do not uninstall on a signing mismatch
   without approval.
3. After install, allow package-update transitions to finish. Force-stop and launch Firsty:
   ```bash
   SERIAL="${ANDROID_SERIAL:?Set ANDROID_SERIAL to the reference device serial}"
   adb -s "$SERIAL" shell am force-stop uk.co.cdrew.firsty
   sleep 1
   adb -s "$SERIAL" shell am start-activity -W -n uk.co.cdrew.firsty/.ui.MainActivity
   adb -s "$SERIAL" shell dumpsys window displays | grep 'mCurrentFocus='
   android layout --device="$SERIAL" --pretty --no-idle
   ```
   Require `Status: ok`, Firsty's activity (short or fully qualified component), and a
   focused Firsty window. Use `window displays`: `window windows` omits focus on API 37. `Status: ok` alone can refer to SystemUI's `PackageUpdateActivity`.
   If intercepted, wait and retry the launch/window checks up to five times; stop and
   investigate if it persists. Do not interpret that state as an app result or inject touches
   into it. Recheck focus after returning from Home/system UI.

## Exercise the current approved behaviour
Use layout inspection first to establish window bounds/semantics, then screenshots for the
canvas-only visuals. Choose coordinates from the actual device, not fixed example pixels.
For a screenshot, use `adb -s "$SERIAL" exec-out screencap -p > /tmp/firsty-smoke.png` and
visually examine the PNG before the next UI action. A screenshot proves appearance at that
moment, not timing precision or that a circle followed a physical finger without lag.

| Scenario | Actions and observations |
| --- | --- |
| Below minimum | Hold one finger beyond three seconds: one ring follows, no selection occurs. Lift: return to idle with no delayed winner. |
| Membership/countdown | With real fingers, add a second player, then join/leave before selection. Check that each eligible membership change restarts the hold, movement does not, and dropping below two waits indefinitely. |
| Colours/capacity | Exercise 2–10 contacts up to the verified hardware limit; check distinct, stable rings while moving, first/middle/last removal, and freed-colour reuse. Beyond ten (if supported), extra contacts must lift/re-down to join after a slot opens. |
| Selection | Hold at least two past the unchanged-membership deadline; verify one winner, matching full-screen colour, and retained dark circle. Compare circle location before/after dragging the winner. |
| Release/result expiry | Lift at a different position; circle stays at the final release position throughout the result, then the screen resets. Repeat with a fresh down. |
| Ignored result contacts | Keep losing fingers held and add contacts during the result; verify no winner transfer, circle movement by another finger, or timer extension. Lift the winner while losers remain held. |
| Fresh-down eligibility | Keep losing/ignored fingers down through result expiry; moving them must not join another round. Fresh downs join, with two required for selection. |
| Background/focus loss | Interrupt waiting and the displayed result with Home or system UI, then return. Verify immediate reset and no stale timer resurrecting the prior round. |
| Rotation/system gestures | With user assistance, rotate during waiting/result and exercise system-gesture interruption, including near screen edges. Verify reset, usable drawing bounds, and legible system bars. |

`adb shell input touchscreen swipe X Y X Y DURATION_MS` can inject a stationary hold;
different end coordinates exercise dragging. Use durations clearly before/after the current
product deadline, not as precise boundary tests. `tap`/`swipe` cannot establish real concurrent
multitouch handling. Do not infer true multitouch from overlapping adb commands.

Real fingers on compatible hardware are required for multiplayer/ignored-contact/held-through-reset
checks. Record the verified touch limit. The reference device reported ten touchscreen
slots (`ABS_MT_SLOT` 0–9), but slot count alone does not verify real-finger capacity.
Physical tracking, rotation, and system gestures need manual confirmation. Earlier injected
single-player selection/result checks are not evidence for multiplayer, and a Home-induced
reset does not prove receipt of raw `ACTION_CANCEL`; JVM tests cover adapter cancellation.

## Report and clean up
- Report each applicable scenario as pass/fail/not run, with revision/artifact, device/API,
  variant, input method (injected or real), and evidence paths. Explicitly list manual checks
  still outstanding; do not copy a prior run's results onto a newer revision.
- After each interruption, verify the focused app again. Finish idle with no ongoing injected
  gesture; restore only settings deliberately changed with approval. Keep temporary evidence
  outside Git and do not change app behaviour or add instrumentation dependencies here.
- If no device/user is available, report that limitation instead of marking checks passed.
  Use `startup-benchmark` for launch measurements and `android-profiler` for latency analysis.
