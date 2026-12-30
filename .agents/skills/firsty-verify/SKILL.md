---
name: firsty-verify
description: Format Firsty Kotlin sources and run the local quality gate. Use after code or build changes and when diagnosing formatting, Detekt, lint, or JVM test failures.
---

# Verify Firsty

Run from the repository root with JDK 21 and ANDROID_HOME set (API 36/build-tools 36.0.0).

1. `./gradlew spotlessApply --quiet` — ktfmt kotlinlangStyle for Kotlin and Gradle scripts.
2. `./gradlew verify --quiet` — Spotless check, syntax-only Detekt + Compose rules,
   Android lintDebug (warnings-as-errors), and testDebugUnitTest. No device needed.
3. For build/dependency/manifest/R8 changes: `./gradlew assembleRelease --quiet`.
   This creates an unsigned, minified, resource-shrunk APK, not an installable signed release.
4. Re-run `verify` after fixes; report actual outcomes, not just commands invoked.

## Failure triage
- Capture noisy output outside the repo: `./gradlew verify --console=plain > /tmp/firsty-verify.log 2>&1`.
  Check the exit status, then inspect only the first actionable failure and a short log tail.
- Format: run spotlessApply, inspect its diff, then retry.
- Detekt: `app/build/reports/detekt/`. Fix source/config deliberately; no blanket ignores.
  Detekt 1.23.8/Compose rules 0.4.28 use a Kotlin 2.0.21 syntax parser independently of
  the Kotlin 2.2.21 app compiler. Review both tool versions before adopting newer syntax.
- Lint: `app/build/reports/lint-results-debug.html` and `.xml`. No baselines or broad disables.
  OldTargetApi and version-update advisories alone are intentionally excluded to respect
  SDK 36 and keep the gate independent of newer remote releases; review upgrades separately.
- JVM tests: `app/build/reports/tests/testDebugUnitTest/` and `app/build/test-results/testDebugUnitTest/`.
- SDK/license/permissions problems: give the user exact manual steps; do not auto-accept licenses.
- Configuration-cache failures: diagnose and fix; do not silently turn the cache off.
- Gradle warning diagnosis: re-run the failing task with `--warning-mode=all --console=plain`.

Never claim success if an exit code is nonzero or there are unresolved warnings.
