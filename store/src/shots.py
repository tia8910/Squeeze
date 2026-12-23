"""Renders the eight Play Store phone pictures (1080 x 1920) and the feature graphic (1024 x 500).

Run from the repository root: python3 store/src/shots.py [out_dir]

The eight are one long picture: a steel barbell runs through all of them, so swiping walks along
the bar. Every phone shows a real capture of the app (store/src/phone, made by
tools/store/capture.py); the coach is the app's own art (store/src/art).
"""
import glob
import os
import pathlib
import subprocess
import sys

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[2]
SRC = ROOT / "store" / "src"
SMALL = "PREVIEW" not in os.environ  # set PREVIEW for a quick look: bigger files, same picture
OUT = (pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "store").resolve()
FONT = (ROOT / "app/src/main/res/font").as_uri()
RES = (ROOT / "app/src/main/res/drawable-nodpi").as_uri()
ART = (SRC / "art").as_uri()
CAP = (SRC / "phone").as_uri()
W, H, N = 1080, 1920, 8
BAR = 1240  # the barbell's middle


def find_chrome():
    if os.environ.get("CHROME"):
        return os.environ["CHROME"]
    found = sorted(glob.glob("/opt/pw-browsers/chromium-*/chrome-linux*/chrome"))
    if not found:
        raise SystemExit("No Chromium found: set CHROME to a Chrome or Chromium binary.")
    return found[-1]


CSS = f"""
@font-face {{ font-family: O; src: url({FONT}/outfit.ttf); font-weight: 100 900; }}
@font-face {{ font-family: I; src: url({FONT}/inter.ttf); font-weight: 100 900; }}
* {{ box-sizing: border-box; margin: 0; padding: 0; }}
body {{ background: #050B18; overflow: hidden; font-family: I; color: #fff; }}
#row {{ position: relative; height: {H}px; overflow: hidden; background: linear-gradient(180deg, #0A2256 0%, #081C45 26%, #050B18 74%, #03060E 100%); }}
.f {{ position: absolute; top: 0; width: {W}px; height: {H}px; }}
.clip {{ overflow: hidden; }}
.cap {{ position: absolute; left: 0; right: 0; top: 104px; text-align: center; z-index: 20; }}
.cap h1 {{ font-family: O; font-weight: 700; font-size: 122px; line-height: .98; letter-spacing: -4px; text-shadow: 0 6px 40px rgba(3,8,20,.75); }}
.cap h1 b {{ font-weight: 700; background: linear-gradient(180deg, #A9DBFF, #2F8DFF); -webkit-background-clip: text; color: transparent; text-shadow: none; filter: drop-shadow(0 6px 24px rgba(3,8,20,.6)); }}
.cap p {{ font-weight: 500; font-size: 38px; color: #C9DBF7; margin-top: 26px; text-shadow: 0 2px 18px rgba(3,8,20,.9); }}
.beam {{ position: absolute; top: -140px; width: 620px; height: 1500px; transform-origin: 50% 0; filter: blur(34px); }}
.beam i {{ position: absolute; inset: 0; background: linear-gradient(180deg, rgba(90,165,255,.50), rgba(23,104,255,.12) 55%, transparent 88%); clip-path: polygon(46% 0, 54% 0, 100% 100%, 0 100%); }}
.glow {{ position: absolute; border-radius: 50%; filter: blur(90px); }}
.floor {{ position: absolute; left: 0; right: 0; bottom: 0; height: 520px; background: radial-gradient(60% 90% at 50% 100%, rgba(23,104,255,.32), transparent 70%); }}
/* the barbell */
.bar {{ position: absolute; height: 46px; top: {BAR - 23}px; border-radius: 6px; z-index: 5;
  background: linear-gradient(180deg, #55627C 0%, #E9F1FC 16%, #FFFFFF 24%, #B6C3D8 40%, #6E7D98 62%, #3A465E 82%, #8291AC 100%); box-shadow: 0 26px 40px rgba(0,0,0,.5); }}
.knurl {{ position: absolute; height: 46px; top: {BAR - 23}px; z-index: 6; opacity: .55; mix-blend-mode: multiply;
  background: repeating-linear-gradient(52deg, transparent 0 5px, rgba(20,30,52,.8) 5px 7px), repeating-linear-gradient(-52deg, transparent 0 5px, rgba(20,30,52,.8) 5px 7px); }}
.pl {{ position: absolute; z-index: 7; border-radius: 26px; box-shadow: 0 40px 70px rgba(0,0,0,.6), inset 0 0 0 2px rgba(255,255,255,.12); }}
.pl.b {{ background: linear-gradient(90deg, #0A3FB0 0%, #2F86FF 14%, #7FBEFF 24%, #1F6DFB 40%, #1257DB 66%, #08308C 100%); }}
.pl.s {{ background: linear-gradient(90deg, #54617B 0%, #D9E4F4 18%, #FFFFFF 28%, #A9B7CD 46%, #71809B 72%, #3A465E 100%); border-radius: 14px; }}
/* the phone */
.ph {{ position: absolute; z-index: 12; width: 660px; height: 1432px; border-radius: 92px; padding: 15px;
  background: linear-gradient(120deg, #EAF1FB 0%, #8A98B1 12%, #3B475F 30%, #AAB8CE 52%, #56637C 72%, #DCE6F5 92%, #7C8AA4 100%);
  box-shadow: 0 70px 120px rgba(0,0,0,.72), 0 0 150px rgba(40,120,255,.30); }}
.ph .in {{ width: 100%; height: 100%; background: #02050C; border-radius: 78px; padding: 9px; }}
.ph .sc {{ width: 100%; height: 100%; border-radius: 70px; overflow: hidden; position: relative; background: #050B18; }}
.ph img {{ width: 100%; display: block; }}
.ph .cam {{ position: absolute; left: 50%; top: 21px; width: 24px; height: 24px; margin-left: -12px; border-radius: 50%; background: #01030A; box-shadow: inset 0 0 0 4px #0B1428; z-index: 3; }}
.ph .sh {{ position: absolute; inset: 0; background: linear-gradient(118deg, rgba(255,255,255,.13) 0%, rgba(255,255,255,.03) 24%, transparent 25%); }}
.ic {{ position: absolute; z-index: 14; filter: drop-shadow(0 34px 40px rgba(0,0,0,.6)); }}
.fade {{ position: absolute; inset: 0; z-index: 9; }}
"""


