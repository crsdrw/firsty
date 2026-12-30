#!/usr/bin/env bash
# Run via bash. Builds/signing/install/compilation are deliberately caller-owned.
set -euo pipefail

fail() {
    printf 'ERROR: %s\n' "$*" >&2
    exit 1
}

[[ $# -eq 1 ]] || fail "Usage: BUILD_VARIANT=release BUILD_REVISION=... COMPILATION_STATE=... bash $0 SIGNED_APK"
APK=$1
[[ -f "$APK" ]] || fail "APK not found: $APK"
: "${BUILD_VARIANT:?Set BUILD_VARIANT to release or debug}"
: "${BUILD_REVISION:?Set BUILD_REVISION to the source revision and any dirty-build details}"
: "${COMPILATION_STATE:?Describe actual compilation/profile state}"
[[ "$BUILD_VARIANT" == release || "$BUILD_VARIANT" == debug ]] || fail 'BUILD_VARIANT must be release or debug'
SERIAL=${SERIAL:-${ANDROID_SERIAL:-}}
[[ -n "$SERIAL" ]] || fail 'Set SERIAL or ANDROID_SERIAL to the target device adb serial'
PACKAGE=uk.co.cdrew.firsty
COMPONENT="$PACKAGE/.ui.MainActivity"
ACTIVITY_PATTERN='^Activity: uk[.]co[.]cdrew[.]firsty/(\.ui\.MainActivity|uk\.co\.cdrew\.firsty\.ui\.MainActivity)$'
FOCUS_PATTERN='mCurrentFocus=.* uk[.]co[.]cdrew[.]firsty/(\.ui\.MainActivity|uk\.co\.cdrew\.firsty\.ui\.MainActivity)[}]'

command -v adb > /dev/null || fail 'adb is not on PATH'
if command -v sha256sum > /dev/null; then
    local_hash=$(sha256sum -- "$APK" | awk '{print $1}')
elif command -v shasum > /dev/null; then
    local_hash=$(shasum -a 256 -- "$APK" | awk '{print $1}')
else
    fail 'Need sha256sum or shasum from the existing host toolchain'
fi
[[ $(adb -s "$SERIAL" get-state | tr -d '\r') == device ]] || fail "Device not ready: $SERIAL"
installed=$(adb -s "$SERIAL" shell pm path "$PACKAGE" | tr -d '\r')
[[ "$installed" == package:* && "$installed" != *$'\n'* ]] || fail 'Expected one installed base APK, not missing/split APKs'
device_apk=${installed#package:}
[[ "$device_apk" =~ ^/data/app/[^[:space:]]+/base[.]apk$ ]] || fail "Unexpected installed APK path: $device_apk"
remote_hash=$(adb -s "$SERIAL" shell sha256sum "$device_apk" | tr -d '\r' | awk '{print $1}')
[[ "$local_hash" == "$remote_hash" ]] || fail 'Installed APK differs from supplied APK; install the intended signed artifact first'

WORK=$(mktemp -d "${TMPDIR:-/tmp}/firsty-startup.XXXXXX")
trap 'rm -rf "$WORK"' EXIT
TIMES="$WORK/times"

context() {
    local battery thermal
    if battery=$(adb -s "$SERIAL" shell dumpsys battery 2>&1); then
        printf '%s\n' "$battery" | tr -d '\r'
    else
        printf 'Battery context unavailable: %s\n' "$battery"
    fi
    if thermal=$(adb -s "$SERIAL" shell dumpsys thermalservice 2>&1); then
        printf '%s\n' "$thermal" | tr -d '\r' | awk '
            /Thermal Status:/ {print; found=1}
            END {if (!found) print "Thermal status unavailable; record manually"}'
    else
        printf 'Thermal context unavailable: %s\n' "$thermal"
    fi
}

printf 'UTC: %s\nDevice serial: %s\n' "$(date -u '+%Y-%m-%dT%H:%M:%SZ')" "$SERIAL"
printf 'Model: %s\nAPI: %s\nEmulator flag (1 means emulator): %s\n' \
    "$(adb -s "$SERIAL" shell getprop ro.product.model | tr -d '\r')" \
    "$(adb -s "$SERIAL" shell getprop ro.build.version.sdk | tr -d '\r')" \
    "$(adb -s "$SERIAL" shell getprop ro.kernel.qemu | tr -d '\r')"
printf 'APK: %s\nInstalled APK: %s\nSHA-256 (matched): %s\n' "$APK" "$device_apk" "$local_hash"
printf 'Declared build revision: %s\nVariant: %s\nDeclared compilation state: %s\n' \
    "$BUILD_REVISION" "$BUILD_VARIANT" "$COMPILATION_STATE"
printf 'Host checkout: %s\nHost status (not proof of artifact provenance):\n' "$(git rev-parse HEAD)"
git status --short
printf 'Before run:\n'
context
if [[ "$BUILD_VARIANT" == debug ]]; then
    printf 'DEBUG BUILD: smoke check only, not a release startup measurement.\n'
fi

launch=''
focus=''
total=''
launch_once() {
    launch=''
    focus=''
    total=''
    adb -s "$SERIAL" shell am force-stop "$PACKAGE" || return 1
    sleep 1 || return 1
    launch=$(adb -s "$SERIAL" shell am start-activity -W -n "$COMPONENT" 2>&1 | tr -d '\r') || return 1
    printf '%s\n' "$launch" | grep -x 'Status: ok' > /dev/null || return 1
    printf '%s\n' "$launch" | grep -x 'LaunchState: COLD' > /dev/null || return 1
    printf '%s\n' "$launch" | grep -E "$ACTIVITY_PATTERN" > /dev/null || return 1
    total=$(printf '%s\n' "$launch" | awk '/^TotalTime:/ {print $2}')
    [[ "$total" =~ ^[0-9]+$ ]] || return 1
    # API 37's "window windows" dump omits focus; it lives in "window displays".
    focus=$(adb -s "$SERIAL" shell dumpsys window displays 2>&1 | tr -d '\r') || return 1
    # Consume the full dump (no grep -q/SIGPIPE under pipefail), but log only focus lines.
    focus=$(printf '%s\n' "$focus" | awk '/mCurrentFocus=/ {print}')
    if [[ -z "$focus" ]]; then
        focus='No mCurrentFocus field in dumpsys window displays; cannot validate foreground app'
        return 1
    fi
    printf '%s\n' "$focus" | grep -E "$FOCUS_PATTERN" > /dev/null || return 1
}

# Retry update/splash interruptions only BEFORE collecting any measured samples.
ready=false
for attempt in 1 2 3 4 5; do
    if launch_once; then
        printf 'Preflight passed on attempt %s (unmeasured cold launch).\n' "$attempt"
        ready=true
        break
    fi
    printf 'Preflight attempt %s rejected:\n%s\n%s\n' "$attempt" "$launch" "$focus" >&2
done
[[ "$ready" == true ]] || fail 'Preflight failed; check installation, update transitions, lock screen, and focus'

for run in 1 2 3 4 5; do
    if ! launch_once; then
        printf 'Measured launch %s rejected:\n%s\n%s\n' "$run" "$launch" "$focus" >&2
        fail 'Run invalid; no successful summary. Resolve interruption and restart all five samples'
    fi
    printf 'run %s: %s ms\n' "$run" "$total"
    printf '%s\n' "$total" >> "$TIMES"
done
sort -n "$TIMES" | awk 'NR == 1 {min=$1} {v[NR]=$1; sum+=$1} END {
    printf "min=%s median=%s max=%s mean=%.1f ms\n", min, v[3], v[5], sum/NR
}'
printf 'After run:\n'
context
printf 'Process-cold TotalTime only; not first-interactive-frame or touch latency.\n'
