#!/usr/bin/env python3
"""Generate the Ptilo app icon in Material 3 Expressive style.

Palette is borrowed from the 白面鸮·抚云间 key art (ink navy, slate periwinkle,
paper white, moon cream, cloud pink, seal red) — no character features are used.

Design tactics (M3 Expressive):
  * shape tension: round moon / scalloped clouds vs. a rotated square seal
  * shape library silhouettes: 12-lobe cookie backdrop, scalloped cloud
  * tonal layering instead of shadows, flat fills, no thin detail
  * one hero (feather), everything else supports it
  * a monochrome layer that still reads without colour

Usage:  python3 gen_ptilo_icon.py [outdir]
"""
import math
import os
import sys

OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.dirname(os.path.abspath(__file__))

# ---------------------------------------------------------------- palette ---
INK = "#101019"        # deepest ink
NAVY = "#13192C"       # background
NAVY_2 = "#1F2B4E"     # tonal backdrop
SLATE = "#5C688F"      # cloud mass
PERI = "#97A7E8"       # cloud highlight
PINK = "#F2BDC4"       # cloud accent
CREAM = "#F5F0D8"      # moon
PAPER = "#F2F2F2"      # feather
SEAL = "#F0606A"       # seal red accent

S = 1024               # canvas


# ----------------------------------------------------------------- shapes ---
def cookie(cx, cy, ro, rl, n, phase=0.0):
    """n-lobe scalloped badge: union outline of n circles on a ring."""
    dc = ro - rl
    half = math.pi / n
    disc = dc * dc * math.cos(half) ** 2 - dc * dc + rl * rl
    t = dc * math.cos(half) + math.sqrt(max(disc, 0.0))

    def joint(i):
        a = phase + 2 * math.pi * (i + 0.5) / n
        return cx + t * math.cos(a), cy + t * math.sin(a)

    d = [f"M{joint(-1)[0]:.2f} {joint(-1)[1]:.2f}"]
    for i in range(n):
        x, y = joint(i)
        d.append(f"A{rl:.2f} {rl:.2f} 0 0 1 {x:.2f} {y:.2f}")
    d.append("Z")
    return " ".join(d)


def circle(cx, cy, r):
    return (f"M{cx - r:.2f} {cy:.2f} "
            f"A{r:.2f} {r:.2f} 0 1 1 {cx + r:.2f} {cy:.2f} "
            f"A{r:.2f} {r:.2f} 0 1 1 {cx - r:.2f} {cy:.2f} Z")


def pill(x, y, w, h):
    r = h / 2
    return (f"M{x + r:.2f} {y:.2f} H{x + w - r:.2f} "
            f"A{r:.2f} {r:.2f} 0 0 1 {x + w - r:.2f} {y + h:.2f} "
            f"H{x + r:.2f} A{r:.2f} {r:.2f} 0 0 1 {x + r:.2f} {y:.2f} Z")


def cloud(cx, cy, w, h):
    """Scalloped cloud: flat base pill + three lobes.

    Returned as separate subpaths drawn in the same direction so they union
    cleanly under the non-zero fill rule.
    """
    base_h = h * 0.46
    by = cy + h / 2 - base_h
    r = base_h / 2
    parts = [
        (f"M{cx - w / 2 + r:.2f} {by:.2f} H{cx + w / 2 - r:.2f} "
         f"A{r:.2f} {r:.2f} 0 0 1 {cx + w / 2 - r:.2f} {by + base_h:.2f} "
         f"H{cx - w / 2 + r:.2f} "
         f"A{r:.2f} {r:.2f} 0 0 1 {cx - w / 2 + r:.2f} {by:.2f} Z"),
        circle(cx - w * 0.22, by - h * 0.02, h * 0.30),
        circle(cx + w * 0.04, by - h * 0.16, h * 0.40),
        circle(cx + w * 0.30, by + h * 0.02, h * 0.26),
    ]
    return " ".join(parts)


def rounded_square(cx, cy, size, r, deg):
    """Rounded square rotated by deg, as an explicit path (no transform)."""
    h = size / 2
    a = math.radians(deg)
    ca, sa = math.cos(a), math.sin(a)

    def pt(px, py):
        return cx + px * ca - py * sa, cy + px * sa + py * ca

    # corners of the rounded rect, clockwise, with quadratic corners
    k = r
    pts = [
        ((-h + k, -h), (-h + k, -h), (h - k, -h)),          # top edge
        ((h - k, -h), (h, -h), (h, -h + k)),                # top-right corner
        ((h, -h + k), (h, -h + k), (h, h - k)),             # right edge
        ((h, h - k), (h, h), (h - k, h)),                   # bottom-right
        ((h - k, h), (h - k, h), (-h + k, h)),              # bottom edge
        ((-h + k, h), (-h, h), (-h, h - k)),                # bottom-left
        ((-h, h - k), (-h, h - k), (-h, -h + k)),           # left edge
        ((-h, -h + k), (-h, -h), (-h + k, -h)),             # top-left
    ]
    d = []
    for i, (p0, c, p1) in enumerate(pts):
        x0, y0 = pt(*p0)
        x1, y1 = pt(*p1)
        if i == 0:
            d.append(f"M{x0:.2f} {y0:.2f}")
        if p0 == c == p1:
            d.append(f"L{x1:.2f} {y1:.2f}")
        else:
            xc, yc = pt(*c)
            d.append(f"Q{xc:.2f} {yc:.2f} {x1:.2f} {y1:.2f}")
    d.append("Z")
    return " ".join(d)


