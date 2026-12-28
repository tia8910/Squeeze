"""Walks the real app on an emulator and says what a user would trip over.

For every screen, in several setups (dark, light, a small phone with large text): text that is hard
to read against what is behind it, buttons too small to hit or with no name for a screen reader,
text drawn over other text or squeezed into a column of letters, and crashes. Everything is written
as text to the log; the screenshots are kept beside it.

    python3 tools/tour/tour.py app.apk out/

With TOUR_LANG=arabic the same walk is made in Arabic: the buttons are found by their Arabic words,
and any English left on a screen is reported too.
"""
import io
import json
import os
import base64
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

from PIL import Image

PKG = os.environ.get("TOUR_PKG", "fit.squeeze.app.debug")
ACT = PKG + "/com.squeeze.app.MainActivity"
LINKS = ["body", "train", "fuel", "insights", "you", "scan", "log", "form", "physique", "morning", "alarm", "story", "journey",
         "pro", "stopwatch", "ask", "road", "tip", "progress", "machine", "compare", "awards", "share", "video", "guide/back-squat", "flex", "meal"]
# Screens that change with the setup enough to be worth seeing in every one.
CORE = ["body", "train", "fuel", "insights", "you", "scan", "log", "alarm", "stopwatch", "ask", "road", "awards", "pro", "progress", "flex", "meal", "games"]
# Pages inside a page, by the words on their tab.
TABS = {"fuel": ["Your foods", "Your plan"], "train": ["Plan", "Progress", "Tools"]}
NEXT = ["Get started", "Let's begin", "Skip", "That is my goal", "Show me my plan", "See my plan", "Continue",
        # The question about usage stats: a test phone never sends any.
        "No thanks"]
OUT = sys.argv[2]
ARABIC = os.environ.get("TOUR_LANG") == "arabic"
WORDS = json.load(open("app/src/main/assets/i18n/ar.json", encoding="utf8")) if ARABIC else {}
TRAIN_DAYS = r"تدرّب .*أسبوعيًا" if ARABIC else r"Train \d day"
# Names and marks that stay in Latin letters in an Arabic screen.
LATIN = re.compile(r"squeeze(\.?fit)?|google|play|pro|health|connect|bmi|rir|rpe|emom|amrap|tabata|pdf|json|csv|gps|dexa|xp|pr|https?|www|fit|en|drive", re.I)
def move_words():
    """The words of the exercise names, which stay in English in every language (MoveNames.kt)."""
    root = "core/src/commonMain/kotlin/com/squeeze/core/"
    said = " ".join(re.sub(r"[^A-Za-z ]", " ", v) for v in WORDS.values() if re.search(r"[A-Za-z]{3}", v))
    for f in ("workout/MoveNames.kt", "workout/ExerciseGuides.kt", "workout/Calisthenics.kt", "workout/PowerTraining.kt", "workout/Flexibility.kt",
              "workout/Equipment.kt", "program/ExerciseLibrary.kt", "form/FormLibrary.kt"):
        for name in re.findall(r'"([A-Z][^"|.]{2,48})"', open(root + f, encoding="utf8").read()):
            said += " " + re.sub(r"[^A-Za-z ]", " ", name)
    words = {w.lower() for w in said.split()}
    return words | {w + "s" for w in words}


MOVES = move_words() if ARABIC else set()
# What the phone's cameras see: a test pattern, or a video fed in from this computer.
CAMERA = os.environ.get("TOUR_CAMERA", "emulated")
crashes = 0
stucks = 0
unread = []
asked = []
deaths = 0
# How the phone draws. Software drawing can take the whole phone down, so each restart tries the next way.
GPUS = [os.environ["TOUR_GPU"]] if os.environ.get("TOUR_GPU") else ["swiftshader_indirect", "swangle_indirect", "guest"]


def adb(*a, raw=False, t=60):
    try:
        r = subprocess.run(["adb", *a], capture_output=True, timeout=t).stdout
    except subprocess.TimeoutExpired:
        r = b""
    return r if raw else r.decode("utf8", "replace")


def alive():
    return "yes" in adb("shell", "echo yes", t=20)


