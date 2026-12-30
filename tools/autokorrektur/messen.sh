#!/bin/zsh
# Misst die Autokorrektur am Mac mit dem echten Vorschlags-Teil, ohne Gradle und ohne Handy. Dauert unter einer Minute.
# Aufruf: tools/autokorrektur/messen.sh [Wörter zum Ausprobieren ...]
# Drei Zahlen zählen: richtig verbessert, falsch verbessert, richtige Wörter kaputt gemacht. Die Finger streuen dabei ein wenig,
# bei „nachbar“ liegen sie ein Viertel in Richtung der richtigen Taste. Ohne Finger (-Dfinger=aus) kommt dasselbe heraus wie auf dem Handy, geprüft am 30.12.2026.
set -e
hier=${0:A:h}; repo=${hier:h:h}; jni=$repo/app/src/main/jni; aus=$repo/app/build/autokorrektur; mkdir -p $aus/o $aus/java
jdk=${JAVA_HOME:-/opt/homebrew/opt/openjdk@21}; [ -d $jdk/include ] || jdk=$jdk/libexec/openjdk.jdk/Contents/Home
python3 - $repo $aus/java <<'P'
import re,sys,os
repo,out=sys.argv[1:]; R=repo+'/app/src/main/java/com/android/inputmethod/'
for f,pkg in (('keyboard/ProximityInfo','keyboard'),('latin/BinaryDictionary','latin'),('latin/DicTraverseSession','latin'),('latin/utils/BinaryDictionaryUtils','latin.utils')):
    d=f'{out}/com/android/inputmethod/'+pkg.replace('.','/'); os.makedirs(d,exist_ok=True); c=f.split('/')[-1]
    n=re.findall(r'private static native [^;]+;',open(R+f+'.java').read())
    open(f'{d}/{c}.java','w').write(f'package com.android.inputmethod.{pkg};\nimport java.util.*; import com.android.inputmethod.latin.utils.*;\npublic class {c} {{\n'+'\n'.join(x.replace('private','public') for x in n)+'\n}\n')
open(f'{out}/com/android/inputmethod/latin/utils/WordInputEventForPersonalization.java','w').write('package com.android.inputmethod.latin.utils; public class WordInputEventForPersonalization { }')
P
cd $jni
for f in *.cpp $(find src -name '*.cpp'); do o=$aus/o/${f//\//_}.o; [ $o -nt $f ] || echo "$f $o"; done | xargs -P 2 -L1 sh -c '[ -z "$0" ] || [ "$0" = sh ] || clang++ -std=c++17 -O2 -w -fPIC -Isrc -I. -I'$jdk'/include -I'$jdk'/include/darwin -c $0 -o $1'
clang++ -dynamiclib -o $aus/lib.dylib $aus/o/*.o
$jdk/bin/javac -d $aus/klassen $hier/*.java $(find $aus/java -name '*.java')
m() { $jdk/bin/java -Xmx300m -XX:+UseSerialGC -Drand=0.25 -Dstreu=0.18 -Dpaare=$repo/app/src/main/assets/word_pairs/de.bin -cp $aus/klassen Messen $aus/lib.dylib $repo/app/src/main/assets/dicts/main_de.dict "$@" }
[ $# = 0 ] || m - 0.6 "$@" | cut -c1-120
m $hier/pruefen.tsv 0.6 | tee $aus/ergebnis.txt; m $hier/bleiben.tsv 0.6 | tee -a $aus/ergebnis.txt
awk '/^(tausch|nachbar|fehlt|doppelt|zuviel):/{gsub(",","");r+=$3;s+=$6;f+=$8}/^richtig:/{gsub(",","");k=$6+$8;n=$3+k}END{printf "\nTippfehler richtig verbessert %.1f %%, falsch verbessert %.1f %%, richtige Wörter kaputt %d von %d\n",100*r/(r+s+f),100*f/(r+s+f),k,n}' $aus/ergebnis.txt
# ganze Sätze mit ungenauen Fingern und dem Wort davor, wie man im Chat schreibt
python3 - $repo $aus <<'P'
import re,sys
open(sys.argv[2]+'/frei.txt','w').write(re.search(r'GERMAN = """(.*?)"""',open(sys.argv[1]+'/app/src/main/java/de/reiswienudel/tastatur/Colloquial.kt').read(),re.S)[1])
P
cat $hier/saetze.txt $hier/alltag.txt > $aus/alle.txt
$jdk/bin/java -Xmx400m -XX:+UseSerialGC -Dpaare=$repo/app/src/main/assets/word_pairs/de.bin -cp $aus/klassen Saetze $aus/lib.dylib $repo/app/src/main/assets/dicts/main_de.dict $aus/alle.txt $aus/frei.txt 0.6 0.2 0.008 2
