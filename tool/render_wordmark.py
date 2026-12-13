"""The Seidl family wordmark ("F4", owner, 12 December 2026) as vector outlines: SEIDL STORE.

A copy of Seidl Health's tool/render_wordmark.py with PRODUCTS = ("STORE",); the family's shared
letter box (top / bottom) comes out the same, so SEIDL is the same size as in the other apps.
The two fonts are copied to tool/fonts/ (OFL 1.1, licences next to them).
SEIDL in Archivo Expanded Bold, the product word (STORE) in Michroma, both
capitals at the same size on one baseline. The letters are turned into outlines here, so no app
ships a font. Standard library only; reads the two static TrueType files in tool/fonts/ (both
SIL Open Font License 1.1, licences next to them).

Writes:
  docs/brand/wordmark/seidl_<product>_light.svg / _dark.svg   for every product
  docs/brand/wordmark/android/wordmark_seidl_<product>.xml    vector drawables for any app
  app/src/main/res/drawable/wordmark.xml                      this app's own (Store)

Run: python3 -I tool/render_wordmark.py
"""
import struct
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FONTS = ROOT / "tool" / "fonts"
OUT = ROOT / "docs" / "brand" / "wordmark"
APP_DRAWABLE = ROOT / "app" / "src" / "main" / "res" / "drawable" / "wordmark.xml"

PRODUCTS = ("STORE",)

# Layout in em (the font size), as approved on the design canvas (board "SEIDL + product", F4).
SEIDL_TRACKING = 0.20    # Archivo Expanded Bold
PRODUCT_TRACKING = 0.16  # Michroma
WORD_GAP = 0.75          # plus SEIDL's own trailing tracking: 0.95 em from ink to ink, roughly
SIZE = 100.0             # font size in output units

# Seidl tokens: SEIDL in the main text colour, the product word in the muted one.
LIGHT = {"seidl": "#201E1D", "product": "#645C50"}   # ink, N700 (on paper #F5EAD8)
DARK = {"seidl": "#EEE7DB", "product": "#C0B6A5"}    # N200, N400 (on ink #201E1D)
DRAWABLE_HEIGHT_DP = 16


