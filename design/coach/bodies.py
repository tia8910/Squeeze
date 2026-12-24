"""The coaches at every body fat, for the first launch.

The man is four pictures of him at 10, 18, 24 and 36% body fat (design/coach/body). What lies between
is a morph: each pair is matched point by point, both are bent to the place in between, and one fades
into the other, so the lines of the muscles go out slowly while the body grows. The woman is dressed,
so hers is one picture whose outline and cheeks fill out a little.

  python3 design/coach/bodies.py app [preview.png]   the pictures and the points of light for the app
  python3 design/coach/bodies.py video out.mp4       ten seconds from 10 to 36%, on green

Writes raw/stage_man.pak and stage_woman.pak (see BodyPack) and raw/holo_stage*.bin with
holo_stage*_fat.bin (see HoloBody.decode).
"""
import io
import subprocess
import sys
from concurrent.futures import ProcessPoolExecutor

import cv2
import numpy as np
from PIL import Image

cv2.setNumThreads(1)
SRC, RAW = "design/coach/body/", "app/src/main/res/raw/"
KEYS = [10, 18, 24, 36]
# Crown, body height and midline in the 720 by 1280 picture. The same numbers are in IntroStage.kt.
MAN = (47, 1290, 361)
WOMAN = (38, 1270, 352)
FOOT = {"man": (.89, .985), "woman": (.86, .975)}
SHOULDERS, CHEST, ARMS, ABS, LEGS, NONE = 0, 1, 2, 3, 5, 9
STEPS = 9  # how many bodies the points of light know


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def bell(x, at, wide):
    return np.exp(-((x - at) / wide) ** 2)


def load(name):
    i = np.asarray(Image.open(SRC + name + ".webp").convert("RGBA")).astype(np.float32) / 255
    return np.dstack([i[..., :3] * i[..., 3:], i[..., 3]]).astype(np.float32)


# --- The words on his shorts are lifted off, so they move as one piece. ---
def words(p):
    y0, x0, y1, x1 = 1340, 640, 1480, 900
    r = p[y0:y1, x0:x1]
    low = r[..., :3].min(2)
    m = ((low > .3) & (r[..., 0] < r[..., 2] + .14)).astype(np.uint8)
    n, lab, _, _ = cv2.connectedComponentsWithStats(cv2.dilate(m, np.ones((15, 25), np.uint8)))
    m = m * (lab == 1 + np.argmax([m[lab == j].sum() for j in range(1, n)]))
    ys, xs = np.where(m > 0)
    fat = cv2.dilate(m, np.ones((9, 9), np.uint8))
    a = np.zeros(p.shape[:2], np.float32)
    a[y0:y1, x0:x1] = np.clip((low - .18) / .6, 0, 1) * fat
    hole = np.zeros(p.shape[:2], np.uint8)
    hole[y0:y1, x0:x1] = fat * 255
    plain = cv2.inpaint((p[..., :3] * 255).astype(np.uint8), hole, 7, cv2.INPAINT_TELEA).astype(np.float32) / 255
    q = p.copy()
    q[..., :3] = np.where(hole[..., None] > 0, plain, q[..., :3])
    return q, a, np.array([x0 + (xs.min() + xs.max()) / 2, y0 + (ys.min() + ys.max()) / 2, xs.max() - xs.min()], np.float32)


def gray(p):
    s = cv2.resize(p, None, fx=.5, fy=.5, interpolation=cv2.INTER_AREA)
    return np.clip(40 * s[..., 3] + 215 * (s[..., :3] @ np.array([.3, .59, .11], np.float32)), 0, 255).astype(np.uint8)


def flow(a, b, s):
    d = cv2.DISOpticalFlow_create(cv2.DISOPTICAL_FLOW_PRESET_MEDIUM)
    d.setFinestScale(0)
    d.setPatchSize(12)
    d.setPatchStride(3)
    d.setVariationalRefinementIterations(10)
    d.setVariationalRefinementAlpha(40)
    f = cv2.GaussianBlur(d.calc(a, b, None), (0, 0), s)
    return cv2.resize(f, None, fx=2, fy=2, interpolation=cv2.INTER_LINEAR) * 2


def bend(p, f):
    gy, gx = np.mgrid[0:p.shape[0], 0:p.shape[1]].astype(np.float32)
    f = f.astype(np.float32)
    return cv2.remap(p, gx - f[..., 0], gy - f[..., 1], cv2.INTER_CUBIC, borderMode=cv2.BORDER_REPLICATE)


PAIR = {}


