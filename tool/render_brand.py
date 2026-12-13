#!/usr/bin/env python3
"""Generates every brand drawable of Seidl Store from one geometry.

    python3 -I tool/render_brand.py [variant]        (the variants are listed in VARIANTS)

Two families of marks, all in the Seidl palette (SeidlTokens.kt), nothing drawn by hand:

  The ring:  the Seidl ring exactly as Seidl Health and Seidl Habits draw it (same centre, radius,
             width, round ends and bitten cuts) with a sage arrow dropping in.
               arriving   a sage piece lies over the track from twelve o'clock, three quarters round
               quiet      the plain track with the arrow (Seidl Clock's sibling)
  The grid:  from the owner's reference icon (13 December 2026): a two-by-two grid, three app
             tiles and a download arrow with its tray in the fourth cell.
               tiles          tiles in sage, plum and terracotta; arrow in the text colour
               tiles-quiet    tiles in the track colour; sage arrow
               tiles-paper    tiles in the text colour (paper on ink, ink on paper); sage arrow
               tiles-outline  outlined tiles in the muted text colour; sage arrow
               rings          three small Seidl rings in the muted colour; sage arrow

Colours are roles (track, sage, plum, terracotta, text, muted) with a day and a night value; the
launcher uses the night values on ink, the app and the splash the `mark_<role>` colour resources,
which this script writes too (values/ and values-night/ `mark_colors.xml`). The themed icon and
the notification icon are alpha only: the track fades to 35 %, the muted colour to 55 %.

  app/src/main/res/drawable/ic_launcher_foreground.xml   adaptive icon, on the ink background
  app/src/main/res/drawable/ic_launcher_monochrome.xml   Android 13 themed icon (alpha only)
  app/src/main/res/drawable/splash_mark.xml              Android 12+ splash icon (day / night)
  app/src/main/res/drawable/ic_mark.xml                  the mark in the app (day / night colours)
  app/src/main/res/drawable/ic_notify.xml                notification icon (white, alpha only)
  app/src/main/res/values{,-night}/mark_colors.xml       the roles as colour resources
  docs/brand/seidl_store_mark{,_dark,_mono}.svg          vector mark for README / pages

Ring pieces are outlines (Health's `piece()`), tiles are filled rounded squares, arrows, rings
and outlined tiles are strokes with round caps. Standard library only; run it after changing a
constant and commit the output (a second run changes nothing).
"""

from __future__ import annotations

import math
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
DRAWABLE = RES / "drawable"
DOCS = ROOT / "docs/brand"

VARIANTS = ("arriving", "quiet", "tiles", "tiles-quiet", "tiles-paper", "tiles-outline", "rings")
DEFAULT_VARIANT = "tiles"   # the owner's pick, 13 December 2026

# Geometry in the 108-unit adaptive-icon canvas (the launcher shows the middle 72 units, a round
# mask about the middle 66). The ring is Seidl Health's and Seidl Habits': same numbers.
CANVAS = 108.0
C = 54.0            # centre
R = 18.5            # centre line of the ring
W = 10.5            # ring width
GAP = 1.8           # gap around a piece that lies over another
STEP = 4.0          # degrees between outline points
FILL = 270.0        # degrees the arriving piece covers, clockwise from twelve o'clock
RING_ARROW_W = 4.75  # Seidl Clock's hands are 0.10 of the dial wide; in this canvas that is 4.75
RING_ARROW = (44.5, 62.0, 6.0)   # shaft top, tip, head half width (and height)

# The grid: cells of CELL units, GRID_GAP apart, centred; the arrow lives in the bottom right.
CELL = 20.0
GRID_GAP = 4.0
TILE_RADIUS = 4.5
OUTLINE_W = 3.0     # stroke of an outlined tile (drawn inside the cell)
SMALL_RING_R = 7.0  # the small rings: centre line radius and stroke (the big ring's ratio)
SMALL_RING_W = 4.0
GRID_ARROW_W = 4.0
TRAY = True         # the line under the arrow, as in the reference icon
ROUND, CUT = "round", "cut"

