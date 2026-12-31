#!/bin/sh
# Prüft auf einem Emulator die Sicherung durch Android selbst: sichern, App löschen, neu installieren, zurückholen.
# Benutzt die eingebaute Übungsablage von Android, nichts geht zu Google. Löscht die Daten der Testfassung auf dem Emulator!
# Aufruf: sh tools/android-sicherung.sh <datei.apk> [verschluesselt|umzug|offen] [paketname]
set -eu
apk="${1:?Pfad zur APK fehlt}"
adb="${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb -e"
app="${3:-de.reiswienudel.tastatur.debug}"
case "${2:-verschluesselt}" in
    verschluesselt) how='is_encrypted=true' ;;
    umzug) how='is_device_transfer=true' ;;
    offen) how='is_encrypted=false' ;;
    *) echo "unbekannt: $2"; exit 1 ;;
esac
was_on="$($adb shell bmgr enabled)"
before="$($adb shell bmgr list transports | sed -n 's/^ *\* *//p' | tr -d '\r')"
finish() {
    $adb shell settings delete secure backup_local_transport_parameters >/dev/null
    [ -z "$before" ] || $adb shell bmgr transport "$before" >/dev/null
    case "$was_on" in *disabled*) $adb shell bmgr enable false >/dev/null ;; esac
}
trap finish EXIT
$adb shell bmgr enable true >/dev/null
$adb shell bmgr transport com.android.localtransport/.LocalTransport
$adb shell settings put secure backup_local_transport_parameters "$how"
$adb shell bmgr wipe com.android.localtransport/.LocalTransport $app >/dev/null 2>&1 || true
$adb shell bmgr backupnow $app
$adb uninstall $app
$adb install "$apk"
$adb shell bmgr restore 1 $app
