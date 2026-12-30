#!/bin/sh
# Bewegt das Gelenk eines faltbaren Emulators für DeviceTest#Falten_mitten_im_Wort. Aufruf: sh tools/falten.sh [Seriennummer]
adb="${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb -s ${1:-emulator-5554}"
app=de.reiswienudel.tastatur.debug
$adb shell settings delete global tastatur_falten >/dev/null
$adb shell am instrument -w -e falten ja -e class de.reiswienudel.tastatur.DeviceTest#Falten_mitten_im_Wort $app.test/androidx.test.runner.AndroidJUnitRunner &
test=$!
last=
while kill -0 $test 2>/dev/null; do
    now="$($adb shell settings get global tastatur_falten | tr -d '\r')"
    if [ "$now" != "$last" ]; then
        case "$now" in zu) $adb emu fold >/dev/null ;; auf) $adb emu unfold >/dev/null ;; esac
        last="$now"
    fi
    sleep 0.3
done
$adb emu unfold >/dev/null
$adb shell settings delete global tastatur_falten >/dev/null