def cap(a, b, p):
    return f"<div class='cap'><h1>{a}<br><b>{b}</b></h1><p>{p}</p></div>"


def phone(img, x, y, turn=0, scale=1.0, z=12, tilt=""):
    return (f"<div class='ph' style='left:{x}px;top:{y}px;z-index:{z};transform:perspective(2600px) {tilt} rotate({turn}deg) scale({scale})'>"
            f"<div class='in'><div class='sc'><img src='{CAP}/{img}.jpg'><div class='cam'></div><div class='sh'></div></div></div></div>")


def tile(name, x, y, size, turn=0, gold=False, z=14):
    """One of the app's own steel icons, at poster size."""
    t = "gold" if gold else "steel"
    return (f"<div class='ic' style='left:{x}px;top:{y}px;width:{size}px;height:{size}px;transform:rotate({turn}deg);z-index:{z}'>"
            f"<img src='{ART}/tile_{t}.png' style='position:absolute;width:100%'><img src='{ART}/{name}.png' style='position:absolute;width:100%'></div>")


def plates(x, sizes, kind="b"):
    """Plates standing on the bar, seen from the side like in the app's own training week."""
    out, at = [], x
    for w, h, k in sizes:
        out.append(f"<div class='pl {k}' style='left:{at}px;width:{w}px;height:{h}px;top:{BAR - h // 2}px'></div>")
        at += w + 6
    return "".join(out)


def hologram(cx, top, tall, soft, colour, seed=1):
    """The coach in points of light, from the app's own figure; [soft] fills the middle out."""
    import math
    import random
    d = (ROOT / "app/src/main/res/raw/holo_coach.bin").read_bytes()
    r = random.Random(seed)
    out = []
    s = lambda i: int.from_bytes(d[i:i + 2], "big", signed=True)
    for i in range(0, len(d) - 6, 7):
        x, y, light = s(i), s(i + 2), d[i + 6]
        waist = math.exp(-((y - 430) / 120) ** 2) if abs(x) < 150 else 0
        x *= 1 + soft * (.10 + .55 * waist)
        px, py = cx + x / 1000 * tall, top + y / 1000 * tall
        out.append(f"<circle cx='{px:.1f}' cy='{py:.1f}' r='{2.0 + light / 255 * 3.4 + r.random():.1f}' opacity='{.45 + .55 * light / 255:.2f}'/>")
    return (f"<svg style='position:absolute;left:0;top:0;z-index:4;filter:drop-shadow(0 0 14px {colour})' width='{W}' height='{H}'>"
            f"<g fill='{colour}'>{''.join(out)}</g></svg>")


def photo(name, style):
    return f"<div style=\"position:absolute;background:url({ART}/{name}.jpg) center/cover;{style}\"></div>"


def soft(top, left, right):
    """Fades a photo into the night around it, by shares of its own size."""
    return (f"-webkit-mask-image:linear-gradient(180deg,transparent 0,#000 {top}%,#000 88%,transparent 100%),linear-gradient(90deg,transparent 0,#000 {left}%,#000 {100 - right}%,transparent 100%);"
            "-webkit-mask-composite:source-in;mask-composite:intersect")


