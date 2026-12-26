#!/usr/bin/env bash
# Installs the APK on a running emulator, walks through the main screens, saves screenshots
# and fails if the app crashes. Usage: smoke-test.sh <apk> <out-dir>
set -uo pipefail
apk="$1"; out="$2"; pkg=io.github.akrishna87.sievr
mkdir -p "$out"
adb wait-for-device
adb install -r "$apk" || exit 1
adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS || true
# The emulator's Pixel Launcher often freezes on CI machines and its pop-up covers the app. Hide system error
# pop-ups; Sievr's own crashes and freezes are still caught from the log at the end.
adb shell settings put global hide_error_dialogs 1
adb logcat -c
adb shell am start -n $pkg/.MainActivity

shot() { sleep "${2:-3}"; adb exec-out screencap -p > "$out/$1.png"; }
crashed() { adb logcat -d | grep -E "FATAL EXCEPTION|AndroidRuntime: .*$pkg" >/dev/null; }
# Taps the centre of the Nth (default first) view whose text or content description is $1.
tap() {
  dismiss_anr
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  local xml; xml=$(adb shell cat /sdcard/ui.xml)
  local b; b=$(echo "$xml" | grep -o "<node[^>]*\(text\|content-desc\)=\"$1\"[^>]*" | sed -n "${2:-1}p" | grep -o 'bounds="[^"]*"' | head -1)
  if [ -z "$b" ]; then echo "  (no '$1' on screen)"; return 1; fi
  read -r x1 y1 x2 y2 <<<"$(echo "$b" | grep -o '[0-9]\+' | tr '\n' ' ')"
  adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
}

# The emulator's own apps (e.g. Pixel Launcher) sometimes stop responding on slow CI machines; tap "Wait".
dismiss_anr() {
  for _ in 1 2 3; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    local xml; xml=$(adb shell cat /sdcard/ui.xml)
    echo "$xml" | grep -q "isn.t responding" || return 0
    # Name the frozen app, and say so loudly if it's ours.
    local who; who=$(echo "$xml" | grep -o 'text="[^"]*isn.t responding"' | head -1)
    echo "  (dismissing a box: $who)"
    case "$who" in *Sievr*) adb logcat -d | grep -E -A25 "ANR in $pkg" | head -40 ;; esac
    local b; b=$(echo "$xml" | grep -o '<node[^>]*text="Wait"[^>]*' | head -1 | grep -o 'bounds="[^"]*"')
    [ -z "$b" ] && { adb shell input keyevent 4; sleep 2; continue; }
    read -r x1 y1 x2 y2 <<<"$(echo "$b" | grep -o '[0-9]\+' | tr '\n' ' ')"
    adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2)); sleep 2
  done
}

shot 01-welcome 8
tap "I understand"; tap "Allow" || true
# The market data download can take a little while on an emulator.
for i in $(seq 1 30); do
  # A frozen system app can cover the welcome box, so clear it and accept again if the box is still there.
  dismiss_anr
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml | grep -q "Closing data for" && break
  adb shell cat /sdcard/ui.xml | grep -q "I understand" && { tap "I understand"; sleep 1; tap "Allow" || true; }
  sleep 3
done
if ! adb shell cat /sdcard/ui.xml | grep -q "Closing data for"; then
  shot 02-market-missing 1
  echo "=== The Market tab never showed its data; failing so this build isn't published untested ==="
  exit 1
fi
shot 02-market 2
for tab in Screens Watchlist Portfolio More; do
  tap "$tab" && shot "03-$(echo $tab | tr A-Z a-z)" 3
done
tap Portfolio; sleep 2; tap "Mutual funds" && sleep 8 && shot 03-mutual-funds-tab 1 && tap "Add fund" && sleep 2 && adb shell input text "parag%sflexi%sdirect" && shot 03-mutual-funds 4
adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1
tap Screens; sleep 2; tap "Magic Formula" && shot 04-magic-formula 4
tap "Back"; sleep 1; tap Market; sleep 2
tap "Search stocks" && sleep 2 && adb shell input text "RELIANCE" && sleep 2 && tap "RELIANCE" 2 && shot 05-stock 4

# App lock: set a PIN, turn the lock on (it must ask at once), unlock, leave, and come back to a locked app.
locked_screen() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml | grep -qE "Sievr is locked|Unlock Sievr"
}
enter_pin() { sleep 3; adb shell input text 1234; adb shell input keyevent 66; sleep 4; }
# Taps the switch on the same row as the text "App lock", scrolling Settings until it shows.
tap_lock_switch() {
  for _ in 1 2 3 4 5 6 7 8; do
    dismiss_anr
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    local xy; xy=$(adb shell cat /sdcard/ui.xml | python3 -c '
import re, sys
nodes = re.findall(r"<node [^>]*>", sys.stdin.read())
box = lambda n: [int(v) for v in re.findall(r"\d+", re.search(r"bounds=\"([^\"]*)\"", n).group(1))]
label = [box(n) for n in nodes if "text=\"App lock\"" in n]
switches = [box(n) for n in nodes if "checkable=\"true\"" in n]
if label and switches:
    y = label[0][1]
    s = min(switches, key=lambda b: abs((b[1] + b[3]) / 2 - y))
    if abs((s[1] + s[3]) / 2 - y) < 200: print((s[0] + s[2]) // 2, (s[1] + s[3]) // 2)
')
    if [ -n "$xy" ]; then adb shell input tap $xy; return 0; fi
    adb shell input swipe 540 1700 540 900 300; sleep 2
  done
  return 1
}
adb shell am force-stop $pkg
adb shell locksettings set-pin 1234
adb shell am start -n $pkg/.MainActivity; sleep 8
tap More; sleep 2; tap Settings; sleep 2
tap_lock_switch || { shot 06-no-lock-switch 1; echo "=== Couldn't find the App lock switch ==="; exit 1; }
sleep 3
locked_screen || { shot 06-lock-missing 1; echo "=== Turning on App lock didn't ask to unlock ==="; exit 1; }
shot 06-lock-prompt 1
enter_pin
locked_screen && { shot 06-still-locked 1; echo "=== The PIN didn't unlock the app ==="; exit 1; }
adb shell input keyevent 3; sleep 9
adb shell am start -n $pkg/.MainActivity; sleep 5
locked_screen || { shot 07-not-locked 1; echo "=== The app didn't lock again after being left ==="; exit 1; }
shot 07-locked-again 1
enter_pin
locked_screen && { echo "=== The PIN didn't unlock the app the second time ==="; exit 1; }
echo "App lock: asked, unlocked, locked again."

if crashed; then
  echo "=== The app crashed ==="
  adb logcat -d | grep -A40 "FATAL EXCEPTION" | head -80
  exit 1
fi
if adb logcat -d | grep -q "ANR in $pkg"; then
  echo "=== The app stopped responding ==="
  adb logcat -d | grep -A40 "ANR in $pkg" | head -60
  exit 1
fi
echo "No crashes. Screens saved to $out"
