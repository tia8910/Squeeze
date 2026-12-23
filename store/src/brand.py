"""Renders the Play Store brand graphics with headless Chromium.

Run from the repository root: python3 store/src/brand.py
Makes store/icon-512.png (the Eclipse scan mark on its radial navy ground, full square, as Play
masks it itself). shots.py makes the feature graphic. The mark is built from the launch animation's
own layers, so it matches the app icon exactly.
"""
import glob
import os
import pathlib
import subprocess
import tempfile

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[2]
OUT = ROOT / "store"
RES = ROOT / "app/src/main/res/drawable-nodpi"
FONT = (ROOT / "app/src/main/res/font").as_uri()


def find_chrome():
    """CHROME from the environment, else the newest Playwright Chromium on this machine."""
    if os.environ.get("CHROME"):
        return os.environ["CHROME"]
    found = sorted(glob.glob("/opt/pw-browsers/chromium-*/chrome-linux*/chrome"))
    if not found:
        raise SystemExit("No Chromium found: set CHROME to a Chrome or Chromium binary.")
    return found[-1]


CHROME = find_chrome()


def layer(name):
    return (RES / f"launch_{name}.webp").as_uri()


def mark(size):
    """The still mark: disc, halo, figure, the hologram band across the chest, the scan line and
    the energy, as the launch animation rests. [size] is the 24 unit artwork's box in px."""
    u = size / 24
    band_top = 10.9 * u
    band_h = 3.8 * u
    line_y = 12.7 * u
    return f"""
<div class="mark" style="width:{size}px;height:{size}px">
  <img src="{layer('disc')}">
  <img src="{layer('halo')}">
  <img src="{layer('figure')}">
  <img src="{layer('holo')}" style="clip-path: inset({band_top}px 0 {size - band_top - band_h}px 0)">
  <i class="beam" style="top:{line_y - 0.25 * u}px;height:{0.5 * u}px;left:{1.2 * u}px;right:{1.2 * u}px"></i>
  <i class="beam core" style="top:{line_y - 0.05 * u}px;height:{0.1 * u}px;left:{1.2 * u}px;right:{1.2 * u}px"></i>
  <img src="{layer('energy')}">
</div>"""


CSS = f"""
@font-face {{ font-family: J; src: url({FONT}/inter.ttf); font-weight: 100 900; }}
@font-face {{ font-family: O; src: url({FONT}/outfit.ttf); font-weight: 100 900; }}
* {{ box-sizing: border-box; margin: 0; padding: 0; }}
html, body {{ background: #050B18; overflow: hidden; }}
body {{ font-family: J; color: #fff; }}
.mark {{ position: relative; flex: none; }}
.mark img {{ position: absolute; inset: 0; width: 100%; height: 100%; }}
.mark .beam {{ position: absolute; background: rgba(191,230,255,.33); border-radius: 99px; }}
.mark .beam.core {{ background: #E3F4FF; }}
"""


def icon_html():
    return f"""<!doctype html><html><head><meta charset="utf-8"><style>{CSS}
.ground {{ width: 512px; height: 512px; display: grid; place-items: center;
  background: radial-gradient(circle at 50% 42.6%, #10357F 0%, #081C45 55%, #050B18 100%); }}
</style></head><body><div class="ground">{mark(392)}</div></body></html>"""


def ring_svg(pct, d):
    r = d / 2 - 14
    c = 2 * 3.14159265 * r
    on = c * pct / 40
    return f"""<svg width="{d}" height="{d}" viewBox="0 0 {d} {d}" style="position:absolute;inset:0">
  <defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0" stop-color="#7CC4FF"/><stop offset="1" stop-color="#1768FF"/></linearGradient></defs>
  <circle cx="{d/2}" cy="{d/2}" r="{r}" fill="none" stroke="rgba(185,211,255,.14)" stroke-width="14"/>
  <circle cx="{d/2}" cy="{d/2}" r="{r}" fill="none" stroke="url(#g)" stroke-width="14" stroke-linecap="round"
    stroke-dasharray="{on} {c}" transform="rotate(-90 {d/2} {d/2})"/>
</svg>"""


def render(name, html, w, h):
    tmp = pathlib.Path(tempfile.mkdtemp())
    page = tmp / f"{name}.html"
    page.write_text(html)
    png = OUT / f"{name}.png"
    subprocess.run([CHROME, "--headless=new", "--no-sandbox", "--hide-scrollbars", "--disable-gpu",
                    "--force-device-scale-factor=1", "--virtual-time-budget=3000",
                    f"--window-size={w},{h + 300}", f"--screenshot={png}", page.as_uri()],
                   check=True, capture_output=True)
    Image.open(png).crop((0, 0, w, h)).convert("RGB").save(png, optimize=True)
    print("wrote", png)


if __name__ == "__main__":
    render("icon-512", icon_html(), 512, 512)