# Colour roles: (day, night). Night is also the launcher (on ink).
ROLES = {
    "track": ("#FFE0D6C5", "#FF433F3B"),        # Health's and Habits' ring track
    "sage": ("#FF728157", "#FF9DAD82"),         # SeidlSage600 / SeidlSageOnDark
    "plum": ("#FF96637F", "#FFB98BA4"),         # SeidlPlum / SeidlPlumOnDark
    "terracotta": ("#FFC67139", "#FFE39A66"),   # SeidlTerracotta / SeidlTerracottaOnDark
    "text": ("#FF201E1D", "#FFEEE7DB"),         # SeidlInk / SeidlN200
    "muted": ("#FF645C50", "#FFC0B6A5"),        # SeidlN700 / SeidlN400
}
MONO_ALPHA = {"track": 0.35, "muted": 0.55}     # every other role stays at 1 in the alpha-only layers
INK = "#201E1D"


def f(v: float) -> str:
    """Compact number: at most two decimals, no trailing zeros."""
    s = f"{v:.2f}".rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s


# --- the ring pieces (Seidl Health's geometry, unchanged) ---------------------------------------

def on_ring(a_deg: float, r: float = R) -> tuple[float, float]:
    a = math.radians(a_deg)
    return C + r * math.cos(a), C + r * math.sin(a)


def arc_points(a0: float, a1: float, r: float) -> list[tuple[float, float]]:
    n = max(2, int(math.ceil(abs(a1 - a0) / STEP)))
    return [on_ring(a0 + (a1 - a0) * i / n, r) for i in range(n + 1)]


def around(centre: tuple[float, float], radius: float, t0: float, t1: float) -> list[tuple[float, float]]:
    """Points on a circle around `centre` from angle t0 to t1 (degrees, either way), ends left out."""
    n = max(2, int(math.ceil(abs(t1 - t0) / STEP)))
    cx, cy = centre
    return [(cx + radius * math.cos(math.radians(t0 + (t1 - t0) * i / n)),
             cy + radius * math.sin(math.radians(t0 + (t1 - t0) * i / n))) for i in range(1, n)]


def cut_offset(r: float) -> float:
    """Angle (degrees) from a cut's centre to where the cut circle meets the ring edge of radius r."""
    rho = W / 2 + GAP
    return math.degrees(math.acos((r * r + R * R - rho * rho) / (2 * r * R)))


def angle_of(p: tuple[float, float], centre: tuple[float, float]) -> float:
    return math.degrees(math.atan2(p[1] - centre[1], p[0] - centre[0]))


def short_way(t0: float, t1: float) -> float:
    """t1 moved by whole turns so that it is less than half a turn from t0."""
    while t1 - t0 > 180:
        t1 -= 360
    while t1 - t0 < -180:
        t1 += 360
    return t1


def piece(a0: float, a1: float, start: str, end: str) -> list[tuple[float, float]]:
    """Outline of the ring from a0 to a1 (clockwise). A ROUND end is a half circle; a CUT end is
    bitten by a circle of radius W/2 + GAP around the ring point at that end (another piece's
    round end lies there)."""
    ro, ri = R + W / 2, R - W / 2
    rho = W / 2 + GAP
    s_o = a0 + (cut_offset(ro) if start == CUT else 0)
    s_i = a0 + (cut_offset(ri) if start == CUT else 0)
    e_o = a1 - (cut_offset(ro) if end == CUT else 0)
    e_i = a1 - (cut_offset(ri) if end == CUT else 0)

    pts = arc_points(s_o, e_o, ro)                                     # outer edge
    p_end = on_ring(a1)
    if end == ROUND:
        pts += around(p_end, W / 2, a1, a1 + 180)                      # forward half circle
    else:                                                              # bitten, the short way
        t_o = angle_of(pts[-1], p_end)
        pts += around(p_end, rho, t_o, short_way(t_o, angle_of(on_ring(e_i, ri), p_end)))
    pts += arc_points(e_i, s_i, ri)                                    # inner edge, back
    p_start = on_ring(a0)
    if start == ROUND:
        pts += around(p_start, W / 2, a0 + 180, a0 + 360)              # backward half circle
    else:
        t_i = angle_of(pts[-1], p_start)
        pts += around(p_start, rho, t_i, short_way(t_i, angle_of(on_ring(s_o, ro), p_start)))
    return pts