class Font:
    """Just enough TrueType: cmap, hmtx, glyf (simple and composite), GPOS pair kerning."""

    def __init__(self, path):
        self.d = d = path.read_bytes()
        self.tables = {}
        for i in range(struct.unpack(">H", d[4:6])[0]):
            tag, _, off, length = struct.unpack(">4sIII", d[12 + 16 * i:28 + 16 * i])
            self.tables[tag.decode("latin-1")] = (off, length)
        head = self.tables["head"][0]
        self.upem = self.u16(head + 18)
        loc_long = self.s16(head + 50) == 1
        num_glyphs = self.u16(self.tables["maxp"][0] + 4)
        hmetrics = self.u16(self.tables["hhea"][0] + 34)
        hmtx = self.tables["hmtx"][0]
        self.adv = [self.u16(hmtx + 4 * min(i, hmetrics - 1)) for i in range(num_glyphs)]
        loca = self.tables["loca"][0]
        if loc_long:
            self.loca = [self.u32(loca + 4 * i) for i in range(num_glyphs + 1)]
        else:
            self.loca = [2 * self.u16(loca + 2 * i) for i in range(num_glyphs + 1)]
        self.cmap = self._cmap()
        self.kern = self._kern()

    def u16(self, o): return struct.unpack(">H", self.d[o:o + 2])[0]
    def s16(self, o): return struct.unpack(">h", self.d[o:o + 2])[0]
    def u32(self, o): return struct.unpack(">I", self.d[o:o + 4])[0]

    def _cmap(self):
        base = self.tables["cmap"][0]
        for i in range(self.u16(base + 2)):
            pid, eid, off = struct.unpack(">HHI", self.d[base + 4 + 8 * i:base + 12 + 8 * i])
            sub = base + off
            if (pid, eid) in ((3, 1), (0, 3)) and self.u16(sub) == 4:
                n = self.u16(sub + 6) // 2
                ends, starts = sub + 14, sub + 16 + 2 * n
                deltas, ranges = starts + 2 * n, starts + 4 * n
                table = {}
                for s in range(n):
                    end, start = self.u16(ends + 2 * s), self.u16(starts + 2 * s)
                    delta, ro = self.s16(deltas + 2 * s), self.u16(ranges + 2 * s)
                    for c in range(start, min(end, 0x24F) + 1):
                        if ro == 0:
                            g = (c + delta) & 0xFFFF
                        else:
                            g = self.u16(ranges + 2 * s + ro + 2 * (c - start))
                            g = (g + delta) & 0xFFFF if g else 0
                        table[c] = g
                return table
        raise ValueError("no Unicode BMP cmap")

    def glyph(self, gid):
        """Contours as lists of (x, y, on_curve), in font units."""
        start, end = self.loca[gid], self.loca[gid + 1]
        if start == end:
            return []
        g = self.tables["glyf"][0] + start
        n = self.s16(g)
        if n < 0:
            return self._composite(g + 10)
        ends = [self.u16(g + 10 + 2 * i) for i in range(n)]
        count = ends[-1] + 1
        p = g + 10 + 2 * n
        p += 2 + self.u16(p)
        flags = []
        while len(flags) < count:
            f = self.d[p]; p += 1
            flags.append(f)
            if f & 8:
                flags.extend([f] * self.d[p]); p += 1
        xs, v = [], 0
        for f in flags:
            if f & 2:
                dv = self.d[p]; p += 1
                v += dv if f & 16 else -dv
            elif not f & 16:
                v += self.s16(p); p += 2
            xs.append(v)
        ys, v = [], 0
        for f in flags:
            if f & 4:
                dv = self.d[p]; p += 1
                v += dv if f & 32 else -dv
            elif not f & 32:
                v += self.s16(p); p += 2
            ys.append(v)
        contours, s = [], 0
        for e in ends:
            contours.append([(xs[i], ys[i], bool(flags[i] & 1)) for i in range(s, e + 1)])
            s = e + 1
        return contours

    def _composite(self, p):
        contours = []
        while True:
            flags, gid = self.u16(p), self.u16(p + 2); p += 4
            if flags & 1:
                dx, dy = self.s16(p), self.s16(p + 2); p += 4
            else:
                dx, dy = struct.unpack(">bb", self.d[p:p + 2]); p += 2
            if not flags & 2:
                raise ValueError("point-matched components are not supported")
            a, b, c, dd = 1.0, 0.0, 0.0, 1.0
            f2 = lambda o: self.s16(o) / 16384
            if flags & 8:
                a = dd = f2(p); p += 2
            elif flags & 0x40:
                a, dd = f2(p), f2(p + 2); p += 4
            elif flags & 0x80:
                a, b, c, dd = f2(p), f2(p + 2), f2(p + 4), f2(p + 6); p += 8
            for contour in self.glyph(gid):
                contours.append([(a * x + c * y + dx, b * x + dd * y + dy, on) for x, y, on in contour])
            if not flags & 0x20:
                return contours

    # GPOS pair adjustment (the 'kern' feature), as browsers apply it.
    def _kern(self):
        if "GPOS" not in self.tables:
            return []
        base = self.tables["GPOS"][0]
        features, lookups = base + self.u16(base + 6), base + self.u16(base + 8)
        wanted = set()
        for i in range(self.u16(features)):
            tag = self.d[features + 2 + 6 * i:features + 6 + 6 * i]
            if tag == b"kern":
                f = features + self.u16(features + 6 + 6 * i)
                wanted.update(self.u16(f + 4 + 2 * k) for k in range(self.u16(f + 2)))
        result = []
        for li in sorted(wanted):
            lk = lookups + self.u16(lookups + 2 + 2 * li)
            kind, subs = self.u16(lk), []
            for s in range(self.u16(lk + 4)):
                st = lk + self.u16(lk + 6 + 2 * s)
                if kind == 9:
                    if self.u16(st + 2) != 2:
                        continue
                    st += self.u32(st + 4)
                elif kind != 2:
                    continue
                subs.append(st)
            if subs:
                result.append(subs)
        return result

    def _coverage(self, t, gid):
        if self.u16(t) == 1:
            for i in range(self.u16(t + 2)):
                if self.u16(t + 4 + 2 * i) == gid:
                    return i
        else:
            for i in range(self.u16(t + 2)):
                s, e, idx = struct.unpack(">HHH", self.d[t + 4 + 6 * i:t + 10 + 6 * i])
                if s <= gid <= e:
                    return idx + gid - s
        return None

    def _class(self, t, gid):
        if self.u16(t) == 1:
            first, n = self.u16(t + 2), self.u16(t + 4)
            return self.u16(t + 6 + 2 * (gid - first)) if first <= gid < first + n else 0
        for i in range(self.u16(t + 2)):
            s, e, cls = struct.unpack(">HHH", self.d[t + 4 + 6 * i:t + 10 + 6 * i])
            if s <= gid <= e:
                return cls
        return 0

    def kerning(self, left, right):
        total = 0
        for subs in self.kern:
            for st in subs:
                fmt, cov = self.u16(st), st + self.u16(st + 2)
                vf1, vf2 = self.u16(st + 4), self.u16(st + 6)
                size1, size2 = 2 * bin(vf1).count("1"), 2 * bin(vf2).count("1")
                xadv = 2 * bin(vf1 & 3).count("1") if vf1 & 4 else None
                idx = self._coverage(cov, left)
                if idx is None:
                    continue
                if fmt == 1:
                    ps = st + self.u16(st + 10 + 2 * idx)
                    rec = size1 + size2 + 2
                    hit = next((ps + 2 + rec * k for k in range(self.u16(ps))
                                if self.u16(ps + 2 + rec * k) == right), None)
                    if hit is None:
                        continue
                    total += self.s16(hit + 2 + xadv) if xadv is not None else 0
                    break
                c1 = self._class(st + self.u16(st + 8), left)
                c2 = self._class(st + self.u16(st + 10), right)
                n2 = self.u16(st + 14)
                rec = st + 16 + (c1 * n2 + c2) * (size1 + size2)
                total += self.s16(rec + xadv) if xadv is not None else 0
                break
        return total


