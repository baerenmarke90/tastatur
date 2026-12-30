#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""
Zählt Wörter und Wortpaare in den deutschen Sätzen von Tatoeba (CC BY 2.0 FR) und schreibt nur die Häufigkeiten in eine kleine Datei, keine Sätze.
Aufruf: python3 -I paare.py deu_sentences.tsv.bz2 ausgabe.bin [zurückgehalten.txt]
Mit der dritten Angabe kommt jeder fünfzigste Satz nicht in die Zählung, sondern dorthin, zum Messen.

Aufbau, alles big-endian: "RWP1", Wörter insgesamt (int), Zahl der Wörter (int), je Wort Länge (byte) und UTF-8, sortiert; ihre Anzahl (je int);
dasselbe für die Wörter davor, klein geschrieben, "^" ist der Satzanfang, "," ein Komma; Zahl der Paare (int), je Paar davor << 16 | Wort (int, sortiert), dann je Paar 12 * log2(Anzahl) (byte)
"""
import bz2, collections, math, re, struct, sys, zlib

WORD = re.compile(r"[^\W\d_]+(?:['’-][^\W\d_]+)*")
NAMES = {"Tom", "Toms", "Maria", "Marias", "Mary", "Marys", "Johannes"}  # Beispielnamen, die in jedem achten Satz stehen
MIN_WORD, MIN_BEFORE, MIN_PAIR = 4, 20, 3

words, before, pairs = collections.Counter(), collections.Counter(), collections.Counter()
held = []
for line in bz2.open(sys.argv[1], "rt", encoding="utf-8"):
    number, language, text = line.rstrip("\n").split("\t")
    if language != "deu": continue
    if len(sys.argv) > 3 and zlib.crc32(number.encode()) % 50 == 0:
        held.append(text); continue
    end = 0
    for match in re.finditer(r"[^.!?:;,„“”\"()–—]+", text):
        part, gap, end = match[0], text[end:match.start()], match.end()
        last = "^" if match.start() == 0 else "," if gap == "," else None  # nach einem Komma zählt nur das Komma, nach anderen Zeichen nichts
        for word in WORD.findall(part):
            word = word.replace("’", "'")
            if word in NAMES: last = None; continue
            first = last == "^"
            if first and word[0].isupper() and len(word) > 1: pass  # am Satzanfang ist alles groß, das sagt nichts über die Schreibweise
            else: words[word] += 1
            if last is not None: before[last] += 1; pairs[last, word] += 1
            last = word.lower()
total = sum(words.values())
W = sorted((w for w, n in words.items() if n >= MIN_WORD and len(w.encode()) < 100), key=lambda w: w.encode())
B = sorted((w for w, n in before.items() if n >= MIN_BEFORE and len(w.encode()) < 100), key=lambda w: w.encode())
assert len(W) < 65536 and len(B) < 65536
iw, ib = {w: i for i, w in enumerate(W)}, {w: i for i, w in enumerate(B)}
# am Satzanfang zählt die Schreibweise, die das Wort sonst hat
usual = {}
for w in W:
    k = w.lower()
    if k not in usual or words[w] > words[usual[k]]: usual[k] = w
found = collections.Counter()
for (b, w), n in pairs.items():
    if b == "^": w = usual.get(w.lower(), w)
    if b in ib and w in iw: found[ib[b] << 16 | iw[w]] += n
P = sorted(k for k, n in found.items() if n >= MIN_PAIR)
with open(sys.argv[2], "wb") as f:
    f.write(b"RWP1" + struct.pack(">i", total))
    for names, counts in ((W, words), (B, before)):
        f.write(struct.pack(">i", len(names)))
        for w in names: e = w.encode(); f.write(bytes([len(e)]) + e)
        f.write(struct.pack(f">{len(names)}i", *(counts[w] for w in names)))
    f.write(struct.pack(">i", len(P)) + struct.pack(f">{len(P)}I", *P) + bytes(min(255, round(12 * math.log2(found[k]))) for k in P))
if len(sys.argv) > 3: open(sys.argv[3], "w").write("\n".join(held))
print(f"{total} Wörter, {len(W)} verschiedene, {len(B)} davor, {len(P)} Paare, {len(held)} Sätze zurückgehalten")