# --------------------------------------------------------------- geometry ---
# feather: leaf from bottom-left to top-right, kept from the previous mark
FEATHER = ("M284 744 C272 508 412 300 684 284 C704 508 548 716 284 744 Z")
SPINE = (312, 716, 592, 416)
NIB = (250, 780)

# foreground group is scaled about the centre so the hero stays inside the
# 66/108 adaptive safe circle
FG_SCALE = 0.85


def tx(x, y, s=FG_SCALE):
    return 512 + (x - 512) * s, 512 + (y - 512) * s


def fg_transform():
    return f"translate({512 - 512 * FG_SCALE:.2f} {512 - 512 * FG_SCALE:.2f}) scale({FG_SCALE})"


BACKDROP = cookie(512, 512, 430, 118, 12, phase=math.pi / 12)
MOON = (335, 325, 108)
CLOUD_A = cloud(690, 730, 470, 300)          # slate mass, bottom-right
CLOUD_B = cloud(272, 588, 340, 215)          # pink, tucked behind the feather
SEAL_PATH = rounded_square(NIB[0], NIB[1], 68, 16, 45)
SPINE_W = 38


# ------------------------------------------------------------------ layers ---
def layer_background(mono=False):
    if mono:
        return ""
    return f'''  <g id="background">
    <rect width="{S}" height="{S}" fill="{NAVY}"/>
    <path d="{BACKDROP}" fill="{NAVY_2}"/>
  </g>'''


def layer_foreground(mono=False):
    c_moon = INK if mono else CREAM
    c_cloud_a = INK if mono else SLATE
    c_cloud_b = INK if mono else PINK
    c_feather = INK if mono else PAPER
    c_cut = "black" if mono else NAVY
    c_seal = INK if mono else SEAL

    def cloud_fill(c):
        return f'fill="{c}"'

    mask = ""
    if mono:
        mask = f'''    <mask id="cut">
      <rect x="0" y="0" width="{S}" height="{S}" fill="white"/>
      <path d="M{SPINE[0]} {SPINE[1]} L{SPINE[2]} {SPINE[3]}" stroke="black" stroke-width="{SPINE_W}" stroke-linecap="round"/>
    </mask>
'''
    feather_mask = ' mask="url(#cut)"' if mono else ""

    return f'''  <g id="foreground" transform="{fg_transform()}">
{mask}    <circle cx="{MOON[0]}" cy="{MOON[1]}" r="{MOON[2]}" fill="{c_moon}"/>
    <path d="{CLOUD_A}" {cloud_fill(c_cloud_a)}/>
    <path d="{CLOUD_B}" {cloud_fill(c_cloud_b)}/>
    <path d="{FEATHER}" fill="{c_feather}"{feather_mask}/>
    <path d="M{SPINE[0]} {SPINE[1]} L{SPINE[2]} {SPINE[3]}" stroke="{c_cut}" stroke-width="{SPINE_W}" stroke-linecap="round"/>
    <path d="{SEAL_PATH}" fill="{c_seal}"/>
  </g>'''


def svg(background=True, foreground=True, mono=False, title="Ptilo"):
    body = []
    if background:
        body.append(layer_background(mono))
    if foreground:
        body.append(layer_foreground(mono))
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{S}" height="{S}" '
            f'viewBox="0 0 {S} {S}">\n'
            f'  <!-- {title} · Material 3 Expressive app icon · generated by gen_ptilo_icon.py -->\n'
            + "\n".join(body) + "\n</svg>\n")


def main():
    os.makedirs(OUT, exist_ok=True)
    files = {
        "ptilo_icon.svg": svg(title="Ptilo · full-bleed"),
        "ptilo_icon_background.svg": svg(foreground=False, title="Ptilo · adaptive background"),
        "ptilo_icon_foreground.svg": svg(background=False, title="Ptilo · adaptive foreground"),
        "ptilo_icon_monochrome.svg": svg(background=False, mono=True, title="Ptilo · monochrome"),
    }
    for name, content in files.items():
        with open(os.path.join(OUT, name), "w") as f:
            f.write(content)
        print("wrote", os.path.join(OUT, name))


if __name__ == "__main__":
    main()
