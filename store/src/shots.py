"""Renders the eight Play Store phone screenshots (1080 x 1920) in store/.

Run from the repository root: python3 store/src/shots.py
Night ground, a headline, and the app's real light screens drawn in HTML with sample numbers.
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


def find_chrome():
    if os.environ.get("CHROME"):
        return os.environ["CHROME"]
    found = sorted(glob.glob("/opt/pw-browsers/chromium-*/chrome-linux*/chrome"))
    if not found:
        raise SystemExit("No Chromium found: set CHROME to a Chrome or Chromium binary.")
    return found[-1]


CHROME = find_chrome()

CSS = f"""
@font-face {{ font-family: I; src: url({FONT}/inter.ttf); font-weight: 100 900; }}
* {{ box-sizing: border-box; margin: 0; padding: 0; }}
body {{ font-family: I; color: #081C45; overflow: hidden; background: #050B18; }}
.shot {{ width: 1080px; height: 1920px; position: relative; overflow: hidden;
  background: radial-gradient(900px 760px at 78% 6%, rgba(23,104,255,.55), transparent 62%),
              radial-gradient(700px 700px at 0% 100%, rgba(54,160,255,.22), transparent 60%),
              linear-gradient(180deg, #081C45 0%, #050B18 72%); }}
.shot:after {{ content: ""; position: absolute; inset: 0; pointer-events: none;
  background: radial-gradient(1200px 500px at 50% 112%, rgba(23,104,255,.25), transparent 70%); }}
.cap {{ position: absolute; top: 132px; left: 96px; right: 96px; color: #fff; z-index: 3; }}
.cap.center {{ text-align: center; }}
.kick {{ font-weight: 700; font-size: 26px; letter-spacing: 7px; color: #7FB2FF; }}
.cap h1 {{ font-weight: 800; font-size: 86px; line-height: 1.04; letter-spacing: -2.5px; margin-top: 22px; }}
.cap p {{ font-size: 36px; line-height: 1.35; color: #B9CBEA; margin-top: 22px; font-weight: 500; }}
.gold {{ color: #F5C55E; }}
/* phone */
.ph {{ position: absolute; width: 390px; height: 844px; transform-origin: top left; z-index: 2;
  border-radius: 54px; padding: 9px; background: linear-gradient(145deg, #2A3450, #0A0F1E 40%, #1A2338);
  box-shadow: 0 0 0 1.5px rgba(255,255,255,.10), 0 50px 90px rgba(0,0,0,.55), 0 0 120px rgba(23,104,255,.25); }}
.scr {{ width: 100%; height: 100%; border-radius: 46px; overflow: hidden; position: relative; background: #F4F7FC; }}
.scr.dark {{ background: #050B18; color: #fff; }}
.notch {{ position: absolute; top: 10px; left: 50%; width: 96px; height: 26px; margin-left: -48px; border-radius: 14px; background: #050B18; z-index: 9; }}
.sb {{ position: relative; z-index: 8; display: flex; justify-content: space-between; align-items: center; padding: 14px 30px 0; font-size: 13px; font-weight: 700; height: 40px; }}
.bat {{ width: 24px; height: 11px; border: 1.5px solid currentColor; border-radius: 3px; position: relative; opacity: .85; }}
.bat:after {{ content: ""; position: absolute; left: 1.5px; top: 1.5px; bottom: 1.5px; width: 70%; background: currentColor; border-radius: 1px; }}
.pad {{ padding: 8px 18px 0; }}
.card {{ background: #fff; border: 1px solid #DCE4F2; border-radius: 24px; padding: 16px; margin-top: 12px; box-shadow: 0 2px 10px rgba(8,28,69,.04); }}
.eb {{ font-size: 10.5px; font-weight: 700; letter-spacing: 1.6px; color: #6B7A99; }}
.t {{ font-size: 15px; font-weight: 700; }}
.s {{ font-size: 12px; color: #5B6A88; }}
.date {{ font-size: 11px; font-weight: 600; letter-spacing: 1.8px; color: #6B7A99; }}
.hi {{ font-size: 25px; font-weight: 700; letter-spacing: -.6px; margin-top: 2px; }}
.pro {{ display: inline-flex; align-items: center; gap: 5px; border: 1px solid #86590A; color: #86590A; border-radius: 99px; padding: 6px 11px; font-size: 11px; font-weight: 700; letter-spacing: 1.8px; }}
.steel {{ background: linear-gradient(145deg, #F4F6FA 0%, #C9D1DD 45%, #8E9AAE 100%);
  box-shadow: inset 0 1px 0 #fff, 0 4px 10px rgba(8,28,69,.25); display: flex; align-items: center; justify-content: center; border-radius: 14px; flex: none; }}
.row {{ display: flex; align-items: center; }}
.bar {{ height: 7px; border-radius: 4px; background: #E3EBFA; overflow: hidden; }}
.bar i {{ display: block; height: 100%; border-radius: 4px; background: #36A0FF; }}
.chip {{ font-size: 11.5px; font-weight: 700; padding: 5px 10px; border-radius: 99px; display: inline-block; }}
.btn {{ background: #1768FF; color: #fff; text-align: center; font-weight: 700; font-size: 15px; border-radius: 99px; padding: 14px; }}
/* dial nav */
.navfade {{ position: absolute; left: 0; right: 0; bottom: 0; height: 120px; background: linear-gradient(180deg, rgba(244,247,252,0), #F4F7FC 55%); }}
.dial {{ position: absolute; left: 50%; bottom: 30px; margin-left: -36px; width: 72px; height: 72px; border-radius: 50%;
  background: repeating-conic-gradient(#D5DCE6 0deg 3deg, #8E9AAE 3deg 6deg);
  box-shadow: 0 0 0 2px #E8ECF2, 0 0 22px rgba(54,160,255,.55), 0 8px 18px rgba(8,28,69,.35); display: flex; align-items: center; justify-content: center; }}
.dial b {{ width: 58px; height: 58px; border-radius: 50%; background: linear-gradient(145deg, #F4F6FA, #8E9AAE); display: flex; align-items: center; justify-content: center; }}
.dial b i {{ width: 42px; height: 42px; border-radius: 50%; background: #081C45; border: 2px solid #36A0FF; display: flex; align-items: center; justify-content: center; }}
.dlab {{ position: absolute; left: 0; right: 0; bottom: 12px; text-align: center; font-size: 10px; font-weight: 700; letter-spacing: 1.8px; color: #4A5A7A; }}
"""


def ico(d, size=20, color="#081C45", w=2):
    paths = "".join(f'<path d="{p}"/>' for p in d.split("|"))
    return (f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="{color}" '
            f'stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round">{paths}</svg>')


I = {
    "scan": "M3 7V5a2 2 0 0 1 2-2h2|M17 3h2a2 2 0 0 1 2 2v2|M21 17v2a2 2 0 0 1-2 2h-2|M7 21H5a2 2 0 0 1-2-2v-2|M12 6.5a2.5 2.5 0 1 1 0 5a2.5 2.5 0 1 1 0-5|M8 17c0-2.2 1.8-4 4-4s4 1.8 4 4",
    "mic": "M12 2a3 3 0 0 0-3 3v7a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3Z|M19 10v2a7 7 0 0 1-14 0v-2|M12 19v3",
    "dumb": "M6.5 6.5v11|M17.5 6.5v11|M3 9.5v5|M21 9.5v5|M6.5 12h11",
    "fork": "M7 2v20|M4 2v6a3 3 0 0 0 6 0V2|M17 2c-2 2-3 4-3 7s1 4 3 4v9",
    "film": "M3 5h18v14H3Z|M7 5v14|M17 5v14|M3 12h4|M17 12h4",
    "crown": "M2 18h20|m2 7 5 5 5-7 5 7 5-5-2 11H4Z",
    "lock": "M5 11h14v10H5Z|M8 11V7a4 4 0 0 1 8 0v4",
    "shield": "M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10Z|m9 12 2 2 4-4",
    "eye": "M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12Z|M12 9a3 3 0 1 1 0 6a3 3 0 1 1 0-6|M3 3l18 18",
    "heart": "M19 14c1.5-1.5 3-3.2 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.8 0-3 .5-4.5 2-1.5-1.5-2.7-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4 3 5.5l7 7Z",
    "watch": "M8 2h8l1 4H7Z|M7 18h10l-1 4H8Z|M6 6h12v12H6Z|M12 9v3l2 1",
    "scale": "M4 4h16v16H4Z|M8 9a4 4 0 0 1 8 0|M12 9l1.5-2",
    "steps": "M4 16v-2.4C4 11.5 3 10.5 3 8c0-2.7 1.5-6 4.5-6C9.4 2 10 3.8 10 5.5c0 3.1-2 5.7-2 8.7V16a2 2 0 1 1-4 0Z|M20 20v-2.4c0-2.1 1-3.1 1-5.6 0-2.7-1.5-6-4.5-6C14.6 6 14 7.8 14 9.5c0 3.1 2 5.7 2 8.7V20a2 2 0 1 0 4 0Z",
    "check": "M20 6 9 17l-5-5",
    "sync": "M21 12a9 9 0 0 1-15 6.7L3 16|M3 12a9 9 0 0 1 15-6.7L21 8|M21 3v5h-5|M3 21v-5h5",
    "chev": "m9 18 6-6-6-6",
    "flame": "M8.5 14.5A2.5 2.5 0 0 0 11 12c0-1.4-.5-2-1-3-1.1-2.1-.2-4 2-6 .5 2.5 2 4.9 4 6.5 2 1.6 3 3.5 3 5.5a7 7 0 1 1-14 0c0-1.2.4-2.3 1-3a2.5 2.5 0 0 0 2.5 2.5Z",
    "bolt": "M13 2 3 14h9l-1 8 10-12h-9Z",
    "play": "M7 4v16l13-8Z",
}


def ring(frac, size, stroke, inner, color="#36A0FF", track="#E3EBFA"):
    r = (size - stroke) / 2
    c = 2 * 3.14159 * r
    return (f'<div style="position:relative;width:{size}px;height:{size}px;flex:none">'
            f'<svg width="{size}" height="{size}" style="position:absolute;inset:0">'
            f'<circle cx="{size/2}" cy="{size/2}" r="{r}" fill="none" stroke="{track}" stroke-width="{stroke}"/>'
            f'<circle cx="{size/2}" cy="{size/2}" r="{r}" fill="none" stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" '
            f'stroke-dasharray="{c*frac:.1f} {c:.1f}" transform="rotate(-90 {size/2} {size/2})"/></svg>'
            f'<div style="position:absolute;inset:0;display:flex;flex-direction:column;align-items:center;justify-content:center">{inner}</div></div>')


def status(dark=False):
    col = "#fff" if dark else "#081C45"
    return f'<div class="notch"></div><div class="sb" style="color:{col}"><span>9:41</span><span class="bat"></span></div>'


def dial(label, icon="scan"):
    return (f'<div class="navfade"></div><div class="dial"><b><i>{ico(I[icon], 20, "#fff")}</i></b></div>'
            f'<div class="dlab">{label}</div>')


def phone(screen, x, y, scale=1.9, rot=0, dark=False, z=2):
    return (f'<div class="ph" style="left:{x}px;top:{y}px;transform:scale({scale}) rotate({rot}deg);z-index:{z}">'
            f'<div class="scr{" dark" if dark else ""}">{screen}</div></div>')


def head(kick, h1, sub, center=False, top=132):
    return (f'<div class="cap{" center" if center else ""}" style="top:{top}px"><div class="kick">{kick}</div>'
            f'<h1>{h1}</h1><p>{sub}</p></div>')


def greet(name="Good afternoon"):
    return (f'<div class="row" style="justify-content:space-between;margin-top:6px"><div><div class="date">TUESDAY 15 DECEMBER</div>'
            f'<div class="hi">{name}</div></div><span class="pro">{ico(I["crown"], 12, "#86590A")}PRO</span></div>')


def fig(label, val):
    return (f'<div style="flex:1"><div class="eb">{label}</div><div style="font-size:19px;font-weight:600;margin-top:2px">{val}'
            f'<span style="font-size:11px;color:#6B7A99;margin-left:3px">kg</span></div></div>')


HERO = (
    '<div class="card" style="padding:18px 18px 14px">'
    '<div class="row" style="gap:16px">'
    + ring(0.68, 126, 7, '<div style="font-size:34px;font-weight:600;letter-spacing:-1px">13.5<span style="font-size:16px;color:#6B7A99">%</span></div><div class="eb">BODY FAT</div>')
    + '<div style="display:flex;flex-direction:column;gap:8px">'
      '<span class="chip" style="background:#36A0FF;color:#041431;align-self:flex-start">−0.6 this week</span>'
      '<div style="font-size:14px;font-weight:600;line-height:1.35">Goal 12% · 41 days left</div>'
      '<div class="s">Last scan today</div>'
      '<div style="font-size:13px;font-weight:700;color:#0F5BE0">Scan again ›</div></div></div>'
    '<div style="height:1px;background:#E2E8F4;margin:14px 0 12px"></div>'
    '<div class="row">' + fig("WEIGHT", "75.0") + '<div style="width:1px;height:30px;background:#E2E8F4;margin-right:12px"></div>'
    + fig("LEAN", "64.9") + '<div style="width:1px;height:30px;background:#E2E8F4;margin-right:12px"></div>' + fig("FAT", "10.1") + '</div></div>'
)


def coach_row():
    items = [("mic", "Form coach"), ("dumb", "Your week"), ("fork", "Meals"), ("film", "Video check")]
    cells = "".join(
        f'<div style="flex:1;display:flex;flex-direction:column;align-items:center;gap:6px">'
        f'<div class="steel" style="width:44px;height:44px">{ico(I[k], 18)}</div>'
        f'<div style="font-size:11px;font-weight:600">{t}</div></div>' for k, t in items)
    return (f'<div class="card" style="border-color:rgba(134,89,10,.45)"><div class="row" style="gap:6px">{ico(I["crown"], 13, "#86590A")}'
            f'<span class="eb" style="color:#86590A">YOUR PRO COACH</span></div><div class="row" style="margin-top:12px">{cells}</div></div>')


def today_rings():
    def tr(v, l, f):
        return (f'<div style="display:flex;flex-direction:column;align-items:center;gap:5px">'
                + ring(f, 68, 5, f'<div style="font-size:14px;font-weight:600">{v}</div>') +
                f'<div class="s" style="font-weight:600">{l}</div></div>')
    return ('<div class="card"><div class="row" style="justify-content:space-between"><span class="t">Today</span>'
            '<span class="s" style="font-weight:600">From Health Connect</span></div>'
            '<div class="row" style="justify-content:space-around;margin-top:12px">'
            + tr("8,420", "Steps", .84) + tr("3/5", "Sessions", .6) + tr("2,150", "kcal target", 1) + '</div></div>')


# 1 SCAN: dark camera screen with a silhouette and guide frame
FIGURE = (
    '<svg width="200" height="460" viewBox="0 0 200 460" fill="none">'
    '<defs><linearGradient id="fg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#36A0FF" stop-opacity=".55"/>'
    '<stop offset="1" stop-color="#1768FF" stop-opacity=".18"/></linearGradient></defs>'
    '<path fill="url(#fg)" stroke="#7FC0FF" stroke-width="1.6" d="M100 18c15 0 25 11 25 26s-10 28-25 28-25-13-25-28 10-26 25-26Z'
    'M100 76c-10 0-16 4-20 8-6 2-26 6-34 14-8 8-10 26-13 46-3 22-7 52-9 66-1 7 3 11 8 11s8-4 9-10c3-16 7-44 11-62 2-8 6-12 9-12'
    ' 2 0 3 3 3 8 0 22-2 50-4 70-2 26-2 58 0 90 2 30 4 62 6 90 1 9 6 13 13 13s11-4 12-12c2-28 4-60 5-92 1-8 4-12 7-12s6 4 7 12'
    'c1 32 3 64 5 92 1 8 5 12 12 12s12-4 13-13c2-28 4-60 6-90 2-32 2-64 0-90-2-20-4-48-4-70 0-5 1-8 3-8 3 0 7 4 9 12 4 18 8 46 11 62'
    ' 1 6 4 10 9 10s9-4 8-11c-2-14-6-44-9-66-3-20-5-38-13-46-8-8-28-12-34-14-4-4-10-8-20-8Z"/></svg>'
)
S1 = (
    status(True)
    + '<div style="position:absolute;inset:0;background:radial-gradient(260px 420px at 50% 52%, #12305F, #050B18 75%)"></div>'
    '<div style="position:absolute;left:40px;right:40px;top:96px;bottom:178px;border-radius:30px">'
    '<div style="position:absolute;left:0;top:0;width:34px;height:34px;border-left:3px solid #36A0FF;border-top:3px solid #36A0FF;border-top-left-radius:18px"></div>'
    '<div style="position:absolute;right:0;top:0;width:34px;height:34px;border-right:3px solid #36A0FF;border-top:3px solid #36A0FF;border-top-right-radius:18px"></div>'
    '<div style="position:absolute;left:0;bottom:0;width:34px;height:34px;border-left:3px solid #36A0FF;border-bottom:3px solid #36A0FF;border-bottom-left-radius:18px"></div>'
    '<div style="position:absolute;right:0;bottom:0;width:34px;height:34px;border-right:3px solid #36A0FF;border-bottom:3px solid #36A0FF;border-bottom-right-radius:18px"></div>'
    f'<div style="position:absolute;left:50%;top:50%;transform:translate(-50%,-50%)">{FIGURE}</div>'
    '<div style="position:absolute;left:8px;right:8px;top:46%;height:2px;background:linear-gradient(90deg,transparent,#36A0FF,transparent);box-shadow:0 0 18px #36A0FF"></div>'
    '</div>'
    '<div style="position:absolute;left:0;right:0;top:56px;text-align:center;color:#fff">'
    '<span class="chip" style="background:rgba(54,160,255,.18);color:#BFE0FF;border:1px solid rgba(54,160,255,.45)">FRONT PHOTO · HOLD STILL</span></div>'
    '<div style="position:absolute;left:18px;right:18px;bottom:22px;color:#fff">'
    '<div class="row" style="gap:8px;margin-bottom:12px">'
    '<div style="flex:1;background:rgba(255,255,255,.07);border:1px solid rgba(185,211,255,.18);border-radius:16px;padding:10px 12px">'
    '<div class="eb" style="color:#8FA6CC">WEIGHT</div><div style="font-size:18px;font-weight:700">75.0 kg</div></div>'
    '<div style="flex:1;background:rgba(255,255,255,.07);border:1px solid rgba(185,211,255,.18);border-radius:16px;padding:10px 12px">'
    '<div class="eb" style="color:#8FA6CC">HEIGHT</div><div style="font-size:18px;font-weight:700">178 cm</div></div></div>'
    '<div class="row" style="justify-content:center"><div style="width:70px;height:70px;border-radius:50%;border:4px solid #fff;display:flex;align-items:center;justify-content:center">'
    '<div style="width:54px;height:54px;border-radius:50%;background:#1768FF;box-shadow:0 0 24px rgba(54,160,255,.8)"></div></div></div></div>'
)

# 2 HOME
S2 = status() + '<div class="pad">' + greet() + HERO + today_rings() + coach_row() + '</div>' + dial("BODY")

# 3 PHYSIQUE
def mrow(name, score, frac, tag, tagc, tagbg):
    return (f'<div class="row" style="padding:10px 0;border-bottom:1px solid #EEF2F9;gap:10px">'
            f'<div style="width:86px;font-size:13.5px;font-weight:700">{name}</div>'
            f'<div class="bar" style="flex:1"><i style="width:{frac}%"></i></div>'
            f'<div style="width:28px;text-align:right;font-size:13.5px;font-weight:700">{score}</div>'
            f'<span class="chip" style="width:70px;text-align:center;background:{tagbg};color:{tagc};font-size:10.5px">{tag}</span></div>')


S3 = (
    status() + '<div class="pad">'
    '<div class="eb" style="margin-top:6px">PHYSIQUE CHECK</div><div class="hi">Muscle by muscle</div>'
    '<div class="card" style="padding:14px 16px 6px">'
    '<div class="row" style="justify-content:space-between;margin-bottom:4px"><span class="t">Your balance</span><span class="s">Scan today</span></div>'
    + mrow("Shoulders", 82, 82, "Strong", "#0E7A4C", "#E2F6EC")
    + mrow("Chest", 76, 76, "Strong", "#0E7A4C", "#E2F6EC")
    + mrow("Back", 71, 71, "On track", "#0F5BE0", "#E6EFFF")
    + mrow("Arms", 64, 64, "On track", "#0F5BE0", "#E6EFFF")
    + mrow("Abs", 58, 58, "Bring up", "#9A4A00", "#FFF0DF")
    + mrow("Legs", 52, 52, "Bring up", "#9A4A00", "#FFF0DF")
    + '</div>'
    '<div class="card" style="background:linear-gradient(135deg,#1452E0,#0B2A6B);border:none;color:#fff">'
    '<div class="eb" style="color:#B9D3FF">BRING UP NEXT</div>'
    '<div style="font-size:17px;font-weight:700;margin-top:4px">Legs and abs go first this week</div>'
    '<div style="font-size:12.5px;color:#D6E4FF;margin-top:4px">Two extra leg sets and a core finisher, added to your plan</div></div>'
    '<div class="card"><div class="row" style="justify-content:space-between"><span class="t">Since your first scan</span>'
    '<span class="chip" style="background:#FCEFCF;color:#86590A">New record</span></div>'
    '<div class="s" style="margin-top:6px">Shoulders up 9 points in 8 weeks</div></div>'
    '</div>' + dial("BODY")
)

# 4 FORM COACH: dark camera with rep counter
S4 = (
    status(True)
    + '<div style="position:absolute;inset:0;background:linear-gradient(180deg,#0B1A38,#050B18)"></div>'
    '<svg style="position:absolute;left:0;top:150px" width="372" height="520" viewBox="0 0 372 520" fill="none" stroke-linecap="round" stroke-linejoin="round">'
    '<ellipse cx="190" cy="470" rx="120" ry="10" fill="rgba(54,160,255,.12)"/>'
    '<g stroke="#36A0FF" stroke-width="4"><circle cx="208" cy="128" r="22" fill="rgba(54,160,255,.15)"/>'
    '<path d="M200 152 L170 270"/><path d="M196 172 L286 196"/><path d="M170 270 L246 300 L232 418 L268 422"/>'
    '<path d="M170 270 L224 312 L206 420 L238 424" opacity=".55"/></g>'
    '<path d="M222 286 A 28 28 0 0 1 262 312" stroke="#7FDBFF" stroke-width="2.5"/>'
    '<g fill="#fff"><circle cx="196" cy="172" r="5.5"/><circle cx="286" cy="196" r="5.5"/><circle cx="170" cy="270" r="5.5"/>'
    '<circle cx="246" cy="300" r="5.5"/><circle cx="232" cy="418" r="5.5"/></g>'
    '<text x="270" y="284" fill="#7FDBFF" font-family="I" font-size="15" font-weight="700">92°</text>'
    '<path d="M60 270 H 320" stroke="#36A0FF" stroke-width="1.5" stroke-dasharray="4 6" opacity=".6"/>'
    '<text x="60" y="262" fill="#7FB2FF" font-family="I" font-size="11" font-weight="700" letter-spacing="1.5">DEPTH LINE</text></svg>'
    '<div style="position:absolute;left:18px;top:58px;right:18px;color:#fff" class="row">'
    '<span class="chip" style="background:rgba(255,255,255,.1);border:1px solid rgba(185,211,255,.25);color:#D6E4FF">SQUAT · SET 2 OF 3</span></div>'
    '<div style="position:absolute;right:22px;top:110px;text-align:right;color:#fff">'
    '<div style="font-size:84px;font-weight:700;line-height:.9;letter-spacing:-3px">8</div>'
    '<div class="eb" style="color:#8FA6CC">OF 12 REPS</div></div>'
    '<div style="position:absolute;left:18px;right:18px;bottom:22px;color:#fff;background:rgba(14,37,82,.85);border:1px solid rgba(185,211,255,.18);border-radius:22px;padding:14px 16px">'
    f'<div class="row" style="gap:10px"><div class="steel" style="width:40px;height:40px;border-radius:12px">{ico(I["mic"], 17)}</div>'
    '<div><div style="font-size:15px;font-weight:700">"Good depth. Four more."</div>'
    '<div style="font-size:12px;color:#B9CBEA;margin-top:2px">Knees tracking well · Tempo steady</div></div></div>'
    '<div class="bar" style="margin-top:12px;background:rgba(255,255,255,.12)"><i style="width:66%"></i></div></div>'
)

# 5 TRAINING
def day(d, n, on=False, done=False):
    bg = "#1768FF" if on else "#fff"
    col = "#fff" if on else "#081C45"
    mark = ico(I["check"], 12, "#fff" if on else "#1768FF", 3) if done else '<span style="height:12px;display:block"></span>'
    return (f'<div style="flex:1;background:{bg};color:{col};border:1px solid {"#1768FF" if on else "#DCE4F2"};border-radius:14px;padding:8px 0;'
            f'display:flex;flex-direction:column;align-items:center;gap:3px"><span style="font-size:10px;font-weight:600;opacity:.75">{d}</span>'
            f'<span style="font-size:14px;font-weight:700">{n}</span>{mark}</div>')


def ex(name, sets, last=False):
    return (f'<div class="row" style="gap:12px;padding:11px 0;{"" if last else "border-bottom:1px solid #EEF2F9"}">'
            f'<div class="steel" style="width:38px;height:38px;border-radius:12px">{ico(I["dumb"], 16)}</div>'
            f'<div style="flex:1"><div style="font-size:14px;font-weight:700">{name}</div><div class="s">{sets}</div></div>'
            f'{ico(I["chev"], 16, "#8E9AAE")}</div>')


S5 = (
    status() + '<div class="pad">'
    '<div class="eb" style="margin-top:6px">YOUR WEEK</div><div class="hi">Strength and size</div>'
    '<div class="row" style="gap:6px;margin-top:12px">'
    + day("MON", 14, done=True) + day("TUE", 15, on=True) + day("WED", 16) + day("THU", 17) + day("FRI", 18) + day("SAT", 19) + day("SUN", 20)
    + '</div>'
    '<div class="card" style="background:linear-gradient(135deg,#1452E0,#0B2A6B);border:none;color:#fff;padding:18px">'
    '<div class="eb" style="color:#B9D3FF">TODAY · 52 MIN</div><div style="font-size:21px;font-weight:700;margin-top:4px">Pull A</div>'
    '<div style="font-size:12.5px;color:#D6E4FF;margin-top:3px">Back and arms, built to bring up your legs next</div>'
    '<div class="row" style="gap:8px;margin-top:14px"><div style="flex:1;background:#fff;color:#0B2A6B;text-align:center;font-weight:700;border-radius:99px;padding:11px;font-size:14px">Start session</div></div></div>'
    '<div class="card" style="padding:6px 16px">'
    + ex("Lat pulldown", "4 sets · 8 to 10 reps · 55 kg") + ex("Seated row", "3 sets · 10 reps · 50 kg")
    + ex("Face pull", "3 sets · 12 to 15 reps") + ex("Hammer curl", "3 sets · 10 reps · 14 kg", last=True)
    + '</div></div>' + dial("TRAIN", "dumb")
)

# 6 MEALS
def meal(time, name, kcal, foods, done=False, last=False):
    tick = (f'<div style="width:26px;height:26px;border-radius:50%;background:#1768FF;display:flex;align-items:center;justify-content:center">{ico(I["check"], 14, "#fff", 3)}</div>'
            if done else '<div style="width:26px;height:26px;border-radius:50%;border:2px solid #C8D3E6"></div>')
    return (f'<div class="row" style="gap:12px;padding:12px 0;{"" if last else "border-bottom:1px solid #EEF2F9"}">{tick}'
            f'<div style="flex:1"><div class="row" style="justify-content:space-between"><span style="font-size:14px;font-weight:700">{name}</span>'
            f'<span class="s" style="font-weight:600">{kcal} kcal</span></div><div class="s" style="margin-top:2px">{time} · {foods}</div></div></div>')


def macro(label, g, frac, col):
    return (f'<div style="flex:1"><div class="row" style="justify-content:space-between"><span class="eb">{label}</span>'
            f'<span style="font-size:12px;font-weight:700">{g}</span></div>'
            f'<div class="bar" style="margin-top:6px"><i style="width:{frac}%;background:{col}"></i></div></div>')


S6 = (
    status() + '<div class="pad">'
    '<div class="eb" style="margin-top:6px">FUEL</div><div class="hi">Today\'s meals</div>'
    '<div class="card"><div class="row" style="gap:16px">'
    + ring(0.62, 104, 7, '<div style="font-size:20px;font-weight:700">1,340</div><div class="s" style="font-size:10.5px">of 2,150 kcal</div>')
    + '<div style="flex:1;display:flex;flex-direction:column;gap:12px">'
    + macro("PROTEIN", "112 / 165 g", 68, "#1768FF") + macro("CARBS", "140 / 230 g", 61, "#36A0FF") + macro("FAT", "41 / 70 g", 58, "#7FB2FF")
    + '</div></div></div>'
    '<div class="card" style="padding:4px 16px">'
    + meal("7:30", "Breakfast", 520, "Eggs, oats, berries", done=True)
    + meal("12:30", "Lunch", 640, "Chicken, rice, greens", done=True)
    + meal("16:00", "Before training", 280, "Greek yogurt, banana")
    + meal("19:30", "Dinner", 710, "Salmon, potatoes, salad", last=True)
    + '</div>'
    '<div class="card row" style="gap:10px;background:#E6EFFF;border-color:#CFE0FF">'
    f'{ico(I["bolt"], 18, "#1768FF")}<span style="font-size:12.5px;font-weight:600;color:#0B2A6B">Snack at 4 pm, dinner after for recovery</span></div>'
    '</div>' + dial("FUEL", "fork")
)

# 7 HEALTH CONNECT
def src(icon, name, line, on=True, last=False):
    sw = ('<div style="width:40px;height:24px;border-radius:12px;background:#1768FF;position:relative"><div style="position:absolute;right:3px;top:3px;width:18px;height:18px;border-radius:50%;background:#fff"></div></div>'
          if on else '<div style="width:40px;height:24px;border-radius:12px;background:#D5DCE6;position:relative"><div style="position:absolute;left:3px;top:3px;width:18px;height:18px;border-radius:50%;background:#fff"></div></div>')
    return (f'<div class="row" style="gap:12px;padding:12px 0;{"" if last else "border-bottom:1px solid #EEF2F9"}">'
            f'<div class="steel" style="width:40px;height:40px;border-radius:12px">{ico(I[icon], 17)}</div>'
            f'<div style="flex:1"><div style="font-size:14px;font-weight:700">{name}</div><div class="s">{line}</div></div>{sw}</div>')


S7 = (
    status() + '<div class="pad">'
    '<div class="eb" style="margin-top:6px">HEALTH APPS</div><div class="hi">Connected</div>'
    '<div class="card" style="background:linear-gradient(135deg,#1452E0,#0B2A6B);border:none;color:#fff">'
    f'<div class="row" style="gap:12px"><div class="steel" style="width:46px;height:46px">{ico(I["sync"], 20)}</div>'
    '<div style="flex:1"><div style="font-size:17px;font-weight:700">Health Connect</div>'
    '<div style="font-size:12.5px;color:#D6E4FF">Synced 2 minutes ago · both ways</div></div></div>'
    '<div class="row" style="gap:8px;margin-top:14px">'
    '<div style="flex:1;background:rgba(255,255,255,.1);border-radius:14px;padding:10px"><div class="eb" style="color:#B9D3FF">IN</div><div style="font-size:16px;font-weight:700">24 records</div></div>'
    '<div style="flex:1;background:rgba(255,255,255,.1);border-radius:14px;padding:10px"><div class="eb" style="color:#B9D3FF">OUT</div><div style="font-size:16px;font-weight:700">18 records</div></div></div></div>'
    '<div class="card"><div class="row" style="justify-content:space-between"><span class="t">Smart scale</span><span class="s">Today 7:02</span></div>'
    '<div class="row" style="gap:18px;margin-top:10px">'
    '<div><div class="eb">WEIGHT</div><div style="font-size:24px;font-weight:600">75.0<span style="font-size:12px;color:#6B7A99"> kg</span></div></div>'
    '<div><div class="eb">BODY FAT</div><div style="font-size:24px;font-weight:600">13.8<span style="font-size:12px;color:#6B7A99">%</span></div></div>'
    '<div><div class="eb">STEPS</div><div style="font-size:24px;font-weight:600">8,420</div></div></div></div>'
    '<div class="card" style="padding:4px 16px">'
    + src("scale", "Weight and body fat", "From your smart scale")
    + src("watch", "Workouts", "From your watch")
    + src("steps", "Steps", "Shown on your home")
    + src("fork", "Meals", "Sent as nutrition", last=True)
    + '</div></div>' + dial("YOU", "heart")
)

# 8 PRIVACY AND PRO (dark screen)
def prow(icon, t, s, last=False):
    return (f'<div class="row" style="gap:12px;padding:12px 0;{"" if last else "border-bottom:1px solid rgba(185,211,255,.1)"}">'
            f'<div class="steel" style="width:40px;height:40px;border-radius:12px">{ico(I[icon], 17)}</div>'
            f'<div><div style="font-size:14.5px;font-weight:700">{t}</div><div style="font-size:12px;color:#8FA6CC">{s}</div></div></div>')


S8 = (
    status(True)
    + '<div style="position:absolute;left:-80px;top:-120px;width:520px;height:420px;border-radius:50%;background:radial-gradient(closest-side,rgba(23,104,255,.35),transparent)"></div>'
    '<div class="pad" style="position:relative">'
    '<div style="display:flex;flex-direction:column;align-items:center;margin-top:22px">'
    + ring(1, 118, 3, ico(I["shield"], 44, "#36A0FF", 1.8), color="#36A0FF", track="rgba(185,211,255,.12)")
    + '<div style="font-size:22px;font-weight:700;margin-top:14px">Your body, your phone</div>'
    '<div style="font-size:12.5px;color:#8FA6CC;margin-top:4px">Scans run here, even in airplane mode</div></div>'
    '<div style="background:linear-gradient(180deg,#0E2552,#0A1B3D);border:1px solid rgba(185,211,255,.1);border-radius:24px;padding:4px 16px;margin-top:18px">'
    + prow("lock", "Photos stay on your phone", "Stored encrypted, fingerprint lock")
    + prow("eye", "No ads, no trackers", "No data sold, no account needed")
    + prow("shield", "Backup you control", "Numbers only, in your own Drive", last=True)
    + '</div>'
    '<div style="border:1px solid #F5C55E;border-radius:24px;padding:16px;margin-top:14px;background:linear-gradient(135deg,rgba(245,197,94,.10),rgba(245,197,94,0))">'
    f'<div class="row" style="gap:6px">{ico(I["crown"], 14, "#F5C55E")}<span class="eb" style="color:#F5C55E">SQUEEZE PRO</span></div>'
    '<div style="font-size:19px;font-weight:700;margin-top:6px">7 day free trial</div>'
    '<div style="font-size:12.5px;color:#C9D8F2;margin-top:2px">Physique check, plans, form coach and meals</div>'
    '<div style="background:#F5C55E;color:#2A1D00;text-align:center;font-weight:800;border-radius:99px;padding:12px;margin-top:12px;font-size:14px">Start free trial</div></div>'
    '</div>'
)

LOCK = ico(I["lock"], 30, "#F5C55E", 2.2)

SHOTS = [
    # name, caption html, phones html
    (head("BODY SCAN", "Your body fat<br>from one photo", "Weight and height, one minute"),
     phone(S1, 224, 520, 1.62)),
    (head("YOUR HOME", "Every number<br>that matters", "Body fat, lean mass and today, at a glance"),
     phone(S2, 240, 560, 1.95, rot=4)),
    (head("PHYSIQUE CHECK", "See every<br>muscle", "What is strong, and what to bring up next"),
     phone(S3, 170, 560, 1.9)),
    (head("FORM COACH", "A coach that<br>counts your reps", "Live cues on depth and tempo, out loud"),
     phone(S4, 226, 530, 1.62, rot=-4)),
    (head("TRAINING", "A plan built<br>around your body", "Gym, calisthenics, running and more"),
     phone(S2, 420, 680, 1.55, rot=6, z=1) + phone(S5, 70, 600, 1.7, rot=-3, z=2)),
    (head("NUTRITION", "Meals from<br>foods you like", "Calories and macros timed around training"),
     phone(S6, 170, 560, 1.9)),
    (head("HEALTH CONNECT", "Your watch and<br>scale, in sync", "Weight, body fat, steps and workouts"),
     phone(S7, 170, 560, 1.9, rot=3)),
    (head("PRIVATE BY DESIGN", 'Stays on<br>your phone', 'Encrypted, no ads. <span class="gold">7 day free trial</span>'),
     phone(S8, 170, 560, 1.9, dark=True)),
]


def render(name, body, w, h):
    html = SRC / f"_{name}.html"
    png = OUT / f"{name}.png"
    html.write_text(f"<!doctype html><meta charset=utf-8><style>{CSS}</style><body>{body}</body>")
    subprocess.run([CHROME, "--headless=new", "--no-sandbox", "--hide-scrollbars", "--disable-gpu",
                    "--force-device-scale-factor=1",
                    f"--window-size={w},{h + 300}", f"--screenshot={png}", html.as_uri()],
                   check=True, capture_output=True)
    html.unlink()
    Image.open(png).crop((0, 0, w, h)).convert("RGB").save(png)


if __name__ == "__main__":
    for i, (cap, phones) in enumerate(SHOTS, 1):
        render(f"screenshot-{i}", f'<div class="shot">{cap}{phones}</div>', 1080, 1920)
    print("done")
