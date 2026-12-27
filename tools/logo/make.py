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

def rooster(ob):
    """Comb on top of the o and a beak on its right, both sized from the o's ink box."""
    x0, y0, x1, y1 = ob; w = x1 - x0; h = y1 - y0
    # Comb: the sketch's 52x34 shape, as wide as the o, its base sunk into the top of the bowl.
    cw = w * 1.0; ch = cw * 34 / 52; cx = x0 + w * 0.02; cy = y0 - ch + h * 0.10
    s = cw / 52
    # Comb outline in the sketch's 52x34 box, as absolute cubic segments (start + [c1, c2, end]...).
    rel = [-3,-6, 0,-13, 6,-13,  2,-7, 10,-9, 14,-3,  5,-5, 13,-2, 13,5,  6,1, 7,8, 4,11]
    px, py = 6.0, 33.0
    def P(x, y): return f"{cx + x*s:.2f} {cy + y*s:.2f}"
    comb = "M" + P(px, py)
    for i in range(0, len(rel), 6):
        a = rel[i:i+6]
        comb += "C" + P(px+a[0], py+a[1]) + " " + P(px+a[2], py+a[3]) + " " + P(px+a[4], py+a[5])
        px, py = px + a[4], py + a[5]
    comb += "Z"
    # Beak: a triangle pointing right, from just inside the stroke.
    bx = x1 - w * 0.05; by = y0 + h * 0.42; bl = w * 0.40; bh = w * 0.34
    beak = f"M{bx:.2f} {by - bh/2:.2f}L{bx + bl:.2f} {by + bh*0.05:.2f}L{bx:.2f} {by + bh/2:.2f}Z"
    return comb, beak, (cy, bx + bl)

# Wordmark
x = 0; letters = []; obox = None
for ch in "Gallo":
    d, b, adv = glyph_path(ch, x)
    letters.append(d)
    if ch == "o": obox = b
    x += adv + track
comb, beak, (top, right) = rooster(obox)
bottom = max(glyph_path(c, 0)[1][3] for c in "Gallo")
left = glyph_path("G", 0)[1][0]
pad = 4
vx, vy = left - pad, top - pad
vw, vh = right + pad - vx, bottom + pad - vy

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

def vector(name, w_dp, paths, vw, vh, comment):
    body = "\n".join(f'    <path android:fillColor="{c}" android:pathData="{d}" />' for c, d in paths)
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
    body = "".join(f'<path fill="{c}" d="{d}"/>' for c, d in paths)
    open(os.path.join(os.path.dirname(os.path.abspath(__file__)), f"{name}.svg"), "w").write(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {vw:.1f} {vh:.1f}">{body}</svg>')

word = [(WHITE, shift(" ".join(letters), vx, vy)), (RED, shift(comb, vx, vy)), (GOLD, shift(beak, vx, vy))]
vector("gallo_wordmark", 120, word, vw, vh, "Gallo wordmark: the o is the rooster's head, with a red comb and a gold beak.")
svg("gallo_wordmark", word, vw, vh)

# Mark: only the o with comb and beak, square.
od, ob, _ = glyph_path("o", 0)
comb, beak, (top, right) = rooster(ob)
mx0, my1 = ob[0], ob[3]
side = max(right - mx0, my1 - top) + 8
cx = (mx0 + right) / 2 - side / 2; cy = (top + my1) / 2 - side / 2
mark = [(WHITE, shift(od, cx, cy)), (RED, shift(comb, cx, cy)), (GOLD, shift(beak, cx, cy))]
vector("gallo_mark", 36, mark, side, side, "Gallo mark: the o of the wordmark as a rooster's head.")
svg("gallo_mark", mark, side, side)

# Letters only ("Gall", the o left empty) on the wordmark's canvas, for the loading screen, where the mark is
# laid over the gap and nods on its own. Where the mark sits, as fractions of the wordmark, goes to Kotlin.
word_o = glyph_path("o", 0)[1]
o_x = obox[0] - word_o[0]  # the o in the word lies this far right of a lone o
mark_left = (cx + o_x - vx) / vw
mark_top = max(0.0, (cy - vy) / vh)
mark_size = side / vw
vector("gallo_letters", 120, [(WHITE, shift(" ".join(letters[:4]), vx, vy))], vw, vh,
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

# Launcher icon foreground. Google TV shows the icon as a circle (the middle 72 dp of the 108 dp adaptive icon):
# the rooster takes just over half its width and is centred on what you see (head, comb and beak), so it has room
# around it like the icons next to it.
ink_left, ink_right = mx0 - cx, right - cx          # the drawn part, in mark coordinates
ink_top, ink_bottom = top - cy, my1 - cy
scale = 0.54 * 72 / (ink_right - ink_left)
tx = 54 - (ink_left + ink_right) / 2 * scale
ty = 54 - (ink_top + ink_bottom) / 2 * scale
body = "\n".join(f'        <path android:fillColor="{c}" android:pathData="{d}" />' for c, d in mark)
open(f"{OUT}/ic_launcher_foreground.xml", "w").write(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- App icon foreground: the Gallo mark (the o as a rooster's head). Generated by tools/logo/make.py. -->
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
