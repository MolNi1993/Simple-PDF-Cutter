#!/usr/bin/env python3
"""Erzeugt das adaptive App-Symbol (Vektor) und eine SVG-/PNG-Vorschau.

Motiv: aufgeschlagene Doppelseite, die an der gestrichelten Schnittlinie von einer
Schere in zwei Einzelseiten geteilt wird.
Aufruf: python3 tools/gen_icon.py <projektordner>
"""
import os
import sys

root = sys.argv[1] if len(sys.argv) > 1 else "."
res = os.path.join(root, "app/src/main/res")

GRAD_A = "#1B2A7A"   # Indigo
GRAD_B = "#0E8FC9"   # Himmelblau
AMBER = "#FFB300"
PAGE = "#FFFFFF"
LINE = "#C5CBEA"
SHADOW = "#33000000"


def rrect(x, y, w, h, r):
    return (f"M{x + r:.2f},{y:.2f} h{w - 2 * r:.2f} a{r},{r} 0 0 1 {r},{r} v{h - 2 * r:.2f} "
            f"a{r},{r} 0 0 1 {-r},{r} h{-(w - 2 * r):.2f} a{r},{r} 0 0 1 {-r},{-r} v{-(h - 2 * r):.2f} "
            f"a{r},{r} 0 0 1 {r},{-r} z")


def rect(x, y, w, h):
    return f"M{x:.2f},{y:.2f} h{w:.2f} v{h:.2f} h{-w:.2f} z"


# Seiten (108er Raster, sichere Zone 21..87)
PY, PH, PW = 36.0, 44.0, 23.0
LX, RX = 29.0, 56.0
pages = [rrect(LX, PY, PW, PH, 2.2), rrect(RX, PY, PW, PH, 2.2)]
shadows = [rrect(LX + 1.0, PY + 1.4, PW, PH, 2.2), rrect(RX + 1.0, PY + 1.4, PW, PH, 2.2)]
# Textzeilen
lines = []
for px in (LX, RX):
    y = PY + 6.0
    widths = [15, 15, 12, 15, 15, 9, 15, 13]
    for k, w in enumerate(widths):
        lines.append(rect(px + 4.0, y, w, 1.9))
        y += 4.2
# Gestrichelte Schnittlinie in der Lücke (x = 52.5 … 55.5 → Mitte 54)
dashes = []
y = 33.0
while y < 86.0:
    dashes.append(rect(53.0, y, 2.0, 3.0))
    y += 5.0
# Schere (Material "content_cut", 24er Raster), um 90° gedreht: Griffe oben, Klingen nach unten
SCISSORS = ("M9.64,7.64c0.23,-0.5 0.36,-1.05 0.36,-1.64 0,-2.21 -1.79,-4 -4,-4S2,3.79 2,6s1.79,4 4,4c0.59,0 1.14,-0.13 "
            "1.64,-0.36L10,12l-2.36,2.36C7.14,14.13 6.59,14 6,14c-2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4c0,-0.59 "
            "-0.13,-1.14 -0.36,-1.64L12,14l7,7h3v-1L9.64,7.64zM6,8c-1.1,0 -2,-0.89 -2,-2s0.9,-2 2,-2 2,0.89 2,2 -0.9,2 "
            "-2,2zM6,20c-1.1,0 -2,-0.89 -2,-2s0.9,-2 2,-2 2,0.89 2,2 -0.9,2 -2,2zM12,12.5c-0.28,0 -0.5,-0.22 -0.5,-0.5s0.22,"
            "-0.5 0.5,-0.5 0.5,0.22 0.5,0.5 -0.22,0.5 -0.5,0.5zM19,3l-6,6 2,2 7,-7L22,3z")
SC_SCALE = 0.9
SC_CX, SC_CY = 54.0, 30.0   # Mittelpunkt der Schere

