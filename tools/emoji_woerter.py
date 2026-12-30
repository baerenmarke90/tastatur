#!/usr/bin/env python3
"""Macht aus den Emoji-Namen von Unicode (CLDR, Unicode License v3) die Listen für die Suche.
Aufruf: python3 -I tools/emoji_woerter.py <Ordner mit annotations/ und annotationsDerived/>"""
import sys
import unicodedata
import xml.etree.ElementTree as ET

source = sys.argv[1]
plain = lambda s: s.replace("\ufe0f", "")
emojis = []  # in der Reihenfolge der App, ohne Hauttöne
for part in "SMILEYS_AND_EMOTION PEOPLE_AND_BODY ANIMALS_AND_NATURE FOOD_AND_DRINK TRAVEL_AND_PLACES ACTIVITIES OBJECTS SYMBOLS FLAGS".split():
    with open(f"app/src/main/assets/emoji/{part}.txt", encoding="utf-8") as f:
        emojis += [group.split()[0] for line in f for group in line.strip().split("|") if group.strip()]

for language in "de", "en":
    names, words = {}, {}
    for folder in "annotations", "annotationsDerived":
        for node in ET.parse(f"{source}/{folder}/{language}.xml").getroot().iter("annotation"):
            cp, text = plain(node.attrib["cp"]), unicodedata.normalize("NFC", node.text or "")
            if node.attrib.get("type") == "tts":
                names[cp] = text.strip()
            else:
                words[cp] = [w.strip() for w in text.split("|")]
    lines, missing = [], []
    for emoji in emojis:
        name = names.get(plain(emoji))
        if not name:
            missing.append(emoji)
            continue
        rest = [w for w in dict.fromkeys(words.get(plain(emoji), [])) if w and w.lower() != name.lower()]
        lines.append("\t".join([emoji, name, "|".join(rest)]))
    with open(f"app/src/main/assets/emoji_words/{language}.txt", "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print(language, len(lines), "Emojis,", "ohne Namen:", len(missing), " ".join(missing[:20]))