def path_data(pts: list[tuple[float, float]]) -> str:
    return "M" + "L".join(f"{f(x)},{f(y)}" for x, y in pts) + "Z"


# --- shapes ---------------------------------------------------------------------------------------

def circle_path(cx: float, cy: float, r: float) -> str:
    return f"M{f(cx - r)},{f(cy)}a{f(r)},{f(r)} 0 1 0 {f(2 * r)},0a{f(r)},{f(r)} 0 1 0 {f(-2 * r)},0"


def rounded_rect(x0: float, y0: float, x1: float, y1: float, r: float) -> str:
    return (f"M{f(x0 + r)},{f(y0)}H{f(x1 - r)}A{f(r)},{f(r)} 0 0 1 {f(x1)},{f(y0 + r)}V{f(y1 - r)}"
            f"A{f(r)},{f(r)} 0 0 1 {f(x1 - r)},{f(y1)}H{f(x0 + r)}A{f(r)},{f(r)} 0 0 1 {f(x0)},{f(y1 - r)}"
            f"V{f(y0 + r)}A{f(r)},{f(r)} 0 0 1 {f(x0 + r)},{f(y0)}Z")


def arrow_path(cx: float, top: float, tip: float, head: float) -> str:
    """Shaft down the middle and the chevron head at the tip (a stroke, round caps)."""
    return (f"M{f(cx)},{f(top)}V{f(tip)}"
            f"M{f(cx - head)},{f(tip - head)}L{f(cx)},{f(tip)}L{f(cx + head)},{f(tip - head)}")


def cells() -> list[tuple[float, float, float, float]]:
    """The four cells (x0, y0, x1, y1): top left, top right, bottom left, bottom right."""
    half = CELL + GRID_GAP / 2
    out = []
    for row in (0, 1):
        for col in (0, 1):
            x0 = C - half + col * (CELL + GRID_GAP)
            y0 = C - half + row * (CELL + GRID_GAP)
            out.append((x0, y0, x0 + CELL, y0 + CELL))
    return out


def grid_arrow(cell: tuple[float, float, float, float]) -> list[tuple[str, float]]:
    """The arrow (and the tray) in a cell, as (path, stroke width) pairs."""
    x0, y0, x1, y1 = cell
    cx, w = (x0 + x1) / 2, GRID_ARROW_W
    cap = w / 2
    out = []
    if TRAY:
        tray_y = y1 - cap
        tip = tray_y - cap - 1.8 - cap
        out.append((f"M{f(x0 + cap)},{f(tray_y)}H{f(x1 - cap)}", w))
    else:
        tip = y1 - cap
    out.insert(0, (arrow_path(cx, y0 + cap, tip, 6.0), w))
    return out


Layer = tuple[str, str, str, float]   # role, "fill" | "stroke", path data (108 canvas), stroke width