def outline(contours, ox, scale):
    """TrueType quadratic contours as SVG path commands, y up (flipped later)."""
    out = []
    for c in contours:
        pts = [(ox + x * scale, y * scale, on) for x, y, on in c]
        n = len(pts)
        first = next((i for i, p in enumerate(pts) if p[2]), None)
        if first is None:   # all off-curve: start between the first two
            (x0, y0, _), (x1, y1, _) = pts[0], pts[1]
            pts.insert(0, ((x0 + x1) / 2, (y0 + y1) / 2, True)); first, n = 0, n + 1
        pts = pts[first:] + pts[:first]
        cmds = [("M", pts[0][:2])]
        i = 1
        while i <= n:
            p = pts[i % n]
            if p[2]:
                cmds.append(("L", p[:2])); i += 1
                continue
            nxt = pts[(i + 1) % n]
            end = nxt[:2] if nxt[2] else ((p[0] + nxt[0]) / 2, (p[1] + nxt[1]) / 2)
            cmds.append(("Q", p[:2] + end))
            i += 2 if nxt[2] else 1
        out.append(cmds)
    return out


def word(font, text, x, tracking):
    """Lay out one word from x; returns (contours, x after the word incl. trailing tracking)."""
    scale = SIZE / font.upem
    gids = [font.cmap[ord(ch)] for ch in text]
    shapes = []
    for i, g in enumerate(gids):
        shapes += outline(font.glyph(g), x, scale)
        x += font.adv[g] * scale + tracking * SIZE
        if i + 1 < len(gids):
            x += font.kerning(g, gids[i + 1]) * scale
    return shapes, x


