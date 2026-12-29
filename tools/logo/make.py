"""Builds the Gallo wordmark, the rooster mark and the launcher icon foreground as Android vector drawables
from Figtree ExtraBold, plus SVG copies (next to this script) for the TV banner.

Run from the repository root:
    python3 tools/logo/make.py app/src/main/res/font/figtree_800.ttf app/src/main/res/drawable
Needs fonttools (pip install fonttools).
"""
import os, sys, re
from fontTools.ttLib import TTFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.pens.boundsPen import BoundsPen

FONT, OUT = sys.argv[1], sys.argv[2]
WHITE, RED, GOLD = "#F4F1EA", "#E04A3A", "#E8C48A"
NAVY, GOLD_WARM, GOLD_DARK = "#121722", "#E1A54F", "#B97F2E"
f = TTFont(FONT)
gs = f.getGlyphSet(); cmap = f.getBestCmap(); upm = f["head"].unitsPerEm
asc = f["hhea"].ascent
track = -0.03 * upm

def glyph_path(ch, x):
    g = gs[cmap[ord(ch)]]
    pen = SVGPathPen(gs)
    g.draw(TransformPen(pen, (1, 0, 0, -1, x, asc)))
    bp = BoundsPen(gs); g.draw(TransformPen(bp, (1, 0, 0, -1, x, asc)))
    return pen.getCommands(), bp.bounds, g.width

def shift(d, dx, dy):
    # Paths are absolute (SVGPathPen emits absolute commands): shift every coordinate pair.
    out = []; toks = re.findall(r"[A-Za-z]|-?\d+\.?\d*(?:e-?\d+)?", d); i = 0; cmd = None; coord = 0
    for t in toks:
        if t.isalpha(): cmd = t; out.append(t); coord = 0; continue
        v = float(t); v = v - dx if coord % 2 == 0 else v - dy; coord += 1
        if cmd in "Hh": v = float(t) - dx
        if cmd in "Vv": v = float(t) - dy
        out.append(f"{v:.1f}")
    return " ".join(out)

# The rooster, drawn on the o of Figtree ExtraBold (ink box 25,438 .. 557,962 in font units) and moved onto
# whichever o it decorates. Comb and wattle sit behind the o, so their bases disappear into the head.
O_BOX = (25, 438, 557, 962)
COMB = [(140, 525), (128, 372), (188, 418), (226, 300), (282, 388), (330, 262), (380, 380), (428, 300),
        (462, 402), (500, 360), (470, 545)]   # five rounded points, the highest in the middle
COMB_ROUND = 64                              # stroke that rounds the points
WATTLE = "M505 720C575 728 600 805 575 860C555 905 500 895 492 850C485 805 492 760 505 720Z"
BEAK_TOP = "M520 585Q630 590 712 668Q640 682 520 690Z"
BEAK_BOTTOM = "M520 686Q615 690 672 684Q615 722 520 735Z"
BEAK_ROUND = 10

def rooster(ob):
    """Comb, wattle and beak for the o with ink box [ob], as (colour key, path, stroke width) behind the o."""
    dx, dy = ob[0] - O_BOX[0], ob[1] - O_BOX[1]
    comb = "M" + "L".join(f"{x + dx:.1f} {y + dy:.1f}" for x, y in COMB) + "Z"
    parts = [("comb", comb, COMB_ROUND), ("comb", shift(WATTLE, -dx, -dy), 0),
             ("beak", shift(BEAK_TOP, -dx, -dy), BEAK_ROUND), ("beak2", shift(BEAK_BOTTOM, -dx, -dy), BEAK_ROUND)]
    top = min(y for _, y in COMB) + dy - COMB_ROUND / 2
    right = 712 + dx + BEAK_ROUND / 2
    return parts, (top, right)

# Wordmark
x = 0; letters = []; obox = None
for ch in "Gallo":
    d, b, adv = glyph_path(ch, x)
    letters.append(d)
    if ch == "o": obox = b
    x += adv + track
parts, (top, right) = rooster(obox)
bottom = max(glyph_path(c, 0)[1][3] for c in "Gallo")
left = glyph_path("G", 0)[1][0]
pad = 4
vx, vy = left - pad, top - pad
vw, vh = right + pad - vx, bottom + pad - vy

def xml_paths(paths, indent):
    """Android paths; a third item rounds the shape with a stroke of that width in its own colour."""
    out = []
    for c, d, *w in paths:
        stroke = f' android:strokeColor="{c}" android:strokeWidth="{w[0]}" android:strokeLineJoin="round"' if w and w[0] else ""
        out.append(f'{indent}<path android:fillColor="{c}"{stroke} android:pathData="{d}" />')
    return "\n".join(out)

