#!/usr/bin/env bash
# Build (or take) an APK, install it on the one connected device or emulator, start it and say what to try.
set -euo pipefail

usage() {
    cat <<'USAGE'
Usage: scripts/review.sh [--apk PATH] [--dry-run] [--help]

  --apk PATH   install this APK and do not build (no JDK or SDK platform needed, only adb)
  --dry-run    print the commands without building, installing or calling adb
  --help       show this

Checks the JDK, the SDK and that exactly one device is connected, builds the fake debug APK, asks before
installing it, starts the app and lists five things to try. A build writes Gradle's usual output and caches.
The install replaces a copy of the app signed with the same key and keeps its data. Nothing is uninstalled.
USAGE
}

apk=""
dry=0
while [ $# -gt 0 ]; do
    case "$1" in
        --apk)
            [ $# -ge 2 ] || { echo "--apk needs a path" >&2; exit 2; }
            apk=$2
            shift 2
            ;;
        --dry-run) dry=1; shift ;;
        -h | --help) usage; exit 0 ;;
        *) echo "Unknown argument: $1" >&2; usage >&2; exit 2 ;;
    esac
done

# A relative --apk path is read from where the caller stands.
if [ -n "$apk" ]; then
    case "$apk" in /*) ;; *) apk="$PWD/$apk" ;; esac
fi
cd "$(dirname "$0")/.."

# Print a command, then run it unless this is a dry run.
run() {
    printf '+'
    printf ' %q' "$@"
    printf '\n'
    [ "$dry" -eq 1 ] || "$@"
}

# A failed check stops a real run; a dry run reports it and goes on.
fail() {
    echo "$1" >&2
    [ "$dry" -eq 1 ] || exit 1
}

sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
if [ -z "$sdk" ] && [ -f local.properties ]; then
    sdk=$(sed -n 's/^sdk\.dir=//p' local.properties)
fi

adb=""
if [ -n "$sdk" ] && [ -x "$sdk/platform-tools/adb" ]; then
    adb="$sdk/platform-tools/adb"
elif command -v adb >/dev/null 2>&1; then
    adb=$(command -v adb)
else
    fail "adb not found. Set ANDROID_HOME to your Android SDK."
    adb=adb
fi

if [ -z "$apk" ]; then
    java=java
    if [ -n "${JAVA_HOME:-}" ]; then java="$JAVA_HOME/bin/java"; fi
    echo "+ $java -version"
    # 'version "17.0.2"' gives 17.
    major=$("$java" -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p' | head -n 1) || major=""
    if [ -z "$major" ] || [ "$major" -lt 17 ]; then
        fail "JDK 17 or newer is needed. Set JAVA_HOME."
    else
        echo "JDK $major"
    fi

    if [ -z "$sdk" ] || [ ! -d "$sdk/platforms" ]; then
        fail "Android SDK not found. Set ANDROID_HOME, or sdk.dir in local.properties."
    elif ! compgen -G "$sdk/platforms/android-37*" >/dev/null; then
        fail "SDK platform 37 is not installed in $sdk."
    else
        echo "Android SDK $sdk"
    fi
elif [ ! -f "$apk" ]; then
    fail "No such APK: $apk"
fi

serial="SERIAL"
if [ "$dry" -eq 1 ]; then
    run "$adb" devices
    echo "Dry run: not looking for a device."
else
    echo "+ $adb devices"
    listing=$("$adb" devices)
    echo "$listing"
    ready=$(echo "$listing" | awk -F'\t' '$2 == "device" { print $1 }')
    count=$(echo "$ready" | grep -c . || true)
    [ "$count" -eq 1 ] || fail "Need exactly one device or emulator in state 'device', found $count."
    serial=$ready
fi

if [ -z "$apk" ]; then
    run ./gradlew :app:assembleFakeDebug
    apk="$PWD/app/build/outputs/apk/fake/debug/app-fake-debug.apk"
fi

if [ "$dry" -eq 0 ]; then
    printf 'Install %s on %s? [y/N] ' "$apk" "$serial"
    answer=""
    read -r answer || true
    case "$answer" in
        y | Y | yes) ;;
        *) echo "Nothing installed."; exit 0 ;;
    esac
fi

if ! run "$adb" -s "$serial" install -r "$apk"; then
    echo "Install failed. If it names a signature mismatch, a copy signed with another key is installed:" >&2
    echo "uninstalling it (which deletes its data) is your call." >&2
    exit 1
fi
app=io.github.darkpandawarrior.threatwatch
run "$adb" -s "$serial" shell am start -n "$app/.MainActivity"

cat <<NEXT

Five things to try. They expect a fake build: a live one has no built-in server and no seeded data.

1. Allow notifications, then Debug, Tools, "Fire seeded push locally", and tap the notification.
   core/data/src/main/kotlin/io/github/darkpandawarrior/threatwatch/core/data/push/AlertNotifier.kt
2. Open a story marked TLP AMBER or RED and take a screenshot: it is blocked.
   core/security/src/main/kotlin/io/github/darkpandawarrior/threatwatch/core/security/SecurityPolicy.kt
3. Debug, Tools, "Expire token now", then pull to refresh: a 401, one refresh, and the request succeeds.
   core/network/src/main/kotlin/io/github/darkpandawarrior/threatwatch/core/network/auth/SessionManager.kt
4. Debug, Tools, failure mode Offline, "Every request", then refresh the feed: the saved stories under a banner.
   Set it back to None afterwards.
   core/network-fake/src/main/kotlin/io/github/darkpandawarrior/threatwatch/core/networkfake/FakeDispatcher.kt
5. Send a link with ids that are not UUIDs. The app opens and goes to no alert:
   $adb -s $serial shell am start -a android.intent.action.VIEW -d threatwatch://alerts/not-a-uuid/nope $app
   core/data/src/main/kotlin/io/github/darkpandawarrior/threatwatch/core/data/push/AlertLinks.kt
NEXT
