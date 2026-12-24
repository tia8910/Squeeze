"""Cuts both coaches out of their home clips for the first launch, and packs each as points of light.

Writes coach_stage.webp, coach_stage_soft.webp, coach_f_stage.webp (720 by 1280, graded like the shader in
ScanLineRenderer.kt so the moving clip takes over without a jump) and holo_stage.bin,
holo_stage_f.bin (see HoloBody.decode). Run from the repo root: python3 design/coach/stage.py [preview.png]
"""
import subprocess
import sys
import cv2
import numpy as np
from PIL import Image

RES = "app/src/main/res/"
W, H = 720, 1280
# Crown, body height and midline in pixels of the clip, and where he fades at the foot. The same
# numbers are in IntroStage.kt.
COACHES = {
    "": ("coach_scan_line", 71, 1242, 369, .90, .985),
    "_f": ("coach_f_scan_line", 40, 1160, 367, .78, .90),
}
SHOULDERS, CHEST, ARMS, ABS, LEGS, NONE = 0, 1, 2, 3, 4, 9


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def cut(clip, fade_from, fade_to):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", RES + f"raw/{clip}.mp4", "-frames:v", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], capture_output=True, check=True).stdout
    f = np.frombuffer(raw, np.uint8).reshape(H, 1632, 3).astype(np.float32) / 255
    c, a = f[:, :W], f[:, W:2 * W, 0].copy()
    blur = cv2.resize(f[:320, 2 * W:, 0], (int(W * 1.2), H), interpolation=cv2.INTER_LINEAR)
    soft = blur[:, int(W * .1):int(W * .1) + W]
    real = c * np.array([.93, .98, 1.08], np.float32)
    real = real + (real * real * (3 - 2 * real) - real) * .35
    rim = np.clip((1 - soft) * 1.7, 0, 1)[..., None]
    real = np.clip(real + np.array([.10, .34, .95], np.float32) * rim * rim * .95, 0, 1)
    y = (np.arange(H) + .5)[:, None] / H
    return c, a, np.dstack([real, np.clip(a * (1 - smooth(fade_from, fade_to, y)), 0, 1)])


def soften(still):
    """The same coach with the lines of his muscles covered, for a body that carries more fat."""
    c, al = still[..., :3], still[..., 3]
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
    side = np.abs(xx - 369)
    body = ((al > .6) & (yy > 290) & (yy < 700 + 14 * np.cos((xx - 369) / 125 * 1.4))).astype(np.float32)

    def low(s):
        n, d = cv2.GaussianBlur(c * body[..., None], (0, 0), s), cv2.GaussianBlur(body, (0, 0), s)
        return n / np.maximum(d, 1e-3)[..., None]

    def spot(x, y, sx, sy):
        return np.exp(-((xx - x) / sx) ** 2 - ((yy - y) / sy) ** 2)

    wide, fine = low(34), low(2.2)
    belly = smooth(420, 475, yy) * (1 - smooth(120, 140, side))
    chest = (1 - smooth(420, 475, yy)) * smooth(330, 380, yy) * (1 - smooth(110, 150, side))
    keep = .62 - .60 * belly - .10 * chest
    for x, y, r in ((364, 645, 18), (275, 487, 17), (460, 482, 17)):
        keep = np.maximum(keep, spot(x, y, r, r) * .9)
    # His edge keeps the light it has.
    edge = cv2.distanceTransform((al > .6).astype(np.uint8), cv2.DIST_L2, 5)
    keep = np.maximum(keep, 1 - smooth(5, 26, edge))
    o = wide + (c - wide) * keep[..., None] + (c - fine) * (.55 * (1 - keep))[..., None]
    # A round belly: lit where it stands out, darker under the chest, at the sides and over the band.
    shade = (1 + .17 * spot(358, 600, 80, 80) - .24 * spot(369, 706, 150, 22) - .20 * spot(295, 512, 62, 15) - .20 * spot(443, 508, 62, 15)
             - .20 * smooth(65, 125, side) * belly)
    o = np.clip(o * shade[..., None], 0, 1)
    m = (cv2.GaussianBlur(body, (0, 0), 3) * body * smooth(300, 345, yy))[..., None]
    return np.dstack([c * (1 - m) + o * m, al])