def vector(name, w_dp, paths, vw, vh, comment):
    body = xml_paths(paths, "    ")
    h_dp = w_dp * vh / vw
    open(f"{OUT}/{name}.xml", "w").write(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- {comment} Generated from Figtree ExtraBold (OFL) by tools/logo/make.py. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="{w_dp:.1f}dp"
    android:height="{h_dp:.1f}dp"
    android:viewportWidth="{vw:.1f}"
    android:viewportHeight="{vh:.1f}">
{body}
</vector>
''')

def svg(name, paths, vw, vh):
    body = "".join(f'<path fill="{c}"' + (f' stroke="{c}" stroke-width="{w[0]}" stroke-linejoin="round"' if w and w[0] else "")
                   + f' d="{d}"/>' for c, d, *w in paths)
    open(os.path.join(os.path.dirname(os.path.abspath(__file__)), f"{name}.svg"), "w").write(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {vw:.1f} {vh:.1f}">{body}</svg>')

ON_DARK = {"o": WHITE, "comb": RED, "beak": GOLD, "beak2": GOLD_DARK}
ON_LIGHT = {"o": NAVY, "comb": RED, "beak": GOLD_WARM, "beak2": GOLD_DARK}

def colour(parts, o_path, palette, dx, dy):
    return [(palette[k], shift(d, dx, dy), w) for k, d, w in parts] + [(palette["o"], shift(o_path, dx, dy), 0)]

word = [(palette_c, shift(d, vx, vy), w) for palette_c, d, w in
        [(ON_DARK[k], d, w) for k, d, w in parts]] + [(WHITE, shift(" ".join(letters), vx, vy), 0)]
vector("gallo_wordmark", 120, word, vw, vh, "Gallo wordmark: the o is the rooster's head, with a red comb and a gold beak.")
svg("gallo_wordmark", word, vw, vh)

# Mark: only the o with comb and beak, square.
od, ob, _ = glyph_path("o", 0)
parts, (top, right) = rooster(ob)
mx0, my1 = ob[0], ob[3]
side = max(right - mx0, my1 - top) + 8
cx = (mx0 + right) / 2 - side / 2; cy = (top + my1) / 2 - side / 2
mark = colour(parts, od, ON_DARK, cx, cy)
vector("gallo_mark", 36, mark, side, side, "Gallo mark: the o of the wordmark as a rooster's head.")
svg("gallo_mark", mark, side, side)

# Letters only ("Gall", the o left empty) on the wordmark's canvas, for the loading screen, where the mark is
# laid over the gap and nods on its own. Where the mark sits, as fractions of the wordmark, goes to Kotlin.
word_o = glyph_path("o", 0)[1]
o_x = obox[0] - word_o[0]  # the o in the word lies this far right of a lone o
mark_left = (cx + o_x - vx) / vw
mark_top = max(0.0, (cy - vy) / vh)
mark_size = side / vw
vector("gallo_letters", 120, [(WHITE, shift(" ".join(letters[:4]), vx, vy), 0)], vw, vh,
       "Gallo wordmark without the o, for the loading screen (the mark is drawn over the gap).")
open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main", "java", "nl", "iptvplayer",
                  "app", "ui", "WordmarkGeometry.kt"), "w").write(f'''package nl.iptvplayer.app.ui

// Generated by tools/logo/make.py: where the rooster mark (gallo_mark) sits on the wordmark (gallo_letters).

/** Aspect ratio (width / height) of the wordmark. */
internal const val WORDMARK_ASPECT = {vw / vh:.5f}f
/** Left and top of the mark as a fraction of the wordmark's width and height. */
internal const val MARK_LEFT = {mark_left:.5f}f
internal const val MARK_TOP = {mark_top:.5f}f
/** Side of the (square) mark as a fraction of the wordmark's width. */
internal const val MARK_SIZE = {mark_size:.5f}f
''')

# Launcher icon foreground, on the warm white background (icon_background). Google TV shows the icon as a circle
# (the middle 72 dp of the 108 dp adaptive icon). The o is the visual weight, so the head sits in the middle and the
# beak reaches out to the right; the rooster takes 66% of the circle's width.
icon = colour(parts, od, ON_LIGHT, cx, cy)
ink_left, ink_right = mx0 - cx, right - cx
ink_top, ink_bottom = top - cy, my1 - cy
scale = 0.66 * 72 / (ink_right - ink_left)
o_mid_x = (ob[0] + ob[2]) / 2 - cx + 0.12 * (right - ob[2])   # a little right of the o's centre, for the beak
o_mid_y = ((ink_top + ink_bottom) / 2 + ((ob[1] + ob[3]) / 2 - cy)) / 2
tx = 54 - o_mid_x * scale
ty = 54 - o_mid_y * scale
body = xml_paths(icon, "        ")
open(f"{OUT}/ic_launcher_foreground.xml", "w").write(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- App icon foreground: the Gallo mark (the o as a rooster's head), dark on warm white. Generated by tools/logo/make.py. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <group
        android:scaleX="{scale:.5f}"
        android:scaleY="{scale:.5f}"
        android:translateX="{tx:.2f}"
        android:translateY="{ty:.2f}">
{body}
    </group>
</vector>
''')
print("ok")