def man(percent):
    """Him at this body fat, 1080 by 1920, colour already times alpha."""
    percent = float(percent)
    n = max(j for j in range(3) if percent >= KEYS[j] - 1e-6)
    t = (percent - KEYS[n]) / (KEYS[n + 1] - KEYS[n])
    if n not in PAIR:
        PAIR.clear()
        a, b = words(load(f"man_{KEYS[n]}")), words(load(f"man_{KEYS[n + 1]}"))
        PAIR[n] = a[0], b[0], flow(gray(a[0]), gray(b[0]), 3), flow(gray(b[0]), gray(a[0]), 3), a[1], a[2], b[2]
    p, q, f, g, ink, at, to = PAIR[n]
    a, b = bend(p, t * f), bend(q, (1 - t) * g)
    for s in (4, 2.5):  # what is still apart in the middle
        r, u = flow(gray(a), gray(b), s), flow(gray(b), gray(a), s)
        a, b = bend(a, t * r), bend(b, (1 - t) * u)
    o = a * (1 - t) + b * t
    alpha = np.clip(o[..., 3:], 1e-3, 1)
    sharp = np.clip((alpha - .5) * 1.5 + .5, 0, 1)
    colour = np.clip(o[..., :3] / alpha, 0, 1)
    c = at * (1 - t) + to * t
    z = c[2] / at[2]
    w = cv2.warpAffine(ink, np.float32([[z, 0, c[0] - z * at[0]], [0, z, c[1] - z * at[1]]]), (1080, 1920), flags=cv2.INTER_CUBIC)[..., None].clip(0, 1)
    colour = colour * (1 - w) + .93 * w
    return np.dstack([colour * sharp, sharp]).astype(np.float32)


def woman(percent):
    """Her at this body fat, 720 by 1280: a fuller face and a wider outline under loose clothes."""
    p = load("woman")
    crown, tall, mid = WOMAN
    k = float(np.clip((percent - 20) / 24, -.15, 1))
    gy, gx = np.mgrid[0:1280, 0:720].astype(np.float32)
    y, x = (gy - crown) / tall * 1000, (gx - mid) / tall * 1000
    wide = k * (.05 * bell(y, 300, 90) + .15 * bell(y, 500, 130) + .13 * bell(y, 720, 170) + .02 * smooth(230, 300, y))
    src = x / (1 + wide)
    # Cheeks and jaw, about the middle of the face.
    face = k * .07 * bell(y, 158, 38)
    fx = x + 27
    src = np.where(y < 230, fx / (1 + face * bell(fx, 0, 110)) - 27, src)
    blend = smooth(205, 240, y)
    src = (fx / (1 + face * bell(fx, 0, 110)) - 27) * (1 - blend) + (x / (1 + wide)) * blend
    return cv2.remap(p, (src * tall / 1000 + mid).astype(np.float32), gy, cv2.INTER_CUBIC, borderMode=cv2.BORDER_CONSTANT)


def lit(p, who):
    """Cut to 720 by 1280, with the blue light round the edge and the fade at the foot."""
    p = cv2.resize(p, (720, 1280), interpolation=cv2.INTER_AREA) if p.shape[1] != 720 else p
    a = np.clip(p[..., 3:], 0, 1)
    c = np.clip(p[..., :3] / np.maximum(a, 1e-3), 0, 1)
    # Past the picture's own foot he goes on, so the light does not run along the cut.
    full = np.vstack([a[..., 0], np.repeat(a[-1:, :, 0], 60, 0)])
    rim = np.clip((1 - cv2.GaussianBlur(full, (0, 0), 11)[:1280]) * 1.7, 0, 1)[..., None]
    c = np.clip(c * np.array([.95, .98, 1.05], np.float32) + np.array([.10, .34, .95], np.float32) * rim * rim * .85, 0, 1)
    y = (np.arange(1280) + .5)[:, None, None] / 1280
    return np.dstack([c, a * (1 - smooth(*FOOT[who], y))]).astype(np.float32)


def part(who, x, y):
    """The muscle group at a place in the picture, in pixels across and as a share down."""
    if who == "man":
        side = abs(x - MAN[2])
        if .33 < y < .82 and side > np.interp(y, [.33, .44, .52, .60, .68, .82], [175, 152, 165, 172, 200, 208]):
            return ARMS
        if y < .265:
            return NONE
        if y < .37 and side > 110:
            return SHOULDERS
        return CHEST if y < .43 else ABS if y < .60 else NONE if y < .66 else LEGS
    if .36 < y < .77 and (x < np.interp(y, [.36, .5, .6, .7], [185, 212, 200, 155]) or x > np.interp(y, [.36, .5, .6, .7], [520, 525, 520, 512])):
        return ARMS
    if y < .28:
        return NONE
    if y < .37 and (x < 235 or x > 490):
        return SHOULDERS
    return CHEST if y < .42 else ABS if y < .66 else NONE if y < .73 else LEGS


def light(p):
    a = p[..., 3]
    g = cv2.createCLAHE(4.0, (6, 10)).apply((p[..., :3] @ np.array([.3, .59, .11], np.float32) * 255).astype(np.uint8)).astype(np.float32)
    lo, hi = np.percentile(g[a > .5], [4, 97])
    return np.clip((g - lo) * 9 / (hi - lo), 0, 9)


