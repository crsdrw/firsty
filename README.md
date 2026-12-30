# Firsty

A lean Android alternative to Chwazi for choosing who goes first in a board game.
Supports **2–10 players**, with one held finger per player and a distinct colour for each.

## Current experience

- Each player places a finger on the dark screen; a uniquely coloured ring follows each finger.
- One player waits indefinitely. With at least two, hold for three seconds with no players
  joining or leaving to choose one uniformly random winner. Eligible joins/leaves restart the
  countdown; movement does not. Dropping below two clears the deadline until at least two
  fingers are held again.
- Colours are assigned in arrival order (stable pointer-ID order for simultaneous arrivals)
  and stay stable while held. Freed slots are reused immediately when needed. Contacts beyond
  ten are ignored until lifted and placed again, even if a slot opens.
- The screen fills with a radial gradient of the winner's colour centred on the dark circle
  following that finger, fading to a darker shade toward the edges.
- After lifting, the circle stays at its final position and the result remains for three
  seconds, then resets. A fresh finger-down is required to start another round.
- During the result all other fingers are ignored and cannot extend its timer. Fingers still
  held after reset cannot join the next round without a fresh down.
- Ordinary pointer events at/after the selection deadline complete the prior hold before
  processing contact changes; cancellation always clears without selecting.
- Backgrounding, rotation, loss of window focus, or input cancellation clears the round
  immediately, including any displayed result.

The ten-colour palette is fixed; only winner selection is random. There are no settings,
persistence, sound, or haptics.

## Architecture

Everything remains in the existing `app` module under `uk.co.cdrew.firsty`:

- `core/engine/`: pure Kotlin states and transitions, immutable pointer snapshots using
  stable IDs, palette-slot ownership, an injected monotonic clock, and injected winner selection.
  Generation-tagged deadlines reject stale callbacks. The engine imports neither Android nor
  Compose and does not schedule work; actual colours and production randomness are wired in UI.
- `ui/`: Compose drawing and semantics, pointer-event translation (including cancellation
  and final release positions), deadline scheduling, and Android lifecycle handling.
- `app/src/test/java/uk/co/cdrew/firsty/`: deterministic JUnit engine and input-adapter
  tests, using fake time without sleeps, mocks, Robolectric, or new testing dependencies.

## App icon

The launcher uses two diagonal orange/blue rings on a dark background, with a separate
monochrome layer for themed icons on supported Android 13+ launchers. Adaptive-icon XMLs
live in `app/src/main/res/mipmap-anydpi/`; vector layers live in
`app/src/main/res/drawable/` (the `-v26` suffix is redundant with minSdk 26).
Both standard and round manifest icon references use these resources. Since minSdk is 26,
legacy density PNG fallbacks are unnecessary and omitted; store artwork is not packaged.

## Prerequisites

- JDK 21 (Gradle runs on 21; app bytecode targets JVM 17)
- Android SDK with `ANDROID_HOME` pointing to it
- API 36 platform, platform-tools, and build-tools 36.0.0
- Android Studio is optional; Gradle is included via the checked wrapper

Install missing SDK packages manually and accept licenses when prompted:

```bash
android sdk install platforms/android-36
android sdk install build-tools/36.0.0
android sdk install platform-tools
```

## Commands

```bash
./gradlew spotlessApply --quiet     # ktfmt kotlinlangStyle
./gradlew verify --quiet            # format, Detekt + Compose rules, lint, JVM tests
./gradlew assembleDebug --quiet
./gradlew installDebug --quiet      # connected device/emulator required
./gradlew assembleRelease --quiet   # R8 + resource shrinking; unsigned APK
```

Package: `uk.co.cdrew.firsty`; minSdk 26, targetSdk/compileSdk 36.
Release signing is deliberately not configured. Artifacts are in `app/build/outputs/`.

## Tooling policy

Versions are pinned in `gradle/libs.versions.toml`; Gradle 8.13 has distribution checksum
verification. AGP 8.13.2 supports API 36 without AGP 9's migration surface. Dependencies
are limited to Activity Compose, Compose UI/BOM, and JUnit (plus build-time quality tools).
Detekt 1.23.8 and Compose rules 0.4.28 analyze syntax using Kotlin 2.0.21 independently
of the Kotlin 2.2.21 app compiler; coordinate upgrades before adopting newer Kotlin syntax.

Lint treats warnings as errors. Only update advisories (`OldTargetApi`,
`AndroidGradlePluginVersion`, `GradleDependency`, `NewerVersionAvailable`) are excluded:
API 36 is intentional, and the verification result must not depend on remote releases.
There is no lint baseline and no project-wide R8 keep rule. Dependency updates should
be reviewed separately rather than auto-applied by the quality gate.

## Agent workflow

Read `AGENTS.md`. All official Google and custom project skills live directly under
`.agents/skills/`.

Manage official skills from the repository root using the Android CLI's `common` target:

```bash
android skills add r8-analyzer --agent=common --project=.
android skills update --all --agent=common --project=.
```

Always include `--project=.` to keep operations project-local. Official skill updates
can overwrite their contents; keep project-specific instructions in the custom skills.

Load the project runbooks on demand:

| Task | Skills |
| --- | --- |
| Engine/input changes and multiplayer regression tests | `multitouch-testing` + `firsty-verify` |
| Functional device checks, including winner-circle tracking and interruptions | `firsty-device-smoke` |
| Validated process-cold launch measurements | `startup-benchmark` |

## Latest baseline

- **Reference device:** physical Android phone (API 37 when measured). Set `$ANDROID_SERIAL`
  to its adb serial for device commands.
- **Multiplayer baseline (before the adaptive icon update):** 640,445 bytes (unsigned R8 APK).
  Five validated process-cold launches on a locally debug-key-signed copy had a median of
  **140 ms** (range **130–141 ms**).
  The goal is **<250 ms process-cold**; `TotalTime` measures launch duration, not time to
  the first interactive frame or touch latency.
- **Touch checks:** injected single-finger input verified waiting, release to idle, and
  Home/resume reset. Real-finger 2–10-player handling up to the hardware limit, including
  distinct colours and winner/result behaviour, plus rotation and system-gesture interruptions,
  still need manual verification. See [firsty-device-smoke](.agents/skills/firsty-device-smoke/SKILL.md).

To repeat measurements, see [startup-benchmark](.agents/skills/startup-benchmark/SKILL.md).
After changing the benchmark helper, run the device-free regression check:

```bash
bash .agents/skills/startup-benchmark/scripts/test-measure.sh
```
