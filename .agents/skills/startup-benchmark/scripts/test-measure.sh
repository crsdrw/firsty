#!/usr/bin/env bash
# Dependency-free protocol tests: PATH is isolated from real adb and real sleeps.
set -euo pipefail
SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
WORK=$(mktemp -d "${TMPDIR:-/tmp}/firsty-startup-test.XXXXXX")
trap 'rm -rf "$WORK"' EXIT
mkdir "$WORK/bin"
printf 'fixture APK\n' > "$WORK/fixture.apk"
if command -v sha256sum > /dev/null; then
    HASH=$(sha256sum "$WORK/fixture.apk" | awk '{print $1}')
else
    HASH=$(shasum -a 256 "$WORK/fixture.apk" | awk '{print $1}')
fi

# Quoted heredocs generate test executables; they never invoke a device.
cat > "$WORK/bin/adb" <<'FAKE_ADB'
#!/usr/bin/env bash
set -euo pipefail
[[ "$1" == -s && "$2" == fixture-serial ]] || exit 90
shift 2
case "$*" in
    'get-state')
        [[ "$SCENARIO" != disconnected ]] || { printf 'offline\n'; exit 1; }
        printf 'device\n' ;;
    'shell pm path uk.co.cdrew.firsty')
        [[ "$SCENARIO" != missing-package ]] || exit 0
        printf 'package:/data/app/fixture/base.apk\n'
        if [[ "$SCENARIO" == split-package ]]; then printf 'package:/data/app/fixture/split.apk\n'; fi ;;
    'shell sha256sum /data/app/fixture/base.apk')
        if [[ "$SCENARIO" == hash-mismatch ]]; then
            printf 'mismatched-hash  /data/app/fixture/base.apk\n'
        else
            printf '%s  /data/app/fixture/base.apk\n' "$FAKE_HASH"
        fi ;;
    'shell getprop ro.product.model') printf 'Fixture phone\n' ;;
    'shell getprop ro.build.version.sdk') printf '37\n' ;;
    'shell getprop ro.kernel.qemu') printf '0\n' ;;
    'shell dumpsys battery') printf '  AC powered: true\n  level: 65\n  temperature: 230\n' ;;
    'shell dumpsys thermalservice') printf 'Thermal Status: 0\n' ;;
    'shell am force-stop uk.co.cdrew.firsty') ;;
    'shell am start-activity -W -n uk.co.cdrew.firsty/.ui.MainActivity')
        count=0
        if [[ -f "$FAKE_STATE" ]]; then read -r count < "$FAKE_STATE"; fi
        count=$((count + 1))
        printf '%s\n' "$count" > "$FAKE_STATE"
        [[ "$SCENARIO" != launch-error ]] || { printf 'adb transport failed\n'; exit 1; }
        activity=uk.co.cdrew.firsty/.ui.MainActivity
        state=COLD
        if [[ "$SCENARIO" == full-component ]]; then activity=uk.co.cdrew.firsty/uk.co.cdrew.firsty.ui.MainActivity; fi
        if [[ "$SCENARIO" == update-preflight && "$count" -eq 1 ]] ||
           [[ "$SCENARIO" == stuck-update ]] ||
           [[ "$SCENARIO" == wrong-activity && "$count" -gt 1 ]]; then
            activity=com.android.systemui/com.android.wm.shell.packageupdate.PackageUpdateActivity
        fi
        if [[ "$SCENARIO" == warm && "$count" -gt 1 ]] ||
           [[ "$SCENARIO" == late-interruption && "$count" -gt 3 ]]; then state=WARM; fi
        status=ok
        if [[ "$SCENARIO" == bad-status && "$count" -gt 1 ]]; then status=error; fi
        printf 'Status: %s\r\nLaunchState: %s\r\nActivity: %s\r\n' "$status" "$state" "$activity"
        case "$count" in
            2) total=137 ;; 3) total=119 ;; 4) total=124 ;; 5) total=115 ;; *) total=118 ;;
        esac
        if [[ "$SCENARIO" == missing-time && "$count" -gt 1 ]]; then exit 0; fi
        if [[ "$SCENARIO" == invalid-time && "$count" -gt 1 ]]; then total=unknown; fi
        printf 'TotalTime: %s\r\n' "$total" ;;
    # Only the displays subcommand supplies focus on the reference phone (API 37).
    'shell dumpsys window displays')
        read -r count < "$FAKE_STATE"
        if [[ "$SCENARIO" == missing-focus && "$count" -gt 1 ]]; then
            printf 'WINDOW MANAGER DISPLAY CONTENTS (no focus field)\n'
            exit 0
        fi
        if [[ "$SCENARIO" == wrong-focus && "$count" -gt 1 ]]; then
            printf '  mCurrentFocus=Window{abc u0 com.android.systemui/.LockScreen}\n'
        elif [[ "$SCENARIO" == full-component ]]; then
            printf '  mCurrentFocus=Window{abc u0 uk.co.cdrew.firsty/uk.co.cdrew.firsty.ui.MainActivity}\n'
        else
            printf '  mCurrentFocus=Window{abc u0 uk.co.cdrew.firsty/.ui.MainActivity}\n'
        fi
        if [[ "$SCENARIO" == large-focus ]]; then
            awk 'BEGIN {for (i=0; i<4096; i++) print "  Window detail: fixture window with enough data to exceed a pipe buffer"}'
        fi ;;
    *) printf 'Unexpected fake adb arguments: %s\n' "$*" >&2; exit 91 ;;
