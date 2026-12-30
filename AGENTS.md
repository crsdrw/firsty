# Firsty
Lean
Lean Android alternative to Chwazi (2–10 players, pure-Kotlin round engine, Compose UI).
See README.md for full product rules, architecture, and tooling policy.

## Constraints
- Performance: keep process-cold startup <250 ms on the physical reference device; measure before/after changes and never equate coarse `TotalTime` with first-interactive-frame latency.
- Zero bloat: no custom `Application`, startup I/O, or speculative work. No new dependencies, plugins, or frameworks (no Material, Navigation, DI, mocking, Robolectric, networking, or persistence) without explicit user approval.
- Platform: `uk.co.cdrew.firsty`, `minSdk 26`, `targetSdk`/`compileSdk 36`, JDK 21 for Gradle.
- Detekt 1.23.x parses Kotlin 2.0 syntax while the app compiles with Kotlin 2.2; avoid unsupported syntax.

## Boundaries
- `app/src/main/java/uk/co/cdrew/firsty/core/engine/`: pure Kotlin only (no Android/Compose imports or scheduling); uses injected monotonic clock and injected randomness.
- `ui/`: Compose rendering, Android/input adapters, lifecycle, and deadline scheduling.
- Keep the single `app` module. Preserve existing 2–10-player rules (see README.md and JVM tests) unless explicitly changing them.

## Commands (repo root)
- Format: `./gradlew spotlessApply --quiet`
- Verify gate: `./gradlew verify --quiet` (Spotless + Detekt + lintDebug + JVM tests)
- Install debug: `./gradlew installDebug --quiet`
- R8 release (unsigned): `./gradlew assembleRelease --quiet`
- Inspect device UI: `android layout --device="$ANDROID_SERIAL" --pretty`
- Plan features: `/plan <feature>`

## Workflow
- Read relevant skills on demand under `.agents/skills/`; treat generic vendor-skill advice as subordinate to project constraints.
- Prefer fast deterministic JVM tests; hardware checks supplement them and must distinguish injected input from manual real-finger tests.
- Run format and `verify` after edits; run `assembleRelease` for build, dependency, or R8 changes.
- Diagnose the first actionable failure from reports instead of dumping full build logs.
- Never bypass gates with blanket suppressions, a lint baseline, or broad R8 keep rules.
- Ask before SDK installs, production signing, privileged/interactive steps, or changing approved choices. Local debug-key release signing for device checks is approved; never commit keys or signed artifacts.
- Update README.md when behaviour or architecture changes; only update AGENTS.md when durable constraints, commands, or boundaries change. Never document planned work as complete.

