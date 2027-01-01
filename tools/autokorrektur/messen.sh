#!/bin/zsh
# Misst die Autokorrektur am Mac mit dem echten Wörterbuch-Teil, ohne Gradle und ohne Handy. Dauert rund eine Minute.
# Aufruf: tools/autokorrektur/messen.sh deu_sentences.tsv.bz2 [Wörter zum Ausprobieren, mit Komma getrennt]
# Die Sätze sind von Tatoeba (downloads.tatoeba.org, CC BY 2.0 FR). Jeder fünfzigste wird nicht mitgezählt, sondern zum Messen zurückgehalten.
# Neue Werte suchen: Neu … stell, siehe Neu.java. Danach gehören sie in Decision.kt und Meant.kt.
set -e; [ -f "$1" ] || { echo "Satzdatei fehlt, siehe oben"; exit 1; }; quelle=${1:A}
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
rm -rf $aus/klassen; $jdk/bin/javac -d $aus/klassen $hier/*.java $(find $aus/java -name '*.java')
[ -f $aus/folgen.bin ] && [ $aus/folgen.bin -nt $hier/folgen.py ] || python3 -I $hier/folgen.py $quelle $aus/folgen.bin $aus/saetze.txt
lauf() { $jdk/bin/java -Xmx1200m -cp $aus/klassen $1 $aus/lib.dylib $repo/app/src/main/assets/dicts/main_de.dict $aus/folgen.bin $hier/werte.txt "${@:2}" }
[ -z "$2" ] || { lauf Zeig $2; exit; }
lauf Neu satz $aus/saetze.txt 8000 9300 0.15,0.2,0.26
lauf Neu liste $hier/pruefen.tsv $hier/bleiben.tsv
