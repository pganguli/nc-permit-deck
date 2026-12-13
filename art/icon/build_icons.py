#!/usr/bin/env python3
"""Generates the app icon from one set of shapes.

Writes, relative to the repo root:
  art/icon/*.svg                      SVG sources (foreground, monochrome, full icon)
  public/favicon.svg                  browser tab icon (rounded square)
  public/icons/icon-{192,512}.png     web app manifest icons (rounded square, transparent corners)
  public/icons/maskable-512.png       full-bleed icon that launchers crop to their own shape
  public/icons/apple-touch-icon.png   180x180 full-bleed square; iOS rounds the corners itself

Requires Inkscape (PNG rendering). Run from anywhere: python3 art/icon/build_icons.py
Coordinates use a 108x108 canvas; artwork stays inside the central 66 units, which is within the
safe zone of maskable icons.
"""
import pathlib
import subprocess
import tempfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
PUBLIC = ROOT / "public"

NAVY = "#112847"
BLUE = "#3D8BD9"
WHITE = "#FFFFFF"
INK = "#0E2442"

C = 54.0  # canvas center
HALF = 26.0  # diamond half-diagonal
CORNER = 5.5  # distance from a vertex where the rounded corner starts


def diamond_path() -> str:
    """Rotated square with rounded corners (quadratic curve at each vertex)."""
    v = [(C, C - HALF), (C + HALF, C), (C, C + HALF), (C - HALF, C)]

    def toward(a, b, d):
        (ax, ay), (bx, by) = a, b
        length = ((bx - ax) ** 2 + (by - ay) ** 2) ** 0.5
        return ax + (bx - ax) * d / length, ay + (by - ay) * d / length

    parts = []
    for i, p in enumerate(v):
        prev, nxt = v[i - 1], v[(i + 1) % 4]
        start, end = toward(p, prev, CORNER), toward(p, nxt, CORNER)
        parts.append(("M" if i == 0 else "L") + f"{start[0]:.2f},{start[1]:.2f}")
        parts.append(f"Q{p[0]:.2f},{p[1]:.2f} {end[0]:.2f},{end[1]:.2f}")
    return " ".join(parts) + " Z"


DIAMOND = diamond_path()
WHEEL_C, WHEEL_R = (C, 49.5), 10.0
# The road widens toward the viewer: a filled band between two edges, with a center line.
ROAD_EDGE_TOP = "M22,75 C36,63 54,56 85,48"
ROAD_EDGE_BOTTOM = "M41,93 C50,74 62,63 87,52.5"
ROAD_FILL = "M22,75 C36,63 54,56 85,48 L87,52.5 C62,63 50,74 41,93 Z"
ROAD_CENTER = "M31.5,84 C43,68.5 58,59.5 86,50.2"


def circle_path(cx, cy, r):
    return f"M{cx - r:.2f},{cy:.2f} a{r:.2f},{r:.2f} 0 1,0 {2 * r:.2f},0 a{r:.2f},{r:.2f} 0 1,0 {-2 * r:.2f},0 Z"


def spokes_path():
    cx, cy = WHEEL_C
    r = WHEEL_R
    return f"M{cx - r:.2f},{cy:.2f} L{cx + r:.2f},{cy:.2f} M{cx:.2f},{cy:.2f} L{cx:.2f},{cy + r:.2f}"


# Each layer: (path, fill, stroke, stroke width, clipped to the diamond)
FOREGROUND = [
    (DIAMOND, WHITE, None, 0, False),
    (circle_path(*WHEEL_C, WHEEL_R), None, BLUE, 3.4, False),
    (spokes_path(), None, BLUE, 2.8, False),
    (circle_path(*WHEEL_C, 3.0), INK, None, 0, False),
    (ROAD_FILL, WHITE, None, 0, True),
    (ROAD_EDGE_TOP, None, BLUE, 2.4, True),
    (ROAD_EDGE_BOTTOM, None, BLUE, 2.4, True),
    (ROAD_CENTER, None, BLUE, 1.5, True),
    (DIAMOND, None, BLUE, 3.4, False),
]
# Single-color line art (no white fill), for themed or monochrome uses.
MONOCHROME = [
    (DIAMOND, None, WHITE, 3.4, False),
    (circle_path(*WHEEL_C, WHEEL_R), None, WHITE, 3.4, False),
    (spokes_path(), None, WHITE, 2.8, False),
    (circle_path(*WHEEL_C, 3.0), WHITE, None, 0, False),
    (ROAD_EDGE_TOP, None, WHITE, 2.4, True),
    (ROAD_EDGE_BOTTOM, None, WHITE, 2.4, True),
]


def svg(layers, background=None, view="0 0 108 108", size=108):
    out = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="{view}">',
           f'  <defs><clipPath id="diamond"><path d="{DIAMOND}"/></clipPath></defs>']
    if background:
        out.append(f'  <rect x="0" y="0" width="108" height="108" fill="{background}"/>')
    for d, fill, stroke, width, clip in layers:
        attrs = [f'd="{d}"', f'fill="{fill or "none"}"']
        if stroke:
            attrs += [f'stroke="{stroke}"', f'stroke-width="{width}"', 'stroke-linecap="round"', 'stroke-linejoin="round"']
        if clip:
            attrs.append('clip-path="url(#diamond)"')
        out.append(f'  <path {" ".join(attrs)}/>')
    out.append("</svg>")
    return "\n".join(out) + "\n"


def render(svg_text, png_path, size):
    png_path.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile("w", suffix=".svg", delete=False) as f:
        f.write(svg_text)
    subprocess.run(["inkscape", f.name, "--export-type=png", f"--export-filename={png_path}",
                    f"--export-width={size}", f"--export-height={size}"],
                   check=True, capture_output=True)
    pathlib.Path(f.name).unlink()


def with_mask(svg_text, mask):
    """Clips the background square to `mask` (an SVG shape on the 108 canvas)."""
    svg_text = svg_text.replace("<defs>", f'<defs><clipPath id="mask">{mask}</clipPath>', 1)
    return svg_text.replace('<rect x="0" y="0" width="108"',
                            '<rect clip-path="url(#mask)" x="0" y="0" width="108"', 1)


def main():
    art = ROOT / "art/icon"
    (art / "foreground.svg").write_text(svg(FOREGROUND))
    (art / "monochrome.svg").write_text(svg(MONOCHROME))
    # The central 72x72 of the canvas, which is what launchers show after masking.
    full = svg(FOREGROUND, background=NAVY, view="18 18 72 72", size=512)
    (art / "ic_launcher.svg").write_text(full)

    rounded = with_mask(full, '<rect x="18" y="18" width="72" height="72" rx="16"/>')
    (PUBLIC / "favicon.svg").write_text(rounded)
    icons = PUBLIC / "icons"
    render(rounded, icons / "icon-192.png", 192)
    render(rounded, icons / "icon-512.png", 512)
    # Maskable icons must fill the square; the diamond (radius 26 of 84) stays inside the 40% safe circle.
    render(svg(FOREGROUND, background=NAVY, view="12 12 84 84", size=512), icons / "maskable-512.png", 512)
    render(full, icons / "apple-touch-icon.png", 180)


if __name__ == "__main__":
    main()
