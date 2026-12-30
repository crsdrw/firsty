---
name: startup-benchmark
description: Measure five validated Firsty process-cold launches on the reference phone, rejecting wrong-activity, warm, unfocused, or mismatched-APK samples. Use for startup smoke checks and before assessing the sub-250ms goal; debug builds are smoke checks only.
---

# Firsty startup benchmark

Run from the repository root. Set `ANDROID_SERIAL` to the reference device's adb serial
and verify it appears as `device` in `adb devices -l`, awake and unlocked. Pass the serial
explicitly to the helper. Ask before using a different device or changing signing arrangements.
Never choose an arbitrary attached device or silently unlock/change settings.

## Prepare one identifiable build
1. Build an optimized release with `./gradlew assembleRelease --quiet`, then sign a copy
   outside the repository with a local debug key, as approved for device checks in
   [AGENTS.md](../../../AGENTS.md). Gradle produces an unsigned APK that cannot be installed
   as-is; production signing remains unconfigured and requires separate approval. Never commit
   keys or signed artifacts, and keep credentials out of logs. Do not add signing configuration,
   benchmark dependencies, or SDKs. Compare unsigned APK sizes with identical release settings.
2. Install that exact signed APK on the selected device. Never uninstall to work around a
   certificate mismatch without asking. Debug APKs are valid only for labelled smoke checks.
3. Record its source revision (include dirty-tree details if applicable), variant, and
   compilation state. Keep device power/thermal conditions and compilation state comparable
   before/after. Do not silently force `speed` compilation, clear profiles, or change power
   settings. If an explicit compilation command is approved, use and record it for BOTH builds.
4. Keep the phone awake/unlocked and avoid other interactions during the run. The script
   verifies the installed base APK's SHA-256 against the supplied file, but it cannot infer
   which source built that file, R8 settings, or compilation history: supply truthful metadata.

## Run the bundled script
Run [scripts/measure.sh](scripts/measure.sh) from the repository root. It needs Bash 3.2+,
adb, standard Unix tools, and `sha256sum` or `shasum`.
No extra packages or app dependencies are needed on the existing development setup.

```bash
SERIAL="${ANDROID_SERIAL:?Set ANDROID_SERIAL to the reference device serial}" \
BUILD_VARIANT=release \
BUILD_REVISION="$(git rev-parse HEAD) (describe any uncommitted build inputs here)" \
COMPILATION_STATE='describe actual compilation/profile state and any command used' \
bash .agents/skills/startup-benchmark/scripts/measure.sh /absolute/path/to/signed-release.apk \
  > /tmp/firsty-startup.log 2>&1
```

Replace the metadata placeholders with actual build conditions. Check the exit status before
reading/reporting the log. The script does not build, sign, install, or change compilation.
It records host checkout/dirty status, caller-supplied build provenance, APK hash, device/API,
and battery/thermal context before and after the run. The helper was validated on the API 37
reference phone, including rejection of a mismatched APK.

After installation, SystemUI's `PackageUpdateActivity` can temporarily intercept launches
while returning `Status: ok`. The script retries a bounded preflight (up to five attempts)
before sampling. Each attempt force-stops Firsty and waits one second. One successful
unmeasured cold launch must name Firsty's activity and leave it focused. Use the same
preflight for comparisons; it can warm caches and influence profile-guided compilation.

Each of the five measured launches then force-stops, waits one second, and must report
`Status: ok`, `LaunchState: COLD`, the expected activity, a numeric `TotalTime`, and Firsty
as the focused window. Focus is read from `dumpsys window displays`; the `window windows`
subcommand omits `mCurrentFocus` on the API 37 reference phone. Missing focus remains an
error, not a reason to skip foreground validation. Invalid measured launches abort the run;
they are NOT silently retried, replaced, or averaged into a successful summary. Inspect the
output, resolve the interruption, and restart the entire run. Older devices omitting these
fields require a separately reviewed procedure, not weakened validation. Split APKs are not
supported here.

## Report honestly
Report all five samples, min/median/max/mean, artifact/build identity, compilation conditions,
and any rejected run. These are process-cold starts, not cold disk/page-cache or first-install
starts. `TotalTime` does not prove the first interactive frame or touch latency. The target
is not a claim about every device/build. Use `android-profiler` if deeper analysis is needed;
use [firsty-device-smoke](../firsty-device-smoke/SKILL.md) for functional touch checks.
Do not change app behaviour in this skill.

## Script regression checks (no device)
```bash
bash -n .agents/skills/startup-benchmark/scripts/measure.sh
bash .agents/skills/startup-benchmark/scripts/test-measure.sh
```
The tests use a temporary fake adb/sleep, never a connected phone. They are separate from
Gradle's app gate; run them whenever the benchmark script changes.
