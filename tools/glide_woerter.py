#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Zieht aus den mitgelieferten Wörterbüchern die häufigsten Wörter fürs Wischen (Glide.kt), damit das Gerät sie nicht selbst suchen muss.
Aufruf im Projektordner: python3 tools/glide_woerter.py. Nötig nach jeder Änderung an assets/dicts."""
import glob, hashlib, os, struct, unicodedata

MAX_WORDS, VERSION = 80_000, 1  # wie in Glide.kt
OUT = "app/src/main/assets/glide"


def words(data):
    """Wörterbuch von Android, Fassung 2: Wort und Häufigkeit."""
    assert data[:4] == b"\x9b\xc1\x3a\xfe"
    size = struct.unpack(">I", data[8:12])[0]

    def char(i):
        c = data[i]
        if c >= 0x20: return c, i + 1
        if c == 0x1F: return -1, i + 1
        return (c << 16) | (data[i + 1] << 8) | data[i + 2], i + 3

    i, texts, current = 12, [], []
    while i < size:
        c, i = char(i)
        if c == -1:
            texts.append("".join(map(chr, current)))
            current = []
        else:
            current.append(c)
    table = dict(zip(texts[::2], texts[1::2])).get("codePointTable")
    todo = [(size, "")]
    while todo:
        at, start = todo.pop()
        count = data[at]
        at += 1
        if count & 0x80:
            count = ((count & 0x7F) << 8) | data[at]
            at += 1
        for _ in range(count):
            flags = data[at]
            at += 1
            word = start
            while True:
                c, at = char(at)
                if c == -1: break
                if table and 0x20 <= c < 0x20 + len(table): c = ord(table[c - 0x20])
                word += chr(c)
                if not flags & 0x20: break
            if flags & 0x10:
                yield word, data[at]
                at += 1
            width = flags >> 6
            if width:
                todo.append((at + int.from_bytes(data[at:at + width], "big"), word))
                at += width
            if flags & 0x08: at += int.from_bytes(data[at:at + 2], "big")
            while flags & 0x04:
                pair = data[at]
                at += 1 + ((pair >> 4) & 3)
                if not pair & 0x80: break


def can_be_swiped(word):
    letters = 0
    for c in unicodedata.normalize("NFD", word.lower().replace("ß", "ss")):
        if "a" <= c <= "z": letters += 1
        elif c not in "'’-" and unicodedata.category(c) != "Mn": return False
    return letters > 0


os.makedirs(OUT, exist_ok=True)
for old in glob.glob(OUT + "/*.txt"): os.remove(old)
for path in sorted(glob.glob("app/src/main/assets/dicts/main_*.dict")):
    data = open(path, "rb").read()
    best = sorted(((w, f) for w, f in words(data) if f > 0 and can_be_swiped(w)), key=lambda e: (-e[1], e[0]))[:MAX_WORDS]
    name = f"{VERSION}-{MAX_WORDS}-{hashlib.sha256(data).hexdigest()}.txt"
    open(f"{OUT}/{name}", "w").writelines(f"{w}\t{f}\n" for w, f in best)
    print(path, len(best), "Wörter,", os.path.getsize(f"{OUT}/{name}") // 1000, "kB")
