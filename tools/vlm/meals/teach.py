"""Writes app/src/main/assets/clip_food.json: the foods the meal scan can name.

Every food starts as the text descriptions in ../food_prompts.py. They are then nudged by the
training plates of Nutrition5k that hold one food, seen through the phone's own compressed model,
and kept close to where they started so the foods without plates do not suffer.

    python tools/vlm/meals/teach.py        # about five minutes on four cores
"""
import base64, collections, concurrent.futures as cf, csv, io, json, os, random, sys, urllib.request
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__)); sys.path[:0] = [HERE, os.path.dirname(HERE)]
import clip_io as clip, food_prompts as P
from labels import R
from plate import crops, find, regions
from ring import ring

BASE = "https://storage.googleapis.com/nutrition5k_dataset/nutrition5k_dataset/"
DISH='''Pizza|Burger|Sandwich|Hot dog|Shawarma wrap|Burrito|Tacos|Nachos|Sushi|Dumplings|Spring rolls|Samosa|Curry|Bibimbap|Soup|Creamy soup|Lentil soup|Ramen|Molokhia|Mahshi|Moussaka|Hawawshi|Feteer|Pancakes|Croissant|Doughnut|Cake|Cheesecake|Brownie|Apple pie|Pudding|Konafa|Cookies|Ice cream|Lasagne|Koshary|Shakshuka|Pasta with meat sauce|Pasta with cream sauce|Macaroni and cheese|Risotto|Noodles|Fried rice|Caesar salad|Greek salad|Salad|Garlic bread|Latte|Coffee|Orange juice|Milk|Cola|Whey protein|Omelette'''.split('|')


def get(path):
    return urllib.request.urlopen(BASE + path, timeout=60).read()


def plates():
    """Up to 22 training plates for each food that has any: (food, dish)."""
    train = set(get("dish_ids/splits/depth_train_ids.txt").decode().split()) - set(get("dish_ids/splits/depth_test_ids.txt").decode().split())
    by = collections.defaultdict(list)
    for cafe in ("cafe1", "cafe2"):
        for x in csv.reader(io.StringIO(get(f"metadata/dish_metadata_{cafe}.csv").decode())):
            if x[0] not in train or float(x[2]) < 8:
                continue
            g = collections.Counter()
            for i in range(6, len(x) - 6, 7):
                g[R[x[i + 1]][0] if x[i + 1] in R else x[i + 1]] += float(x[i + 2])
            food, grams = g.most_common(1)[0]
            if grams > .8 * float(x[2]) and any(food == v[0] for v in R.values()):
                by[food].append(x[0])
    random.seed(1)
    return [(f, d) for f, ds in by.items() for d in random.sample(ds, min(len(ds), 22))]


def look(row):
    food, dish = row
    try:
        os.makedirs("n5d", exist_ok=True)
        im = Image.open(io.BytesIO(get(f"imagery/realsense_overhead/{dish}/rgb.png"))).convert("RGB")
        open(f"n5d/{dish}.png", "wb").write(get(f"imagery/realsense_overhead/{dish}/depth_raw.png"))
        f, plate, lab, tex = find(im, start=ring(dish)[0][:3])
        rs = regions(f, lab, tex)
        return food, crops(im, sorted(rs, key=lambda r: -r.sum())[:2] + ([f] if len(rs) > 1 else []), masked=False)
    except Exception as e:  # a few dishes have no overhead picture
        return food, []


def fit(V0, group, X, y, n, keep=.1, steps=120):
    """Softmax over the best vector of each food, pulled back to the text by [keep]."""
    V = V0.astype(np.float32).copy(); X = X.astype(np.float32); w = 1 / np.sqrt(np.bincount(y, minlength=n)[y]); w /= w.sum()
    start = np.array([np.where(group == c)[0][0] for c in range(n)]); N = np.arange(len(X)); m = 0
    for _ in range(steps):
        S = X @ V.T; L = np.maximum.reduceat(S, start, 1); q = np.exp(100 * (L - L.max(1, keepdims=True))); q /= q.sum(1, keepdims=True)
        q[N, y] -= 1; q *= w[:, None]; g = (q[:, group] * (S >= L[:, group] - 1e-7)).T @ X + keep * (V - V0); m = .8 * m + g; V -= .12 * m
    return V


def main():
    names = list(P.FOODS) + ["__none__"]; V = []; group = []
    for i, n in enumerate(names):
        words, shapes = (P.FOODS[n], P.TEMPLATES) if n in P.FOODS else (P.NONE, P.NONE_TEMPLATES)
        for w in words:
            V.append(clip.text([t.format(w) for t in shapes]).mean(0)); group.append(i)
    V, group = np.array(V), np.array(group)
    with cf.ProcessPoolExecutor(4) as x:
        seen = list(x.map(look, plates(), chunksize=8))
    X = clip.image([c for _, cs in seen for c in cs]); y = np.array([names.index(f) for f, cs in seen for _ in cs])
    print(len(X), "pictures of", len(set(y)), "foods")
    W = fit(V, group, X, y, len(names)); s = abs(W).max(1); q = np.round(W / s[:, None] * 127).astype(np.int8)
    foods = [{"name": n, "words": int((group == i).sum()), **({"load": P.LOAD[n]} if n in P.LOAD else {}), **({"poured": True} if n in P.POURED else {}), **({"dish": True} if n in DISH else {})} for i, n in enumerate(names)]
    out = sys.argv[1] if len(sys.argv) > 1 else clip.ROOT + "/app/src/main/assets/clip_food.json"
    json.dump({"about": "Food names for the on-device OpenCLIP ViT-B/32 image model. Starts from text descriptions; adjusted on training plates of Nutrition5k (Google Research, CC BY 4.0).",
               "foods": foods, "scale": [round(float(x), 6) for x in s], "vectors": base64.b64encode(q.tobytes()).decode()}, open(out, "w"), separators=(",", ":"))


if __name__ == "__main__":
    main()