def revive(where):
    """Says why the phone stopped, then starts it again with its data as it was."""
    global deaths
    if alive():
        return False
    deaths += 1
    print(f"!!! The phone itself stopped on {where} (stop {deaths})")
    for why in ("tail -n 25 emulator.log", "sudo dmesg | grep -iE 'oom|killed|segfault|qemu' | tail -n 8", "free -m"):
        print(subprocess.run(why, shell=True, capture_output=True, text=True).stdout)
    if deaths > 8:
        sys.exit("The phone keeps stopping")
    subprocess.run("pkill -9 -f qemu-system; sleep 3; rm -f $ANDROID_AVD_HOME/tour.avd/*.lock", shell=True)
    gpu = GPUS[deaths % len(GPUS)]
    print("    starting it again, drawing with", gpu)
    subprocess.Popen(f"nohup emulator -avd tour -no-window -no-audio -no-boot-anim -no-snapshot -no-metrics -gpu {gpu} "
                     f"-memory 4096 -camera-front {CAMERA} -camera-back {CAMERA} > emulator.log 2>&1",
                     shell=True, start_new_session=True)
    for _ in range(80):
        time.sleep(4)
        if adb("shell", "getprop sys.boot_completed", t=20).strip() == "1":
            break
    else:
        return True
    time.sleep(12)
    return True


def sh(cmd):
    return adb("shell", cmd)


class Node:
    def __init__(self, e, parent):
        self.parent = parent
        self.text = e.get("text", "").strip()
        self.desc = e.get("content-desc", "").strip()
        self.cls = e.get("class", "").split(".")[-1]
        self.click = e.get("clickable") == "true" or e.get("checkable") == "true"
        self.enabled = e.get("enabled") == "true"
        self.scroll = e.get("scrollable") == "true"
        self.pkg = e.get("package", "")
        self.box = tuple(map(int, re.findall(r"-?\d+", e.get("bounds", "[0,0][0,0]"))))
        self.kids = [Node(k, self) for k in e]

    def walk(self):
        yield self
        for k in self.kids:
            yield from k.walk()

    def cut(self):
        """Half scrolled out of view: its size, words and background are not the real ones."""
        p = self.parent
        while p:
            if p.scroll and any(abs(self.box[i] - p.box[i]) <= 2 for i in range(4)) and self.box != p.box:
                if self.box[1] <= p.box[1] + 2 or self.box[3] >= p.box[3] - 2:
                    return True
                if self.box[2] - self.box[0] < p.box[2] - p.box[0] - 4 and (self.box[0] <= p.box[0] + 2 or self.box[2] >= p.box[2] - 2):
                    return True
            p = p.parent
        return False

    def words(self):
        return " ".join(w for n in self.walk() for w in (n.text, n.desc) if w)


def dump():
    for _ in range(4):
        sh("uiautomator dump --compressed /sdcard/w.xml")
        x = sh("cat /sdcard/w.xml")
        if "<hierarchy" in x:
            try:
                return [n for e in ET.fromstring(x[x.index("<?xml"):]) for n in Node(e, None).walk()]
            except ET.ParseError:
                pass
        time.sleep(1)
    return []


