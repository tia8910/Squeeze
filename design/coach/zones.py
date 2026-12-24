"""Draws where each muscle group is on the two home coaches, for the colours on the home.

One picture per coach, two halves side by side. Red, green and blue of the left half are
shoulders, chest and arms; of the right half abs, back width and legs. Points are fractions
of the clip (720 by 1280). Run from the repo root: python3 design/coach/zones.py [preview.png]
"""
import sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

W, H = 720, 1280
OUT = "app/src/main/res/drawable-nodpi/"

# The man, right side of the picture mirrored about MID where he is even.
MID = 0.513
L = {
    "shoulders": [[(.345, .262), (.29, .270), (.250, .295), (.238, .335), (.243, .362), (.275, .352), (.305, .335), (.325, .30)]],
    "chest": [[(.505, .305), (.44, .287), (.36, .292), (.325, .318), (.315, .352), (.335, .385), (.375, .400), (.44, .396), (.495, .376)]],
    "arms": [[(.245, .372), (.300, .350), (.328, .372), (.318, .415), (.295, .455), (.262, .474), (.212, .456), (.220, .405)],
             [(.200, .478), (.255, .488), (.290, .492), (.272, .545), (.240, .592), (.180, .600), (.178, .54)]],
    "abs": [[(.508, .400), (.455, .405), (.428, .430), (.425, .480), (.432, .530), (.455, .556), (.508, .562)]],
    "back": [[(.333, .398), (.372, .412), (.408, .430), (.405, .475), (.375, .500), (.360, .480), (.352, .440)]],
    "legs": [[(.335, .620), (.42, .615), (.492, .640), (.490, .700), (.462, .800), (.315, .800), (.288, .770), (.305, .69)]],
}
# His left arm hangs a little further out than his right.
OUTER = {"arms": .013, "shoulders": .010}
MAN = {k: v + [[(2 * MID - x + OUTER.get(k, 0), y) for x, y in p] for p in v] for k, v in L.items()}

# The woman stands a little turned, so each side has its own points. Over her clothes the
# colour stays broad and soft, and the chest is only the part under the collar bones.
WOMAN = {
    "shoulders": [[(.36, .318), (.27, .325), (.215, .350), (.195, .395), (.235, .410), (.285, .375), (.345, .345)],
                  [(.70, .295), (.80, .300), (.845, .335), (.855, .385), (.810, .395), (.765, .350), (.70, .325)]],
    "chest": [[(.34, .355), (.50, .345), (.68, .340), (.745, .370), (.72, .395), (.50, .400), (.31, .398), (.30, .375)]],
    "arms": [[(.195, .410), (.222, .425), (.218, .50), (.220, .565), (.180, .570), (.183, .48)],
             [(.775, .405), (.855, .400), (.875, .47), (.885, .545), (.800, .560), (.765, .49)]],
    "abs": [[(.36, .535), (.50, .525), (.61, .535), (.62, .60), (.62, .66), (.50, .675), (.37, .665), (.345, .60)]],
    "back": [[(.255, .505), (.315, .525), (.325, .58), (.30, .605), (.285, .57)],
             [(.735, .49), (.66, .525), (.65, .58), (.685, .605), (.71, .55)]],
    "legs": [[(.20, .755), (.35, .765), (.47, .77), (.47, .86), (.18, .86), (.165, .80)],
             [(.51, .77), (.62, .765), (.70, .765), (.725, .80), (.74, .86), (.51, .86)]],
}


def smooth(points):
    """A closed curve through the points."""
    p = np.array(points)
    out = []
    n = len(p)
    for i in range(n):
        a, b, c, d = p[i - 1], p[i], p[(i + 1) % n], p[(i + 2) % n]
        for t in np.linspace(0, 1, 12, endpoint=False):
            out.append(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    return [(x * W, y * H) for x, y in out]


def mask(shapes, blur):
    im = Image.new("L", (W, H))
    d = ImageDraw.Draw(im)
    for s in shapes:
        d.polygon(smooth(s), fill=255)
    return im.filter(ImageFilter.GaussianBlur(blur))


def zones(spec, blur):
    names = ["shoulders", "chest", "arms", "abs", "back", "legs"]
    m = [mask(spec[n], blur) for n in names]
    out = Image.new("RGB", (W * 2, H))
    out.paste(Image.merge("RGB", m[:3]), (0, 0))
    out.paste(Image.merge("RGB", m[3:]), (W, 0))
    return out.resize((W, H // 2), Image.LANCZOS)


STRONG = np.array([0.16, 0.92, 0.52])
BUILD = np.array([1.0, 0.30, 0.20])


def preview(still, z, strong, build):
    """What the shader draws, on the still picture."""
    s = np.asarray(Image.open(OUT + still).convert("RGBA")).astype(float) / 255
    z = np.asarray(z.resize((W * 2, H), Image.BILINEAR)).astype(float) / 255
    six = np.concatenate([z[:, :W], z[:, W:]], axis=2)
    c, a = s[..., :3], s[..., 3:]
    g = six[..., strong].max(axis=2, keepdims=True) if strong else 0 * a
    b = six[..., build].max(axis=2, keepdims=True) if build else 0 * a
    l = (c @ np.array([.3, .59, .11]))[..., None]
    for amount, tint in ((g, STRONG), (b, BUILD)):
        edge = 4 * amount * (1 - amount)
        c = c * (1 - .72 * amount) + tint * (.24 + l * 0.95) * .72 * amount + tint * edge * .16
    return Image.fromarray((np.clip(c, 0, 1) * a * 255 + (1 - a) * np.array([5, 14, 40])).astype("uint8"))


if __name__ == "__main__":
    man, woman = zones(MAN, 7), zones(WOMAN, 13)
    man.save(OUT + "coach_zones.webp", quality=90)
    woman.save(OUT + "coach_f_zones.webp", quality=90)
    if len(sys.argv) > 1:
        sheet = Image.new("RGB", (W * 4, H))
        for i, (st, z, a, b) in enumerate((
            ("coach_scan_line_still.webp", man, [0, 1, 4], [2, 3]), ("coach_scan_line_still.webp", man, [2, 3], [0, 1, 5]),
            ("coach_f_scan_line_still.webp", woman, [0, 4, 5], [2, 3]), ("coach_f_scan_line_still.webp", woman, [2, 3], [0, 1, 5]),
        )):
            sheet.paste(preview(st, z, a, b), (i * W, 0))
        sheet.save(sys.argv[1])
