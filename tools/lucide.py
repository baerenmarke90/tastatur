#!/usr/bin/env python3
"""Holt Symbole direkt von Lucide (ISC) und macht Android-Bilder daraus. Aufruf: python3 tools/lucide.py [name ...]"""
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

VERSION = "1.96.0"
NAMES = """arrow-left book-open check globe info keyboard list-checks lock palette settings sliders-horizontal text-align-start triangle-exclamation-point
wifi-off wrench external-link plus face-slightly-smiling trash""".split()
SVG = "{http://www.w3.org/2000/svg}"


def path(node):
    n = {k: float(v) for k, v in node.attrib.items() if re.fullmatch(r"-?[\d.]+", v)}
    kind = node.tag.replace(SVG, "")
    if kind == "path":
        return node.attrib["d"]
    if kind == "line":
        return "M{x1:g} {y1:g}L{x2:g} {y2:g}".format(**n)
    if kind == "circle":
        return "M{0:g} {1:g}a{2:g} {2:g} 0 1 0 {3:g} 0a{2:g} {2:g} 0 1 0 -{3:g} 0".format(n["cx"] - n["r"], n["cy"], n["r"], 2 * n["r"])
    if kind == "rect":
        r = n.get("rx", n.get("ry", 0))
        w, h = n["width"] - 2 * r, n["height"] - 2 * r
        return "M{0:g} {1:g}h{w:g}a{r:g} {r:g} 0 0 1 {r:g} {r:g}v{h:g}a{r:g} {r:g} 0 0 1 -{r:g} {r:g}h-{w:g}a{r:g} {r:g} 0 0 1 -{r:g} -{r:g}v-{h:g}a{r:g} {r:g} 0 0 1 {r:g} -{r:g}z".format(
            n["x"] + r, n["y"], w=w, h=h, r=r)
    raise ValueError(kind)


for name in sys.argv[1:] or NAMES:
    url = f"https://raw.githubusercontent.com/lucide-icons/lucide/{VERSION}/icons/{name}.svg"
    root = ET.fromstring(subprocess.run(["curl", "-sfL", "-m", "20", url], check=True, capture_output=True).stdout)
    lines = "".join(
        f'    <path android:pathData="{path(n)}" android:strokeColor="#000" android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round" />\n'
        for n in root)
    with open(f"app/src/main/res/drawable/lucide_{name.replace('-', '_')}.xml", "w") as f:
        f.write(f'<?xml version="1.0" encoding="utf-8"?>\n<!-- Lucide {VERSION} "{name}", ISC. Erzeugt von tools/lucide.py. -->\n'
                '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp"\n'
                f'    android:viewportWidth="24" android:viewportHeight="24">\n{lines}</vector>\n')
    print(name)
