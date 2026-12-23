"""Renders the website's social card (web/static/og.png, 1200 x 630) with headless Chromium.

Run from the repository root: python3 store/src/build.py, then rebuild the site.
The store pictures are made by shots.py.
"""
import glob
import os
import pathlib
import subprocess

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[2]
OUT = ROOT / "store"
SRC = OUT / "src"
FONT = (ROOT / "app/src/main/res/font").as_uri()
ICON = (OUT / "icon-512.png").as_uri()
WEB_STATIC = ROOT / "web" / "static"


def find_chrome():
    """CHROME from the environment, else the newest Playwright Chromium on this machine."""
    if os.environ.get("CHROME"):
        return os.environ["CHROME"]
    found = sorted(glob.glob("/opt/pw-browsers/chromium-*/chrome-linux*/chrome"))
    if not found:
        raise SystemExit("No Chromium found: set CHROME to a Chrome or Chromium binary.")
    return found[-1]


CHROME = find_chrome()

CSS = f"""
@font-face {{ font-family: J; src: url({FONT}/inter.ttf); font-weight: 100 900; }}
* {{ box-sizing: border-box; margin: 0; padding: 0; }}
body {{ font-family: J; color: #081C45; overflow: hidden; }}
"""

LOCK = '<svg width="24" height="24" viewBox="0 0 24 24"><rect x="5" y="10.5" width="14" height="10" rx="2.5" fill="none" stroke="#fff" stroke-width="2"/><path d="M8.5 10.5V8a3.5 3.5 0 017 0v2.5" fill="none" stroke="#fff" stroke-width="2" stroke-linecap="round"/></svg>'


# The website's social card (Open Graph and Twitter), 1200 x 630.
OG = f"""
<div style="width:1200px;height:630px;position:relative;overflow:hidden;color:#fff;
  background: radial-gradient(620px 480px at 92% 0%, #2f7dff, transparent 65%),
              linear-gradient(135deg,#0b2a6b,#081C45 70%);">
  <img src="{ICON}" style="position:absolute;right:100px;top:155px;width:320px;height:320px;border-radius:72px;box-shadow:0 30px 80px rgba(0,0,0,.45)">
  <div style="position:absolute;left:80px;top:120px;width:640px">
    <div style="font-weight:700;font-size:22px;letter-spacing:6px;color:#8DB3FF">SQUEEZE FIT</div>
    <div style="font-weight:800;font-size:62px;line-height:1.08;margin-top:18px">Body fat from a photo. Workouts, form coach and meals.</div>
    <div style="display:inline-flex;align-items:center;gap:12px;margin-top:32px;background:rgba(255,255,255,.12);
      border:1px solid rgba(255,255,255,.25);border-radius:99px;padding:14px 26px;font-weight:700;font-size:24px">
      {LOCK} Photos stay on your phone</div>
  </div>
</div>"""


def render(name, body, w, h, out=None):
    html = SRC / f"{name}.html"
    png = out or OUT / f"{name}.png"
    html.write_text(f"<!doctype html><meta charset=utf-8><style>{CSS}</style><body>{body}</body>")
    subprocess.run([CHROME, "--headless=new", "--no-sandbox", "--hide-scrollbars", "--disable-gpu",
                    f"--window-size={w},{h + 300}", f"--screenshot={png}", html.as_uri()],
                   check=True, capture_output=True)
    html.unlink()
    # Headless Chromium's viewport is shorter than its window, so render tall and crop.
    Image.open(png).crop((0, 0, w, h)).convert("RGB").save(png)


if __name__ == "__main__":
    render("og", OG, 1200, 630, out=WEB_STATIC / "og.png")
    print("done")
