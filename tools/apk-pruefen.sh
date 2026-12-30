#!/bin/sh
# Prüft am fertigen Paket, was die App darf und was in ihr steckt. Aufruf: sh tools/apk-pruefen.sh <datei.apk>
set -eu
apk="${1:?Pfad zur APK fehlt}"
tool="$(ls -d "${ANDROID_HOME:-$HOME/Library/Android/sdk}"/build-tools/* | sort -V | tail -1)/aapt2"
wrong=0
echo "Berechtigungen im Paket:"
"$tool" dump permissions "$apk"
if "$tool" dump permissions "$apk" | grep '^uses-permission' | grep -v -e 'DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION' -e 'permission.VIBRATE' -e 'permission.READ_USER_DICTIONARY' -e 'permission.WRITE_USER_DICTIONARY' -e 'permission.READ_CONTACTS'; then
    echo "FEHLER: Berechtigung gefunden"
    wrong=1
fi
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
unzip -q "$apk" 'classes*.dex' 'resources.arsc' 'lib/*' 'assets/*' -d "$work"
echo "C++-Bibliotheken im Paket (erwartet: libjni_latinime.so aus unserem Bau und eine von AndroidX):"
find "$work/lib" -name '*.so' | sed "s#$work/##" | sort
if find "$work" -name '*google*' | grep .; then echo "FEHLER: Bibliothek von Google"; wrong=1; fi
for word in Lorg/fossify/ simplemobiletools GestureDataGathering jni_latinimegoogle Ljava/net/HttpURLConnection codeberg.org/Helium314/aosp-dictionaries/raw; do
    if strings "$work"/classes*.dex | grep -q "$word"; then echo "FEHLER: $word im Code"; wrong=1; fi
done
echo "Wo der Name der Vorlage noch vorkommt (erwartet: nur Herkunft und Lizenz):"
strings "$work"/classes*.dex "$work/resources.arsc" | grep -i 'heliboard' | sort -u | cut -c1-200 || true
exit $wrong
