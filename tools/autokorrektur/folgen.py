#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""
Zählt in den deutschen Sätzen von Tatoeba (CC BY 2.0 FR), wie oft Wörter vorkommen und wie oft eins auf ein oder zwei andere folgt. In der Datei stehen nur Häufigkeiten, keine Sätze.
Aufruf: python3 -I folgen.py deu_sentences.tsv.bz2 ausgabe.bin [zurückgehalten.txt]
Mit der dritten Angabe kommt jeder fünfzigste Satz nicht in die Zählung, sondern dorthin, zum Messen. In der App steckt die Datei ohne diese Angabe.

Aufbau, alles big-endian: "RWP2"; alle Wörter (int); Zahl der Wörter (int), je Wort Länge (byte) und UTF-8, sortiert; je Wort: wie oft (int), wie oft etwas darauf folgt (int);
Zahl der Folgen zu zweit (int), je Folge davor << 16 | Wort (int, sortiert), dann je 12 * log2(Anzahl) (byte);
Zahl der Folgen zu dritt (int), je Folge die Nummer der ersten beiden in der Liste darüber (int, sortiert), das dritte Wort (short), dann je 12 * log2(Anzahl) (byte);
32 mal 32 Bytes für die Buchstaben, siehe unten.
Wort 0 ist der Satzanfang "^", 1 ein Komma, 2 "?" steht für alle seltenen Wörter; danach sortiert.
"""
import bz2, collections, math, re, struct, sys, zlib
WORD = re.compile(r"[^\W\d_]+(?:['’-][^\W\d_]+)*"); PART = re.compile(r"[^.!?:;,„“”\"()–—]+")
NAMES = {"Tom", "Toms", "Maria", "Marias", "Mary", "Marys", "Johannes"}  # Beispielnamen, die in jedem achten Satz stehen
src, out = sys.argv[1:3]; MIN2, MIN3 = 2, 3; held = []
parts = []; words = collections.Counter()
for line in bz2.open(src, "rt", encoding="utf-8"):
    number, _, text = line.rstrip("\n").split("\t"); end = 0
    if len(sys.argv) > 3 and zlib.crc32(number.encode()) % 50 == 0: held.append(text); continue
    for m in PART.finditer(text):
        before = "," if m.start() and text[end:m.start()] == "," else "^"; end = m.end()
        w = ["?" if x in NAMES else sys.intern(x.replace("’", "'")) for x in WORD.findall(m[0])]
        if w: parts.append((before, w)); words.update(w[1:] if before == "^" else w)
del words["?"]
keep = [w for w, n in words.items() if n >= 3 and len(w.encode()) < 100]
keep = ["^", ",", "?"] + sorted((w for w, _ in sorted(((w, words[w]) for w in keep), key=lambda x: -x[1])[:65000]), key=lambda w: w.encode())
number = {w: i for i, w in enumerate(keep)}; count = [0] * len(keep); follow = [0] * len(keep)
two, three = collections.Counter(), collections.Counter(); total = 0
for before, w in parts:
    a, b = -1, number[before]
    for i, x in enumerate(w):
        if i == 0 and before == "^":  # am Satzanfang ist alles groß, es zählt die Schreibweise, die das Wort sonst hat
            k = x[0].lower() + x[1:]
            if words[k] > words[x]: x = k
        c = number.get(x, 2); count[c] += 1; total += 1; follow[b] += 1; two[b << 16 | c] += 1
        if a >= 0: three[(a << 32) | (b << 16) | c] += 1
        a, b = b, c
T3 = {k: n for k, n in three.items() if n >= MIN3 and k & 0xffff != 2}
need = {k >> 16 for k in T3}
T2 = sorted(k for k, n in two.items() if n >= MIN2 and k & 0xffff != 2 or k in need)
at = {k: i for i, k in enumerate(T2)}; K3 = sorted((at[k >> 16], k & 0xffff, n) for k, n in T3.items())
log = lambda n: min(255, round(12 * math.log2(n)))
with open(out, "wb") as f:
    f.write(b"RWP2" + struct.pack(">ii", total, len(keep)))
    for w in keep: e = w.encode(); f.write(bytes([len(e)]) + e)
    f.write(struct.pack(f">{len(keep)}i", *count) + struct.pack(f">{len(keep)}i", *follow))
    f.write(struct.pack(">i", len(T2)) + struct.pack(f">{len(T2)}I", *T2) + bytes(log(two[k]) for k in T2))
    f.write(struct.pack(">i", len(K3)) + struct.pack(f">{len(K3)}i", *(k[0] for k in K3)) + struct.pack(f">{len(K3)}H", *(k[1] for k in K3)) + bytes(log(k[2]) for k in K3))
# wie üblich ein Buchstabe nach dem anderen ist, a bis z, ä, ö, ü, 30 ist der Anfang und 31 das Ende des Worts: 16 * -ln(Anteil), je ein byte
pos = {c: i for i, c in enumerate("abcdefghijklmnopqrstuvwxyzäöü")}; letters = [[1.0] * 32 for _ in range(32)]
for w, n in zip(keep[3:], count[3:]):
    k = w.lower().replace("ß", "ss")
    if all(c in pos for c in k):
        b = 30
        for c in [pos[c] for c in k] + [31]: letters[b][c] += math.log(2 + n); b = c
with open(out, "ab") as f:
    for row in letters: f.write(bytes(min(255, round(-16 * math.log(x / sum(row)))) for x in row))
print(f"{total} Wörter, {len(keep)} verschiedene, {len(T2)} zu zweit, {len(K3)} zu dritt")
if held: open(sys.argv[3], "w", encoding="utf-8").write("\n".join(held))