def shot(name):
    b = adb("exec-out", "screencap", "-p", raw=True)
    try:
        im = Image.open(io.BytesIO(b)).convert("RGB")
        im.save(os.path.join(OUT, name + ".jpg"), quality=80)
        if os.environ.get("TOUR_LOG_SHOTS"):
            # A small copy in the log itself, for a reviewer who cannot open the saved files.
            small = im.resize((360, im.height * 360 // im.width))
            jpg = io.BytesIO()
            small.save(jpg, "JPEG", quality=46)
            print(f"SHOT {name} {base64.b64encode(jpg.getvalue()).decode()}")
        return im
    except Exception:
        return None


def T(words):
    """The words as the screen shows them."""
    return WORDS.get(words, words)


def tap(n):
    x0, y0, x1, y1 = n.box
    sh(f"input tap {(x0 + x1) // 2} {(y0 + y1) // 2}")


def tap_text(nodes, *want):
    for w in want:
        for n in nodes:
            if n.enabled and (n.text in (w, T(w)) or n.desc in (w, T(w))):
                tap(n)
                return w
    return None


def lum(c):
    def f(v):
        v /= 255
        return v / 12.92 if v <= 0.03928 else ((v + 0.055) / 1.055) ** 2.4
    return 0.2126 * f(c[0]) + 0.7152 * f(c[1]) + 0.0722 * f(c[2])


def contrast(im, box):
    x0, y0, x1, y1 = box
    x0, y0, x1, y1 = max(0, x0), max(0, y0), min(im.width, x1), min(im.height, y1)
    if x1 - x0 < 6 or y1 - y0 < 6:
        return None
    c = im.crop((x0, y0, x1, y1))
    if c.width * c.height > 400_000:
        c.thumbnail((800, 800))
    ls = sorted(map(lum, c.getdata()))
    mid = ls[len(ls) // 2]
    # The ground is the middle value; the letters are whichever end stands further from it.
    # A short word in a wide box is a small share of it, so the ends are taken close to the edge.
    lo, hi = ls[int(len(ls) * 0.003)], ls[int(len(ls) * 0.997) - 1]
    return max((mid + 0.05) / (lo + 0.05), (hi + 0.05) / (mid + 0.05))


said_before = set()


def judge(name, nodes, im, density):
    dp = lambda px: px * 160 / density
    said = []
    mine = [n for n in nodes if n.pkg == PKG]
    texts = [n for n in mine if n.text]
    for n in mine:
        w, h = dp(n.box[2] - n.box[0]), dp(n.box[3] - n.box[1])
        on = n.box[1] >= 0 and im and n.box[3] < im.height - 2 and h > 2
        on = on and not n.cut()
        if n.click and on:
            if not n.words():
                said.append(f"NO NAME   {n.cls} {w:.0f}x{h:.0f}dp at {n.box}")
            if min(w, h) < 40:
                said.append(f"SMALL     {w:.0f}x{h:.0f}dp '{n.words()[:50]}'")
        if ARABIC and n.text and on:
            left = [x for x in re.findall(r"[A-Za-z]{2,}", n.text) if not LATIN.fullmatch(x) and x.lower() not in MOVES]
            if left:
                said.append(f"ENGLISH   '{n.text[:90]}'")
        if n.text and on:
            if w < 34 and h > 60 and len(n.text) > 4:
                said.append(f"SQUEEZED  {w:.0f}x{h:.0f}dp '{n.text[:50]}'")
            c = contrast(im, n.box)
            if c and c < (3.0 if h > 30 else 4.3) and n.enabled and not (n.parent and not n.parent.enabled):
                said.append(f"FAINT     {c:.1f}:1 '{n.text[:60]}'")
    for i, a in enumerate(texts):
        for b in texts[i + 1:]:
            x = min(a.box[2], b.box[2]) - max(a.box[0], b.box[0])
            y = min(a.box[3], b.box[3]) - max(a.box[1], b.box[1])
            if x > 8 and y > 8:
                small = min((n.box[2] - n.box[0]) * (n.box[3] - n.box[1]) for n in (a, b))
                family = a in list(b.walk()) or b in list(a.walk())
                if small and x * y / small > 0.35 and not family:
                    said.append(f"OVERLAP   '{a.text[:36]}' with '{b.text[:36]}'")
    for s in dict.fromkeys(said):
        if (name, s) not in said_before:
            print("   !", s)
        said_before.add((name, s))
    return texts


def ours(log):
    """Whether a crash log is this app's. The phone's own programs can stop too, most often its
    status bar just after a restart. A log that names nobody counts as ours."""
    # A program of the phone is named by its path, "/vendor/bin/hw/…"; a second process of an app by ":name".
    names = [(a or b).split(":")[0] for a, b in re.findall(r"Process: ([^\s,]+)|>>> (\S+)", log)]
    # The tool this script reads the screen with sometimes stops itself, and its log has no names.
    if not names and "com.android.commands.uiautomator" in log and PKG not in log:
        return False
    return not names or PKG in names


def crashed(where):
    global crashes
    log = adb("logcat", "-d", "-b", "crash", t=20)
    if "FATAL" in log or "beginning of crash" in log and PKG in log:
        if not ours(log):
            print(f"   (a program of the phone itself stopped on {where}: {log[:600]})")
            adb("logcat", "-b", "crash", "-c")
            return
        crashes += 1
        print(f"!!! CRASH on {where}\n" + "\n".join(log.splitlines()[:45]))
        adb("logcat", "-b", "crash", "-c")


def stuck():
    """What the app was doing when it stopped answering: its main and drawing threads, for the first two times."""
    global stucks
    stucks += 1
    if stucks > 2:
        return
    log = sh("su 0 sh -c 'cat $(ls -t /data/anr/* | head -1)'")
    for block in log.split("\n\n"):
        if re.match(r'\s*"(main|RenderThread|scan-line)"', block):
            print("\n".join("      " + l[:170] for l in block.strip().splitlines()[:26]))


def see(name, density, pages=6, link=None):
    """Reads a screen from top to bottom. If the phone stops on the way, starts it and reads once more."""
    if read(name, density, pages):
        return
    # The phone's own question about notifications can come up over a screen. It was answered just now.
    if asked:
        asked.clear()
        time.sleep(2)
        if read(name, density, pages):
            return
    if revive(name) and link:
        open_link(link, 9)
        if read(name + " again", density, pages):
            return
        revive(name)
    unread.append(name)


def read(name, density, pages):
    print(f"\n=== {name}")
    told = set()
    before = None
    for page in range(pages):
        nodes = dump()
        im = shot(f"{name.replace('/', '_')}_{page}")
        if not nodes:
            print(f"   (nothing could be read) {sh('uiautomator dump /sdcard/w.xml 2>&1')[:200]}")
            return False
        if not any(n.pkg == PKG for n in nodes):
            print("   not in the app:", nodes[0].pkg, " | ".join(n.text for n in nodes if n.text)[:200])
            if any("responding" in n.text for n in nodes):
                stuck()
            if tap_text(nodes, "Don’t allow", "Don't allow", "Wait", "Close app") and "permissioncontroller" in nodes[0].pkg:
                asked.append(name)
            crashed(name)
            return False
        texts = judge(name, nodes, im, density)
        seen = [n.text for n in texts]
        fresh = [t for t in seen if t not in told]
        told.update(fresh)
        print(f"   [{page}] " + " | ".join(t.replace("\n", " ") for t in fresh))
        now = [(n.text, n.box) for n in texts]
        if now == before or not any(n.scroll for n in nodes):
            break
        before = now
        w, h = im.size if im else (1080, 2400)
        sh(f"input swipe {w // 2} {int(h * .72)} {w // 2} {int(h * .3)} 500")
        time.sleep(1.2)
    crashed(name)
    return True


def open_link(link, wait=3.5):
    sh(f"am start -W -n {ACT} -a android.intent.action.VIEW -d https://squeeze.fit/open/{link}")
    time.sleep(wait)


def density_now():
    return int(re.findall(r"\d+", sh("wm density"))[-1])


def onboard(density):
    sh(f"am start -W -n {ACT}")
    time.sleep(9)
    done = 0
    for i in range(18):
        nodes = dump()
        im = shot(f"start_{i:02d}")
        print(f"\n=== start {i}")
        texts = judge("start", nodes, im, density)
        print("   " + " | ".join(n.text for n in texts))
        words = [n.text for n in texts]
        if any(n.pkg != PKG and "permission" in n.pkg for n in nodes):
            print("   ! a permission question here")
            tap_text(nodes, "Don’t allow", "Don't allow")
            time.sleep(1)
            continue
        if T("Light app") in words:
            # The look changes under the finger: seen in light, then back to the dark the tour starts from.
            tap_text(nodes, "Light app")
            time.sleep(2)
            nodes = dump()
            judge("start light", nodes, shot("start_light"), density)
            tap_text(nodes, "Dark app")
            time.sleep(1)
            nodes = dump()
        if T("Man") in words:
            tap_text(nodes, "Man")
            time.sleep(1)
            nodes = dump()
        hit = tap_text(nodes, *NEXT)
        if not hit:
            t = next((n for n in nodes if re.match(TRAIN_DAYS, n.text)), None)
            if t:
                tap(t)
                hit = t.text
        print("   tapped:", hit)
        if hit is None:
            break
        done += 1
        time.sleep(3.5 if hit != "Show me my plan" else 6)
    crashed("start")
    return done


def at_the_start():
    return any(n.text in (T("Get started"), T("Let's begin"), T("Choose your language")) for n in dump())


def act_free(on):
    """A test build is always Pro; this makes it act as a free user until told otherwise."""
    f = "shared_prefs/squeeze_entitlements.xml"
    sh(f"am force-stop {PKG}")
    sh(f"run-as {PKG} sh -c \"[ -f {f} ] || echo '<map></map>' > {f}\"")
    sh(f"run-as {PKG} sed -i -e 's#<boolean name=.act_free. value=.[a-z]*. />##' -e 's#<map />#<map></map>#' -e 's#</map>#<boolean name=\"act_free\" value=\"{str(on).lower()}\" /></map>#' {f}")
    print("   as a free user:", sh(f"run-as {PKG} grep -o 'act_free.*' {f}"))
    sh("sync")


def up():
    """A finger moving up the middle of the screen, whatever its size."""
    size = re.findall(r"(\d+)x(\d+)", sh("wm size"))
    w, h = map(int, size[-1]) if size else (1080, 2400)
    sh(f"input swipe {w // 2} {int(h * .7)} {w // 2} {int(h * .3)} 300")


def record(density, kg, waist, neck, name="celebration"):
    """One tape measurement, typed the way a user would. True once it is saved."""
    open_link("scan")
    nodes = dump()
    print("   scan offers:", " | ".join(n.text or n.desc for n in nodes if n.text or n.desc)[:900])
    if not nodes:
        return False
    # "Enter measurements" is a choice low on the page, then the button that starts it, under the same words.
    for _ in range(6):
        if any(n.text == T("Enter measurements") for n in nodes):
            break
        up()
        time.sleep(1)
        nodes = dump()
    if tap_text(nodes, "Enter measurements"):
        time.sleep(1)
        up()
        time.sleep(1)
        again = [n for n in dump() if n.text == T("Enter measurements")]
        if again:
            tap(max(again, key=lambda n: n.box[1]))
        time.sleep(1)
        nodes = dump()
    if any(n.cls == "EditText" for n in nodes):
        hit = "Enter measurements"
    else:
        hit = tap_text(nodes, "Type my measurements", "Enter by hand", "Tape measure", "I have a tape", "Manual", "Use a tape instead")
    if not hit:
        n = next((n for n in nodes if re.search(r"tape|by hand|type", n.text, re.I)), None)
        if not n:
            return False
        tap(n)
    time.sleep(2.5)
    for value in (kg, neck, waist):
        fields = [n for n in dump() if n.cls == "EditText"]
        i = {kg: 0, neck: 1, waist: 2}[value]
        if len(fields) <= i:
            break
        tap(fields[i])
        time.sleep(.8)
        sh("input keyevent KEYCODE_MOVE_END " + "KEYCODE_DEL " * 6)
        sh(f"input text {value}")
    # The number pad covers the Save button: put it away before reading and saving.
    sh("input keyevent KEYCODE_BACK")
    time.sleep(1.5)
    see(name + " form", density, 3)
    for _ in range(8):
        if tap_text(dump(), "Save measurement"):
            break
        up()
    else:
        print("   ! the measurement was not saved")
        return False
    time.sleep(4)
    see(name, density, 4)
    if tap_text(dump(), "Open my week"):
        time.sleep(4)
        see(name + " open", density, 4)
    else:
        print("   ! no week to open")
    return True


def main():
    os.makedirs(OUT, exist_ok=True)
    print(adb("install", "--no-incremental", "-r", "-g", sys.argv[1], t=300))
    for k in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        sh(f"settings put global {k} 0")
    # Permissions are asked for the way a user meets them.
    sh(f"pm revoke {PKG} android.permission.POST_NOTIFICATIONS")
    adb("logcat", "-b", "crash", "-c")
    d = density_now()
    if ARABIC:
        sh(f"run-as {PKG} sh -c \"mkdir -p shared_prefs; echo '<map><string name=\\\"language\\\">ARABIC</string></map>' > shared_prefs/squeeze_ui.xml\"")
        print("   language:", sh(f"run-as {PKG} cat shared_prefs/squeeze_ui.xml"))
    onboard(d)
    sh("sync")
    # The phone can stop just as the first answers are saved and forget them. Every screen after
    # that would be the first one, so the questions are answered again.
    for _ in range(3):
        see("home, first time", d, link="body")
        open_link("body", 6)
        if not at_the_start():
            break
        print("   ! back at the start: answering again")
        onboard(d)
        sh("sync")
        time.sleep(3)
    else:
        sys.exit("The app never got past its first questions")
    # The saved screen as a free user meets it, doors closed; test builds are Pro otherwise.
    act_free(True)
    for again in range(4):
        if record(d, "82", "88", "39"):
            break
        # The phone may have stopped on the way: start it and type the measurement once more.
        if revive("the measurement"):
            open_link("body", 12)
    act_free(False)
    home_line()
    for l in LINKS:
        open_link(l)
        see("dark " + l, d, link=l)
        for tab in TABS.get(l, []):
            # A tab keeps its place at the top of the page, so go back up to it first.
            sh(f"am force-stop {PKG}")
            open_link(l, 8)
            for _ in range(6):
                if any(n.text == T(tab) for n in dump()):
                    break
                sh("input swipe 540 900 540 1900 200")
                time.sleep(.6)
            if tap_text(dump(), tab):
                time.sleep(2.5)
                see(f"dark {l} {tab.lower()}", d)
            else:
                shot(f"no_tab_{l}")
                print(f"   ! no tab called {tab} in {l}. There is: " + " | ".join(n.text for n in dump() if n.text)[:400])
    play_games()
    if ARABIC:
        # The look does not change with the language, so the small phone is what is left to see.
        small_phone()
        finish()
        return
    print("\n\n##### light")
    sh(f"am force-stop {PKG}")
    # Nothing is stored until the look has been changed once, so it is written, not only edited.
    sh(f"run-as {PKG} sed -i -e '/theme_mode/d' -e 's#</map>#<string name=\"theme_mode\">LIGHT</string></map>#' shared_prefs/squeeze_ui.xml")
    print("   look now:", sh(f"run-as {PKG} grep -o 'theme_mode.*' shared_prefs/squeeze_ui.xml"))
    for l in CORE:
        open_link(l, 7 if l == CORE[0] else 3.5)
        see("light " + l, d, link=l)
    small_phone()
    finish()


def play_games():
    """Opens each game and makes a move or two, for the pictures and to know that none of them stops."""
    print("\n\n##### the games")
    games = {
        "Squeeze the plates": lambda: [sh(f"input swipe {x} 1200 {x} 1210 120") or time.sleep(.8) for x in (300, 540, 800, 540, 540)],
        "Pump chain": lambda: [sh(f"input swipe 200 {y} 900 {y} 500") or time.sleep(.6) for y in (1200, 1500, 1700)],
        "Week after week": lambda: tap_last(),
        "Champion's plate": lambda: tap_last(),
        "Play with your body": lambda: tap_last(),
    }
    for title, move in games.items():
        open_link("games", 4)
        for _ in range(5):
            if tap_text(dump(), title):
                break
            sh("input swipe 540 1700 540 900 300")
            time.sleep(1)
        else:
            print(f"   ! no game called {title}")
            continue
        time.sleep(4)
        name = "game " + title.lower().replace("'", "")
        shot(f"{name}_0")
        move()
        time.sleep(2)
        shot(f"{name}_1")
        crashed(name)
        sh("input keyevent 4")
        time.sleep(1)


def tap_last():
    """The lowest thing on the page that can be tapped: a game's button."""
    found = [n for n in dump() if n.text and n.box[3] > 1400]
    if found:
        tap(max(found, key=lambda n: n.box[1]))


def home_line():
    """The line of light on the home runs only with animation on, so it is filmed on its own."""
    print("\n\n##### the line of light on the home")
    sh("settings put global animator_duration_scale 1")
    sh(f"am force-stop {PKG}")
    # A cold start takes this phone about ten seconds, so it is filmed for long enough to see it.
    open_link("body", 5)
    for i in range(16):
        shot(f"line_{i:02d}")
        time.sleep(.6)
    sh("settings put global animator_duration_scale 0")
    sh(f"am force-stop {PKG}")
    crashed("home line")


def small_phone():
    print("\n\n##### small phone, large text")
    sh("wm size 720x1280; wm density 320; settings put system font_scale 1.3")
    time.sleep(3)
    for l in CORE:
        open_link(l, 5)
        see("small " + l, 320, 5, link=l)
    if not record(320, "81.4", "86", "39", "small celebration"):
        print("   ! no second measurement")


def finish():
    print(f"\nDone. Crashes: {crashes}. Phone stops: {deaths}. Screens not read: {len(unread)} {unread}")
    if crashes or unread:
        sys.exit(1)


if __name__ == "__main__":
    main()