esac
FAKE_ADB
printf '#!/usr/bin/env bash\nexit 0\n' > "$WORK/bin/sleep"
chmod +x "$WORK/bin/adb" "$WORK/bin/sleep"

CURRENT_LOG=''
fail() {
    printf 'FAIL: %s\n' "$*" >&2
    if [[ -f "$CURRENT_LOG" ]]; then tail -n 40 "$CURRENT_LOG" >&2; fi
    exit 1
}

run_case() {
    local scenario=$1 variant=${2:-release}
    CURRENT_LOG="$WORK/$scenario.log"
    PATH="$WORK/bin:$PATH" SERIAL=fixture-serial BUILD_VARIANT="$variant" \
        BUILD_REVISION=fixture-revision COMPILATION_STATE=fixture-compilation \
        SCENARIO="$scenario" FAKE_STATE="$WORK/$scenario.count" FAKE_HASH="$HASH" \
        bash "$SCRIPT_DIR/measure.sh" "$WORK/fixture.apk" > "$WORK/$scenario.log" 2>&1
}

expect_success() {
    local scenario=$1 variant=${2:-release}
    run_case "$scenario" "$variant" || fail "$scenario unexpectedly failed"
    [[ $(grep -c '^run [1-5]:' "$WORK/$scenario.log") -eq 5 ]] || fail "$scenario did not report five samples"
    grep -q '^min=.* median=.* max=.* mean=.* ms$' "$WORK/$scenario.log" || fail "$scenario missing summary"
    printf 'PASS: %s\n' "$scenario"
}

expect_failure() {
    local scenario=$1 message=$2
    if run_case "$scenario"; then fail "$scenario unexpectedly succeeded"; fi
    grep -q "$message" "$WORK/$scenario.log" || fail "$scenario failed for the wrong reason"
    if grep -q '^min=' "$WORK/$scenario.log"; then fail "$scenario emitted a successful summary"; fi
    if [[ "$message" == 'Measured launch 1 rejected' ]]; then
        local count
        read -r count < "$WORK/$scenario.count"
        [[ "$count" -eq 2 ]] || fail "$scenario silently retried a measured launch"
    fi
    printf 'PASS: rejects %s\n' "$scenario"
}

expect_success valid
grep -q '^min=115 median=119 max=137 mean=122.6 ms$' "$WORK/valid.log" || fail 'Incorrect sample statistics'
grep -q "SHA-256 (matched): $HASH" "$WORK/valid.log" || fail 'Missing artifact identity'
grep -q 'Declared build revision: fixture-revision' "$WORK/valid.log" || fail 'Missing build provenance'
expect_success full-component
expect_success large-focus
expect_success update-preflight
grep -q 'Preflight passed on attempt 2' "$WORK/update-preflight.log" || fail 'Update transition not retried in preflight'
expect_success debug debug
grep -q 'DEBUG BUILD: smoke check only' "$WORK/debug.log" || fail 'Debug result not labelled'
expect_failure stuck-update 'Preflight failed'
expect_failure launch-error 'Preflight failed'
expect_failure warm 'Measured launch 1 rejected'
expect_failure late-interruption 'Measured launch 3 rejected'
[[ $(grep -c '^run ' "$WORK/late-interruption.log") -eq 2 ]] || fail 'Partial run samples not retained honestly'
expect_failure wrong-activity 'Measured launch 1 rejected'
expect_failure wrong-focus 'Measured launch 1 rejected'
expect_failure missing-focus 'Measured launch 1 rejected'
grep -q 'No mCurrentFocus field' "$WORK/missing-focus.log" || fail 'Missing focus not diagnosed'
expect_failure bad-status 'Measured launch 1 rejected'
expect_failure missing-time 'Measured launch 1 rejected'
expect_failure invalid-time 'Measured launch 1 rejected'
expect_failure hash-mismatch 'Installed APK differs'
expect_failure disconnected 'Device not ready'
expect_failure missing-package 'Expected one installed base APK'
expect_failure split-package 'Expected one installed base APK'
printf 'All startup script protocol tests passed (no device used).\n'
