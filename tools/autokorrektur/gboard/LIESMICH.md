# Vergleich mit Gboard

Beide Tastaturen bekommen im Emulator dieselben Fingertipps, gleich weit neben der Mitte der Taste. Gemessen wird, was am Ende im Textfeld steht.

1. Emulator mit dem Abbild `system-images;android-36;google_apis;arm64-v8a` (Gboard ist dabei), Anzeige 1080x2400 bei 420 dpi, Sprache Deutsch. In Gboard die Belegung „Deutsch“ mit Umlauten wählen und mit „Fertig“ bestätigen.
2. Testfassung aufspielen, sie bringt die Textfelder mit. Vor jeder Messung `pm clear`, sonst zählt Gelerntes mit.
3. `Tippen.java` mit `javac` und `d8` zu `tippen.dex` übersetzen, in den Arbeitsordner.
4. `python3 -I saetze.py sätze.txt 200 0.24 0.008 a` erzeugt `a.txt` (Tipps) und `a.json` (gemeinte Wörter). Mit `0.0001 0` sind alle Tipps genau.
5. `mess.sh gboard a 0 50 95 ist_gboard.txt`, dann `mess.sh wir …` oder `mess.sh store …`, danach `python3 -I werten.py a.json ist_gboard.txt 40`.

Der Mac darf nebenher nichts anderes tun. Am 01.01.2027 blieb der ganze Emulator stehen, weil gleichzeitig gebaut wurde, und ganze Blöcke fehlten.