def layers(variant: str) -> list[Layer]:
    """The mark's layers in drawing order."""
    if variant not in VARIANTS:
        raise SystemExit(f"unknown variant {variant!r}; one of {', '.join(VARIANTS)}")
    out: list[Layer] = []
    if variant in ("arriving", "quiet"):
        if variant == "arriving":
            a0 = -90 + math.degrees(W / 2 / R)          # the round start touches twelve o'clock
            budget = FILL - math.degrees(W / R)         # the arc between the two round ends
            out.append(("track", "fill", path_data(piece(a0 + budget, a0 + 360, CUT, CUT)), 0))
            out.append(("sage", "fill", path_data(piece(a0, a0 + budget, ROUND, ROUND)), 0))
        else:
            out.append(("track", "stroke", circle_path(C, C, R), W))
        top, tip, head = RING_ARROW
        out.append(("sage", "stroke", arrow_path(C, top, tip, head), RING_ARROW_W))
        return out

    tl, tr, bl, br = cells()
    if variant == "tiles":
        tile_roles, arrow_role = ("sage", "plum", "terracotta"), "text"
    elif variant == "tiles-quiet":
        tile_roles, arrow_role = ("track",) * 3, "sage"
    elif variant == "tiles-paper":
        tile_roles, arrow_role = ("text",) * 3, "sage"
    else:                                   # tiles-outline, rings
        tile_roles, arrow_role = ("muted",) * 3, "sage"
    for role, (x0, y0, x1, y1) in zip(tile_roles, (tl, tr, bl)):
        if variant == "tiles-outline":
            i = OUTLINE_W / 2
            out.append((role, "stroke", rounded_rect(x0 + i, y0 + i, x1 - i, y1 - i, TILE_RADIUS - i), OUTLINE_W))
        elif variant == "rings":
            out.append((role, "stroke", circle_path((x0 + x1) / 2, (y0 + y1) / 2, SMALL_RING_R), SMALL_RING_W))
        else:
            out.append((role, "fill", rounded_rect(x0, y0, x1, y1, TILE_RADIUS), 0))
    for path, width in grid_arrow(br):
        out.append((arrow_role, "stroke", path, width))
    return out


def scaled(path: str, k: float) -> str:
    """The same path data with every coordinate multiplied by k (used for the 48-unit viewports).
    An arc's rotation and flags stay as they are."""
    out = []
    pos = 0
    op, argn = "", 0
    for m in re.finditer(r"[A-Za-z]|-?\d+(?:\.\d+)?", path):
        out.append(path[pos:m.start()])
        tok = m.group(0)
        if tok.isalpha():
            op, argn = tok, 0
            out.append(tok)
        else:
            argn += 1
            if op.upper() == "A" and (argn - 1) % 7 in (2, 3, 4):
                out.append(tok)
            else:
                out.append(f(float(tok) * k))
        pos = m.end()
    out.append(path[pos:])
    return "".join(out)


# --- colours --------------------------------------------------------------------------------------

def palette(mode: str) -> dict[str, str]:
    """Role → colour for a mode: day, night (also the launcher), themed (@color), mono (white)."""
    if mode == "day":
        return {k: v[0] for k, v in ROLES.items()}
    if mode == "night":
        return {k: v[1] for k, v in ROLES.items()}
    if mode == "themed":
        return {k: f"@color/mark_{k}" for k in ROLES}
    return {k: "#FFFFFFFF" for k in ROLES}


def alpha(role: str, mono: bool) -> float | None:
    a = MONO_ALPHA.get(role, 1.0) if mono else 1.0
    return None if a >= 1 else a


# --- Android vector drawables ---------------------------------------------------------------------

def layer_xml(layer: Layer, colour: str, a: float | None, k: float) -> str:
    role, kind, data, width = layer
    d = scaled(data, k)
    if kind == "fill":
        extra = f'\n        android:fillAlpha="{f(a)}"' if a is not None else ""
        return f'    <!-- {role} -->\n    <path\n        android:pathData="{d}"\n        android:fillColor="{colour}"{extra} />\n'
    extra = f'\n        android:strokeAlpha="{f(a)}"' if a is not None else ""
    return (f'    <!-- {role} -->\n    <path\n        android:pathData="{d}"\n        android:strokeColor="{colour}"\n'
            f'        android:strokeWidth="{f(width * k)}"{extra}\n        android:strokeLineCap="round"\n'
            f'        android:strokeLineJoin="round" />\n')


