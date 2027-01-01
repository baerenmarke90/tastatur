#!/bin/zsh
# mess.sh gboard|wir datei von bis pause ziel : tippt in Blöcken zu 25 Sätzen, hängt den Text an
export ANDROID_SERIAL=emulator-5580; A=~/Library/Android/sdk/platform-tools/adb; H=${0:A:h}
[ -f tippen.dex ] || { echo "erst Tippen.java übersetzen, siehe LIESMICH.md"; exit 2; }; $A push tippen.dex /data/local/tmp/tippen.dex >/dev/null
case $1 in gboard) I=com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME;; store) I=de.reiswienudel.tastatur/.KeyboardService;; *) I=de.reiswienudel.tastatur.debug/de.reiswienudel.tastatur.KeyboardService;; esac
$A push $H/${1/store/wir}.plaetze /data/local/tmp/p.txt >/dev/null; $A push $2.txt /data/local/tmp/$2.txt >/dev/null; $A shell "ime set $I >/dev/null"; sleep 1; [ "$($A shell settings get secure default_input_method | tr -d "\r")" = "$I" ] || { echo "falsche Tastatur"; exit 3; }; v=$3
while [ $v -lt $4 ]; do b=$((v+25)); [ $b -gt $4 ] && b=$4
 $A shell "am start --activity-clear-task -n de.reiswienudel.tastatur.debug/de.reiswienudel.tastatur.FieldsActivity --es feld text >/dev/null"; sleep 2; $A shell input tap 500 395; sleep 2
 $A shell "CLASSPATH=/data/local/tmp/tippen.dex app_process /data/local/tmp Tippen /data/local/tmp/p.txt /data/local/tmp/$2.txt $v $b $5"; sleep 1
 $A shell 'uiautomator dump /sdcard/u.xml >/dev/null; cat /sdcard/u.xml' > dump.xml
 python3 -I -c "
import re,html,sys
t=next(html.unescape(m[1]) for m in re.finditer(r'text=\"([^\"]*)\"',open('dump.xml',encoding='utf-8').read()) if '&#10;' in m[1])
z=t.split('\n'); n=$b-$v; z=(z+['']*n)[:n]; open('$6','a',encoding='utf-8').write('\n'.join(z)+'\n')"
 v=$b; done