def frames():
    f = []
    # 1. The scan light turns the statue into the man.
    f.append(photo("hero", f"left:-90px;top:360px;width:1040px;height:1849px;z-index:8;{soft(5, 0, 22)}")
             + "<div style='position:absolute;inset:0;z-index:7;background:linear-gradient(180deg,transparent 12%,rgba(3,7,24,.96) 25%);-webkit-mask-image:linear-gradient(90deg,#000 70%,transparent)'></div>"
             + "<div class='fade' style='background:linear-gradient(180deg,transparent 62%,rgba(3,6,14,.75) 100%)'></div>"
             + phone("result_0", 442, 860, 7, .76, 13, "rotateY(-14deg)")
             + cap("Your body fat", "from one photo", "Lean mass and your main muscles too"))
    # 2. Muscle by muscle.
    f.append(photo("statue", f"left:-225px;top:400px;width:960px;height:1707px;z-index:8;{soft(4, 20, 14)}")
             + phone("result_2", 302, 470, 4, .94, 12, "rotateY(-10deg)")
             + cap("Your muscles", "read one by one", "See what is strong and what to build next"))
    # 3. The steel doors.
    f.append(f"<div style='position:absolute;inset:0;z-index:9;overflow:hidden'>{door(-1)}{door(1)}</div>"
             + phone("saved_0", 210, 462, 0, .92)
             + cap("Your week", "opens after a scan", "Training and meals built from your number"))
    # 4. The app's own bar meets the bar.
    f.append(phone("train_0", 210, 696, 0, .98)
             + cap("Loaded for", "your sport", "Gym, calisthenics, running, yoga and more"))
    # 5. The coach holds the bar of the whole row.
    f.append(photo("deadlift", f"left:98px;top:384px;width:866px;height:1470px;background-size:cover;background-position:50% 30%;transform:rotate(1.6deg);z-index:8;{soft(6, 5, 7)}")
             + f"<div style='position:absolute;inset:0;z-index:9'>{plates(920, [(60, 560, 'b'), (40, 380, 'b'), (24, 170, 's')])}</div>"
             + "<div class='fade' style='background:linear-gradient(180deg,transparent 78%,rgba(3,6,14,.7) 100%)'></div>"
             + phone("form_0", 610, 1290, 8, .60, 13, "rotateY(-12deg)")
             + cap("You lift.", "He counts.", "A coach who calls your reps and your form out loud"))
    # 6. Fuel.
    f.append(phone("fuel_0", 210, 470, -3, .95)
             + tile("fuel", 20, 1330, 300, -12) + tile("drop", 800, 560, 230, 13) + tile("basket", 790, 1420, 270, 10)
             + cap("Eat what you like", "hit what you need", "Meals from your foods, down to the vitamins"))
    # 7. The road.
    f.append(hologram(290, 500, 1260, .15, "#62BBFF", 2)
             + phone("road_0", 390, 520, 4, .92, 12, "rotateY(-8deg)")
             + cap("See where", "your road leads", "Your goal, your date, every week between"))
    # 8. It stays here.
    f.append(f"<div class='ic' style='left:130px;top:{BAR - 410}px;width:820px;height:820px;z-index:10'><img src='{ART}/plate.png' style='width:100%'></div>"
             + tile("lock", 340, BAR - 200, 400, 0, z=15)
             + cap("It stays on", "your phone", "Photos and videos are read here and kept here")
             + "<div style='position:absolute;left:0;right:0;bottom:120px;text-align:center;z-index:20'>"
             + f"<img src='{ART}/logo.png' style='height:150px;vertical-align:middle'><span style='font-family:O;font-weight:700;font-size:78px;letter-spacing:-2px;vertical-align:middle;margin-left:22px'>Squeeze <span style='color:#36A0FF'>Fit</span></span></div>")
    return f


def door(side):
    x = -330 if side < 0 else W - 300
    rivets = "".join(f"<i style='position:absolute;{e}:34px;{v}:34px;width:34px;height:34px;border-radius:50%;background:radial-gradient(circle at 35% 30%,#fff,#93A2BB 45%,#3B475F)'></i>"
                     for e in ("left", "right") for v in ("top", "bottom"))
    return (f"<div style='position:absolute;left:{x}px;top:400px;width:630px;height:1400px;border-radius:44px;transform:perspective(1500px) rotateY({-side * 26}deg);transform-origin:{'left' if side < 0 else 'right'} center;"
            "background:repeating-linear-gradient(90deg,rgba(255,255,255,.07) 0 2px,transparent 2px 7px),linear-gradient(115deg,#6D7C97 0%,#DDE7F5 22%,#A7B5CC 36%,#66758F 54%,#C4D0E3 72%,#75849E 100%);"
            f"box-shadow:0 60px 100px rgba(0,0,0,.7),inset 0 0 0 3px rgba(255,255,255,.35)'>{rivets}</div>")


