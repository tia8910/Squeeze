"""Renders the Play Store brand graphics with headless Chromium.

Run from the repository root: python3 store/src/brand.py
Makes store/icon-512.png (the Eclipse scan mark on its radial navy ground, full square, as Play
masks it itself) and store/feature-1024x500.png. The mark is built from the launch animation's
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


def feature_html():
    return f"""<!doctype html><html><head><meta charset="utf-8"><style>{CSS}
.f {{ width: 1024px; height: 500px; position: relative; overflow: hidden;
  background:
    radial-gradient(520px 380px at 78% 30%, rgba(23,104,255,.42) 0%, transparent 70%),
    radial-gradient(420px 320px at 8% 100%, rgba(16,53,127,.85) 0%, transparent 70%),
    linear-gradient(135deg, #081C45 0%, #050B18 70%); }}
.grid {{ position: absolute; inset: 0; opacity: .07;
  background-image: linear-gradient(#B9D3FF 1px, transparent 1px), linear-gradient(90deg, #B9D3FF 1px, transparent 1px);
  background-size: 40px 40px; mask-image: radial-gradient(600px 400px at 75% 45%, #000, transparent 75%); }}
.left {{ position: absolute; left: 72px; top: 0; bottom: 0; width: 520px; display: flex; flex-direction: column; justify-content: center; }}
.brand {{ display: flex; align-items: center; gap: 14px; }}
.brand b {{ font-family: O; font-weight: 800; font-size: 30px; letter-spacing: -0.5px; }}
.brand b span {{ color: #36A0FF; }}
h1 {{ font-family: O; font-weight: 800; font-size: 62px; line-height: 1.02; letter-spacing: -1.6px; margin-top: 30px; }}
h1 em {{ font-style: normal; background: linear-gradient(90deg, #7CC4FF, #36A0FF); -webkit-background-clip: text; color: transparent; }}
p {{ font-size: 21px; line-height: 1.45; color: #B9CCEB; margin-top: 18px; max-width: 470px; }}
.chips {{ display: flex; gap: 10px; margin-top: 24px; }}
.chips i {{ font-style: normal; font-size: 15px; font-weight: 700; letter-spacing: .6px; color: #D6E4FF;
  border: 1px solid rgba(185,211,255,.22); background: rgba(255,255,255,.04); padding: 8px 14px; border-radius: 99px; }}
.phone {{ position: absolute; right: 74px; top: 46px; width: 300px; height: 520px; border-radius: 46px;
  background: linear-gradient(180deg, #0E2552, #071430); border: 1.5px solid rgba(185,211,255,.22);
  box-shadow: 0 30px 80px rgba(0,0,0,.55), 0 0 90px rgba(23,104,255,.28), inset 0 1px 0 rgba(255,255,255,.08);
  padding: 30px 24px; }}
.phone .k {{ font-size: 11px; font-weight: 700; letter-spacing: 2px; color: #8FA6CC; }}
.phone .t {{ font-family: O; font-size: 22px; font-weight: 700; margin-top: 4px; }}
.ringbox {{ position: relative; width: 196px; height: 196px; margin: 22px auto 0; }}
.ringbox .n {{ position: absolute; inset: 0; display: flex; flex-direction: column; align-items: center; justify-content: center; }}
.ringbox .n b {{ font-family: O; font-weight: 700; font-size: 50px; letter-spacing: -1.5px; line-height: 1; }}
.ringbox .n b small {{ font-size: 22px; color: #8FA6CC; margin-left: 2px; }}
.ringbox .n span {{ font-size: 11px; font-weight: 700; letter-spacing: 2px; color: #8FA6CC; margin-top: 6px; }}
.chip {{ display: table; margin: 16px auto 0; font-size: 13px; font-weight: 700; color: #041431; background: #36A0FF; padding: 6px 12px; border-radius: 99px; }}
.stats {{ display: flex; margin-top: 20px; border-top: 1px solid rgba(185,211,255,.12); padding-top: 14px; }}
.stats div {{ flex: 1; }}
.stats div + div {{ border-left: 1px solid rgba(185,211,255,.12); padding-left: 12px; }}
.stats span {{ display: block; font-size: 10px; font-weight: 700; letter-spacing: 1.5px; color: #8FA6CC; }}
.stats b {{ font-family: O; font-size: 19px; font-weight: 600; }}
.stats b small {{ font-size: 11px; color: #8FA6CC; }}
</style></head><body><div class="f">
<div class="grid"></div>
<div class="left">
  <div class="brand">{mark(64)}<b>Squeeze<span> Fit</span></b></div>
  <h1>Body fat from<br><em>one photo.</em></h1>
  <p>Training, meals and your coach.<br>Stays on your phone.</p>
  <div class="chips"><i>BODY SCAN</i><i>COACH</i><i>MEAL PLAN</i></div>
</div>
<div class="phone">
  <div class="k">TUESDAY 15 DECEMBER</div>
  <div class="t">Good afternoon</div>
  <div class="ringbox">{ring_svg(13.5 * 1.9, 196)}
    <div class="n"><b>13.5<small>%</small></b><span>BODY FAT</span></div>
  </div>
  <div class="chip">&#8722;0.6 this week</div>
  <div class="stats">
    <div><span>WEIGHT</span><b>75.0 <small>kg</small></b></div>
    <div><span>LEAN</span><b>64.9 <small>kg</small></b></div>
  </div>
</div>
</div></body></html>"""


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
    render("feature-1024x500", feature_html(), 1024, 500)