def points(who, bodies, crown, tall, mid):
    """The first body as points, then where each goes, and its light, for every body after it."""
    body = (bodies[0][..., 3] > .5).astype(np.uint8)
    edge = cv2.distanceTransform(body, cv2.DIST_L2, 5)
    cell = (body.sum() / 3900) ** .5
    rng = np.random.default_rng(7)
    at = []
    for gy in np.arange(0, 1280, cell):
        for gx in np.arange(0, 720, cell):
            x, y = int(gx + rng.random() * cell), int(gy + rng.random() * cell)
            if x < 720 and y < 1280 and body[y, x]:
                at.append((x, y))
    at = np.array(at, np.float32)
    first, lights = at.copy(), light(bodies[0])

    def pick(m, q):
        return m[np.clip(q[:, 1], 0, 1279).astype(int), np.clip(q[:, 0], 0, 719).astype(int)]

    base, move = bytearray(), bytearray()
    for (x, y), l in zip(first, pick(lights, first)):
        for v in (round((x - mid) / tall * 1000), round((y - crown) / tall * 1000)):
            base += int(v).to_bytes(2, "big", signed=True)
        base += bytes([int((edge[int(y), int(x)] / edge.max()) ** .5 * 100), part(who, x, y / 1280), int(l)])
    flat = [np.dstack([b[..., :3] * b[..., 3:], b[..., 3]]).astype(np.float32) for b in bodies]
    for j, b in enumerate(bodies):
        if j:
            at = at + pick(flow(gray(flat[j - 1]), gray(flat[j]), 2), at)
        d = np.clip(np.round((at - first) / tall * 1000), -127, 127).astype(np.int8)
        move += np.dstack([d[:, 0].view(np.uint8), d[:, 1].view(np.uint8), pick(light(b), at).astype(np.uint8)]).tobytes()
    return bytes(base), bytes(move), first, at


def one(job):
    who, percent = job
    p = lit(man(percent) if who == "man" else woman(percent), who)
    return who, percent, (p * 255 + .5).astype(np.uint8)


def app(preview):
    sheet = []
    for who, percents, stand, name in (("man", range(10, 37), MAN, ""), ("woman", range(16, 45, 2), WOMAN, "_f")):
        percents = list(percents)
        tracked = list(np.linspace(percents[0], percents[-1], STEPS))
        with ProcessPoolExecutor(4) as pool:
            out = {p: i for _, p, i in pool.map(one, [(who, p) for p in sorted(set(percents) | set(tracked))], chunksize=3)}
        packed = []
        for p in percents:
            b = io.BytesIO()
            Image.fromarray(out[p], "RGBA").save(b, "webp", quality=84, method=6)
            packed.append(b.getvalue())
        head = bytes([len(packed), percents[0], percents[1] - percents[0]]) + b"".join(len(b).to_bytes(4, "big") for b in packed)
        open(RAW + f"stage_{who}.pak", "wb").write(head + b"".join(packed))
        bodies = [out[p].astype(np.float32) / 255 for p in tracked]
        base, move, first, last = points(who, bodies, *stand)
        open(RAW + f"holo_stage{name}.bin", "wb").write(base)
        open(RAW + f"holo_stage{name}_fat.bin", "wb").write(move)
        print(who, len(packed), "pictures", sum(map(len, packed)) // 1024, "KB,", len(first), "points")
        for p in (percents[0], percents[len(percents) // 2], percents[-1]):
            im = Image.new("RGB", (720, 1280), (5, 11, 24))
            im.paste(Image.fromarray(out[p], "RGBA"), (0, 0), Image.fromarray(out[p], "RGBA"))
            sheet.append(im)
        for q, src in ((first, base), (last, base)):
            im = np.zeros((1280, 720, 3), np.uint8)
            tones = {0: (255, 90, 90), 1: (90, 255, 120), 2: (255, 220, 60), 3: (90, 200, 255), 5: (255, 120, 255), 9: (190, 190, 190)}
            for i, (x, y) in enumerate(q):
                cv2.circle(im, (int(x), int(y)), 3, tones[src[i * 7 + 5]], -1)
            sheet.append(Image.fromarray(im))
    if preview:
        o = Image.new("RGB", (240 * len(sheet), 427))
        for i, im in enumerate(sheet):
            o.paste(im.resize((240, 427)), (i * 240, 0))
        o.save(preview)


def green(i, n=300):
    p = man(10 + 26 * i / (n - 1))
    yy, xx = np.linspace(-1, 1, 1920)[:, None], np.linspace(-1, 1, 1080)[None]
    back = np.array([96, 113, 86], np.float32) / 255 * (1.02 - .34 * (xx ** 2 * .45 + yy ** 2 * .55))[..., None]
    return (np.clip(p[..., :3] + back * (1 - p[..., 3:]), 0, 1) * 255 + .5).astype(np.uint8).tobytes()


if __name__ == "__main__":
    if sys.argv[1] == "app":
        app(sys.argv[2] if len(sys.argv) > 2 else None)
    else:
        to = subprocess.Popen(["ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", "1080x1920", "-r", "30", "-i", "-",
                               "-c:v", "libx264", "-crf", "15", "-preset", "medium", "-pix_fmt", "yuv420p", "-movflags", "+faststart", sys.argv[2]], stdin=subprocess.PIPE)
        with ProcessPoolExecutor(4) as pool:
            for f in pool.map(green, range(300), chunksize=6):
                to.stdin.write(f)
        to.stdin.close()
        to.wait()