def part(name, x, y):
    """The muscle group at a place in the clip, in pixels across and as a share down."""
    if name == "":
        side = abs(x - 369)
        if y > .36 and side > np.interp(y, [.36, .40, .50, .56, .62, .66], [160, 129, 120, 125, 158, 176]) and y < .74:
            return ARMS
        if y < .235:
            return NONE
        if y < .36 and side > 105:
            return SHOULDERS
        return CHEST if y < .405 else ABS if y < .56 else NONE if y < .62 else LEGS
    if .38 < y < .80 and (x < np.interp(y, [.38, .60, .78], [185, 185, 140]) or x > 535):
        return ARMS
    if y < .275:
        return NONE
    if y < .38 and (x < 240 or x > 500):
        return SHOULDERS
    return CHEST if y < .42 else ABS if y < .67 else NONE if y < .74 else LEGS


def points(name, c, a, crown, tall, mid):
    body = (a > .5).astype(np.uint8)
    edge = cv2.distanceTransform(body, cv2.DIST_L2, 5)
    grey = cv2.createCLAHE(4.0, (6, 10)).apply((c @ np.array([.3, .59, .11], np.float32) * 255).astype(np.uint8)).astype(np.float32)
    inside = grey[body > 0]
    lo, hi = np.percentile(inside, 4), np.percentile(inside, 97)
    cell = (body.sum() / 3900) ** .5
    rng = np.random.default_rng(7)
    out = bytearray()
    n = 0
    for gy in np.arange(0, H, cell):
        for gx in np.arange(0, W, cell):
            x, y = int(gx + rng.random() * cell), int(gy + rng.random() * cell)
            if x >= W or y >= H or not body[y, x]:
                continue
            bx, by = round((x - mid) / tall * 1000), round((y - crown) / tall * 1000)
            out += int(bx).to_bytes(2, "big", signed=True) + int(by).to_bytes(2, "big", signed=True)
            out += bytes([int((edge[y, x] / edge.max()) ** .5 * 100), part(name, x, y / H), int(np.clip((grey[y, x] - lo) * 9 / (hi - lo), 0, 9))])
            n += 1
    print(name or "man", n, "points")
    return bytes(out)


sheet = Image.new("RGB", (W * 4, H), (8, 28, 69))
at = 0
for name, (clip, crown, tall, mid, a0, a1) in COACHES.items():
    c, a, still = cut(clip, a0, a1)
    im = Image.fromarray((still * 255 + .5).astype(np.uint8), "RGBA")
    im.save(RES + f"drawable-nodpi/coach{name}_stage.webp", quality=88, method=6)
    if name == "":
        plain = Image.fromarray((soften(still) * 255 + .5).astype(np.uint8), "RGBA")
        plain.save(RES + "drawable-nodpi/coach_stage_soft.webp", quality=88, method=6)
        plain.save(sys.argv[2]) if len(sys.argv) > 2 else None
    data = points(name, c, a, crown, tall, mid)
    open(RES + f"raw/holo_stage{name}.bin", "wb").write(data)
    sheet.paste(im, (at, 0), im)
    colours = {0: (255, 90, 90), 1: (90, 255, 120), 2: (255, 220, 60), 3: (90, 200, 255), 4: (255, 120, 255), 9: (190, 190, 190)}
    for i in range(0, len(data), 7):
        x = int.from_bytes(data[i:i + 2], "big", signed=True) * tall / 1000 + mid
        y = int.from_bytes(data[i + 2:i + 4], "big", signed=True) * tall / 1000 + crown
        k = (data[i + 6] + 2) / 11
        sheet.paste(tuple(int(v * k) for v in colours[data[i + 5]]), (at + W + int(x) - 2, int(y) - 2, at + W + int(x) + 3, int(y) + 3))
    at += 2 * W
if len(sys.argv) > 1:
    sheet.resize((W * 2, H // 2)).save(sys.argv[1])