def page():
    beams = "".join(f"<div class='beam' style='left:{x}px;transform:rotate({a}deg)'><i></i></div>"
                    for x, a in ((900, 14), (1500, -16), (2500, 12), (3100, -10), (3900, 14), (4500, -14), (5900, 13), (6500, -12), (7300, 10), (7900, -12)))
    glows = "".join(f"<div class='glow' style='left:{i * W + 140}px;top:700px;width:800px;height:800px;background:rgba(23,104,255,.30)'></div>" for i in range(N))
    joins = plates(W * 1 - 92, [(24, 170, "s"), (60, 560, "b"), (60, 560, "b"), (40, 380, "b"), (30, 150, "s")])
    joins += plates(W * 4 - 30 - 118, [(24, 170, "s"), (40, 380, "b"), (60, 540, "b"), (24, 170, "s")])
    joins += plates(W * 6 - 96, [(24, 170, "s"), (60, 560, "b"), (60, 560, "b"), (24, 170, "s")])
    joins += plates(W * 7 - 80, [(24, 170, "s"), (44, 420, "b"), (44, 420, "b"), (24, 170, "s")])
    bar = f"<div class='bar' style='left:{W - 260}px;width:{W * 6 + 760}px'></div>"
    knurls = "".join(f"<div class='knurl' style='left:{x}px;width:{w}px'></div>" for x, w in ((W * 2 - 190, 380), (W * 3 - 190, 380), (W * 3 + 900, 90), (W * 5 - 60, 120)))
    fs = "".join(f"<div class='f' style='left:{i * W}px'>{x}</div>" for i, x in enumerate(frames()))
    return f"<style>{CSS}</style><body><div id='row' style='width:{W * N}px'>{glows}{beams}{bar}{knurls}{joins}<div class='floor'></div>{fs}</div>"


def feature():
    return f"""<style>{CSS}
    #g {{ position:relative;width:1024px;height:500px;overflow:hidden;background:linear-gradient(100deg,#050B18 0%,#081C45 60%,#0A2A6A 100%) }}</style>
    <body><div id='g'>
    <div class='beam' style='left:380px;top:-80px;height:760px;width:380px;transform:rotate(12deg)'><i></i></div>
    <div class='bar' style='top:392px;height:26px;left:-10px;width:1050px;z-index:2'></div>
    {photo("hero", "right:-40px;top:-58px;width:620px;height:1102px;z-index:4;-webkit-mask-image:linear-gradient(90deg,transparent 4%,#000 34%)")}
    <div style='position:absolute;inset:0;z-index:5;background:linear-gradient(90deg,rgba(5,11,24,.9) 0%,rgba(5,11,24,.45) 42%,transparent 60%)'></div>
    <div style='position:absolute;left:62px;top:70px;z-index:9;white-space:nowrap'>
      <img src='{ART}/logo.png' style='height:62px;vertical-align:middle'><span style='font-family:O;font-weight:700;font-size:35px;letter-spacing:-1px;vertical-align:middle;margin-left:12px'>Squeeze <span style='color:#36A0FF'>Fit</span></span>
      <div style='font-family:O;font-weight:700;font-size:82px;line-height:.98;letter-spacing:-3px;margin-top:34px'>Know your body.<br><span style='background:linear-gradient(180deg,#A9DBFF,#2F8DFF);-webkit-background-clip:text;color:transparent'>Train for it.</span></div>
      <div style='font-size:24px;font-weight:500;color:#C9DBF7;margin-top:22px'>Body fat from one photo, then a plan built for you</div>
    </div></div>"""


def shoot(html, w, h, out):
    p = OUT / "_page.html"
    p.write_text(html)
    subprocess.run([find_chrome(), "--headless", "--no-sandbox", "--hide-scrollbars", "--allow-file-access-from-files", "--force-device-scale-factor=1",
                    f"--window-size={w},{h}", "--virtual-time-budget=9000", f"--screenshot={out}", p.as_uri()], check=True, capture_output=True)
    p.unlink()


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    row = OUT / "_row.png"
    shoot(page(), W * N, H, row)
    im = Image.open(row).convert("RGB")
    for i in range(N):
        im.crop((i * W, 0, (i + 1) * W, H)).save(OUT / f"screenshot-{i + 1}.png", optimize=SMALL)
    row.unlink()
    shoot(feature(), 1024, 500, OUT / "feature-1024x500.png")
    f = OUT / "feature-1024x500.png"
    Image.open(f).convert("RGB").save(f, optimize=SMALL)


if __name__ == "__main__":
    main()