def vector(variant: str, width_dp: float, viewport: float, k: float, mode: str, comment: str) -> str:
    colours = palette(mode)
    body = "".join(layer_xml(l, colours[l[0]], alpha(l[0], mode == "mono"), k) for l in layers(variant))
    return (f'<?xml version="1.0" encoding="utf-8"?>\n'
            f'<!-- Generated by tool/render_brand.py ({variant}); do not edit by hand. -->\n<!-- {comment} -->\n'
            f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            f'    android:width="{f(width_dp)}dp"\n    android:height="{f(width_dp)}dp"\n'
            f'    android:viewportWidth="{f(viewport)}"\n    android:viewportHeight="{f(viewport)}">\n'
            + body + '</vector>\n')


def colours_xml(night: bool) -> str:
    where = "on ink (values-night)" if night else "on paper (values)"
    rows = "".join(f'    <color name="mark_{k}">{v[1] if night else v[0]}</color>\n' for k, v in ROLES.items())
    return (f'<?xml version="1.0" encoding="utf-8"?>\n'
            f'<!-- Generated by tool/render_brand.py; do not edit by hand. The mark\'s colour roles {where},\n'
            f'     used by splash_mark.xml and ic_mark.xml. -->\n<resources>\n{rows}</resources>\n')


# --- SVG --------------------------------------------------------------------------------------------

def svg(variant: str, mode: str, background: str | None = None, size: int = 112) -> str:
    """56-unit square around the mark (the icon's middle 72 units less some air)."""
    dx = (CANVAS - 56.0) / 2
    colours = {k: ("currentColor" if mode == "mono" else "#" + v[3:]) for k, v in palette(mode).items()}
    bg = f'  <rect width="56" height="56" fill="{background}"/>\n' if background else ""
    parts = []
    for role, kind, data, width in layers(variant):
        a = alpha(role, mode == "mono")
        if kind == "fill":
            op = f' fill-opacity="{f(a)}"' if a is not None else ""
            parts.append(f'    <path d="{data}" fill="{colours[role]}"{op}/>\n')
        else:
            op = f' stroke-opacity="{f(a)}"' if a is not None else ""
            parts.append(f'    <path d="{data}" fill="none" stroke="{colours[role]}" stroke-width="{f(width)}"'
                         f' stroke-linecap="round" stroke-linejoin="round"{op}/>\n')
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 56 56" width="{size}" height="{size}" '
            f'role="img" aria-label="Seidl Store">\n  <title>Seidl Store</title>\n{bg}'
            f'  <g transform="translate({f(-dx)} {f(-dx)})">\n' + "".join(parts) + '  </g>\n</svg>\n')


def write(path: Path, text: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    if not path.exists() or path.read_text(encoding="utf-8") != text:
        path.write_text(text, encoding="utf-8")
        print("wrote", path.relative_to(ROOT))


def main(variant: str = DEFAULT_VARIANT) -> None:
    write(DRAWABLE / "ic_launcher_foreground.xml", vector(
        variant, 108, CANVAS, 1.0, "night", "Adaptive-icon foreground: the mark on the ink background."))
    write(DRAWABLE / "ic_launcher_monochrome.xml", vector(
        variant, 108, CANVAS, 1.0, "mono", "Android 13+ themed icon: alpha only, the launcher tints it."))
    write(DRAWABLE / "splash_mark.xml", vector(
        variant, 108, CANVAS, 1.0, "themed", "Android 12+ splash icon: the mark on the window background (paper / ink)."))
    write(DRAWABLE / "ic_mark.xml", vector(
        variant, 24, 48, 48 / CANVAS, "themed", "The mark in the app, in the day / night colours (not tinted)."))
    write(DRAWABLE / "ic_notify.xml", vector(
        variant, 24, 48, 48 / CANVAS, "mono", "Notification icon (white, alpha only)."))
    write(RES / "values/mark_colors.xml", colours_xml(night=False))
    write(RES / "values-night/mark_colors.xml", colours_xml(night=True))
    write(DOCS / "seidl_store_mark.svg", svg(variant, "day"))
    write(DOCS / "seidl_store_mark_dark.svg", svg(variant, "night", INK))
    write(DOCS / "seidl_store_mark_mono.svg", svg(variant, "mono"))


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else DEFAULT_VARIANT)