# ---------------------------------------------------------------- SVG-Vorschau
def svg(mask_circle=True):
    out = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="432" height="432">',
           '<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1">'
           f'<stop offset="0" stop-color="{GRAD_A}"/><stop offset="1" stop-color="{GRAD_B}"/></linearGradient>'
           '<clipPath id="c"><circle cx="54" cy="54" r="36"/></clipPath></defs>']
    out.append('<g clip-path="url(#c)">' if mask_circle else '<g>')
    out.append('<rect width="108" height="108" fill="url(#g)"/>')
    for p in shadows:
        out.append(f'<path d="{p}" fill="#000" fill-opacity="0.2"/>')
    for p in pages:
        out.append(f'<path d="{p}" fill="{PAGE}"/>')
    for p in lines:
        out.append(f'<path d="{p}" fill="{LINE}"/>')
    for p in dashes:
        out.append(f'<path d="{p}" fill="{AMBER}"/>')
    out.append(f'<g transform="translate({SC_CX},{SC_CY}) rotate(90) scale({SC_SCALE}) translate(-12,-12)">'
               f'<path d="{SCISSORS}" fill="{AMBER}" stroke="#1B2A7A" stroke-width="0.6"/></g>')
    out.append('</g></svg>')
    return "\n".join(out)


# ---------------------------------------------------------------- VectorDrawables
def vector(paths_xml, aapt=False):
    ns = ' xmlns:aapt="http://schemas.android.com/aapt"' if aapt else ''
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            f'<vector xmlns:android="http://schemas.android.com/apk/res/android"{ns}\n'
            '    android:width="108dp" android:height="108dp"\n'
            '    android:viewportWidth="108" android:viewportHeight="108">\n'
            + paths_xml + '</vector>\n')


def p(d, color):
    return f'    <path android:fillColor="{color}" android:pathData="{d}"/>\n'


background = vector(
    '    <path android:pathData="M0,0h108v108h-108z">\n'
    '        <aapt:attr name="android:fillColor">\n'
    '            <gradient android:type="linear" android:startX="0" android:startY="0" android:endX="108" android:endY="108">\n'
    f'                <item android:offset="0" android:color="{GRAD_A}"/>\n'
    f'                <item android:offset="1" android:color="{GRAD_B}"/>\n'
    '            </gradient>\n'
    '        </aapt:attr>\n'
    '    </path>\n', aapt=True)

def scissors_group(color, stroke=None):
    st = f' android:strokeColor="{stroke}" android:strokeWidth="0.6"' if stroke else ''
    # Reihenfolge der Transformation in VectorDrawable: scale → rotate → translate (um Pivot)
    return (f'    <group android:translateX="{SC_CX - 12}" android:translateY="{SC_CY - 12}"\n'
            f'        android:pivotX="12" android:pivotY="12" android:rotation="90"\n'
            f'        android:scaleX="{SC_SCALE}" android:scaleY="{SC_SCALE}">\n'
            f'        <path android:fillColor="{color}"{st} android:pathData="{SCISSORS}"/>\n'
            '    </group>\n')

fg = "".join(p(d, SHADOW) for d in shadows) + "".join(p(d, PAGE) for d in pages) + \
     "".join(p(d, LINE) for d in lines) + "".join(p(d, AMBER) for d in dashes) + scissors_group(AMBER, GRAD_A)
foreground = vector(fg)

mono = "".join(p(d, "#FFFFFFFF") for d in pages) + "".join(p(d, "#FFFFFFFF") for d in dashes) + scissors_group("#FFFFFFFF")
monochrome = vector(mono)

adaptive = ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
            '    <background android:drawable="@drawable/ic_launcher_background"/>\n'
            '    <foreground android:drawable="@drawable/ic_launcher_foreground"/>\n'
            '    <monochrome android:drawable="@drawable/ic_launcher_monochrome"/>\n'
            '</adaptive-icon>\n')

os.makedirs(os.path.join(res, "drawable"), exist_ok=True)
os.makedirs(os.path.join(res, "mipmap-anydpi-v26"), exist_ok=True)
open(os.path.join(res, "drawable/ic_launcher_background.xml"), "w").write(background)
open(os.path.join(res, "drawable/ic_launcher_foreground.xml"), "w").write(foreground)
open(os.path.join(res, "drawable/ic_launcher_monochrome.xml"), "w").write(monochrome)
open(os.path.join(res, "mipmap-anydpi-v26/ic_launcher.xml"), "w").write(adaptive)
open(os.path.join(res, "mipmap-anydpi-v26/ic_launcher_round.xml"), "w").write(adaptive)
open(os.path.join(root, "tools/icon_preview.svg"), "w").write(svg(True))
open(os.path.join(root, "tools/icon_full.svg"), "w").write(svg(False))
print("Symbol erzeugt")