def fmt(v):
    s = f"{v:.2f}".rstrip("0").rstrip(".")
    return "0" if s == "-0" else s


def path_data(shapes, dx, top):
    parts = []
    for cmds in shapes:
        for op, vals in cmds:
            xy = [fmt(v - dx) if k % 2 == 0 else fmt(top - v) for k, v in enumerate(vals)]
            parts.append(op + " ".join(xy))
        parts.append("Z")
    return "".join(parts)


def layout(archivo, michroma, product):
    seidl, x = word(archivo, "SEIDL", 0.0, SEIDL_TRACKING)
    prod, _ = word(michroma, product, x + WORD_GAP * SIZE, PRODUCT_TRACKING)
    return seidl, prod


def extent(shapes, axis):
    return [v for cmds in shapes for _, vals in cmds for v in vals[axis::2]]


def build(seidl, prod, bottom, top):
    """Tight left and right; top and bottom shared by the whole family, so SEIDL comes out the
    same size in every app at the same height (an S or G dips a little below the baseline)."""
    xs = extent(seidl + prod, 0)
    left, right = min(xs), max(xs)
    return {
        "w": right - left, "h": top - bottom,
        "seidl": path_data(seidl, left, top), "product": path_data(prod, left, top),
    }


def svg(m, colours, product):
    name = f"Seidl {product.title()}"
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {fmt(m["w"])} {fmt(m["h"])}" '
            f'role="img" aria-label="{name}">\n<title>{name}</title>\n'
            f'<path id="seidl" fill="{colours["seidl"]}" d="{m["seidl"]}"/>\n'
            f'<path id="product" fill="{colours["product"]}" d="{m["product"]}"/>\n</svg>\n')


def drawable(m, product):
    width = DRAWABLE_HEIGHT_DP * m["w"] / m["h"]
    return (f'<?xml version="1.0" encoding="utf-8"?>\n'
            f'<!-- Seidl {product.title()} wordmark, generated by tool/render_wordmark.py in Seidl Store.\n'
            f'     Needs @color/wordmark_seidl and @color/wordmark_product (day and night). -->\n'
            f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            f'    android:width="{width:.1f}dp"\n    android:height="{DRAWABLE_HEIGHT_DP}dp"\n'
            f'    android:viewportWidth="{fmt(m["w"])}"\n    android:viewportHeight="{fmt(m["h"])}">\n'
            f'    <path\n        android:fillColor="@color/wordmark_seidl"\n        android:pathData="{m["seidl"]}" />\n'
            f'    <path\n        android:fillColor="@color/wordmark_product"\n        android:pathData="{m["product"]}" />\n'
            f'</vector>\n')


def write(path, text):
    path.parent.mkdir(parents=True, exist_ok=True)
    if not path.exists() or path.read_text() != text:
        path.write_text(text)
        print("wrote", path.relative_to(ROOT))


def main():
    archivo = Font(FONTS / "ArchivoExpanded-Bold.ttf")
    michroma = Font(FONTS / "Michroma-Regular.ttf")
    words = {p: layout(archivo, michroma, p) for p in PRODUCTS}
    ys = [y for seidl, prod in words.values() for y in extent(seidl + prod, 1)]
    for product in PRODUCTS:
        m = build(*words[product], min(ys), max(ys))
        key = product.lower()
        write(OUT / f"seidl_{key}_light.svg", svg(m, LIGHT, product))
        write(OUT / f"seidl_{key}_dark.svg", svg(m, DARK, product))
        write(OUT / "android" / f"wordmark_seidl_{key}.xml", drawable(m, product))
        if product == "STORE":
            write(APP_DRAWABLE, drawable(m, product))
        print(f"{product}: {m['w']:.1f} x {m['h']:.1f} (ratio {m['w'] / m['h']:.2f})")


if __name__ == "__main__":
    main()
