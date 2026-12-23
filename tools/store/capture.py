"""Full size pictures of the real app for the store listing.

Lives through eight weeks on an emulator, one tape measurement a week, then scans the coach's own
photo, ticks some meals, logs some sets, and keeps every screen worth showing at full size. The
person in the pictures is the app's coach and the numbers are made up.

    python3 tools/store/capture.py app.apk out/
"""
import base64
import datetime
import io
import os
import re
import sys
import time

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "tour"))
import tour  # noqa: E402
from PIL import Image  # noqa: E402
from tour import ACT, PKG, adb, dump, open_link, sh, tap, tap_text  # noqa: E402

TODAY = datetime.date.today()
WEIGHT = [77.8, 77.4, 77.1, 76.6, 76.2, 75.9, 75.5, 75.2]
WAIST = [83.0, 82.3, 81.7, 80.9, 80.2, 79.7, 79.0, 78.4]
day = TODAY


def on(d):
    """Sets the phone's day, at 9:41."""
    global day
    day = d
    adb("root")
    time.sleep(2)
    adb("wait-for-device")
    sh("settings put global auto_time 0; settings put global auto_time_zone 0")
    sh(f"date {d:%m%d}0941{d:%Y}.00")
    sh("settings put global sysui_demo_allowed 1")
    demo = "am broadcast -a com.android.systemui.demo -e command "
    sh(demo + "enter")
    sh(demo + "clock -e hhmm 0941")
    sh(demo + "notifications -e visible false")
    sh(demo + "battery -e level 100 -e plugged false")
    sh(demo + "network -e wifi show -e level 4 -e fully true")


def safe():
    """Starts the phone again if it stopped, on the same day."""
    if tour.revive("the store pictures"):
        on(day)


def keep(name):
    b = adb("exec-out", "screencap", "-p", raw=True)
    try:
        im = Image.open(io.BytesIO(b)).convert("RGB")
    except Exception:
        print("   no picture:", name)
        return
    im.save(os.path.join(tour.OUT, name + ".jpg"), quality=95)
    o = io.BytesIO()
    im.save(o, "JPEG", quality=92, subsampling=0)
    d = base64.b64encode(o.getvalue()).decode()
    parts = [d[i:i + 60_000] for i in range(0, len(d), 60_000)]
    for i, p in enumerate(parts):
        print(f"HQ {name} {i} {len(parts)} {p}")


def up(share=.42):
    w, h = map(int, re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1])
    sh(f"input swipe {w // 2} {int(h * .74)} {w // 2} {int(h * (.74 - share))} 700")
    time.sleep(1.5)


def pages(name, n):
    words = []
    for i in range(n):
        keep(f"{name}_{i}")
        nodes = dump()
        words.append(" | ".join(x.text or x.desc for x in nodes if x.text or x.desc)[:500])
        up()
    print(f"[{name}] " + "\n      ".join(words))


def page(link, n=1, wait=30):
    safe()
    sh(f"am force-stop {PKG}")
    open_link(link, wait)
    pages(link.replace("/", "_"), n)


def step_to(label, want):
    """Presses minus or plus beside a number until it reads what is wanted."""
    for _ in range(25):
        nodes = [n for n in dump() if n.text]
        i = next((k for k, n in enumerate(nodes) if n.text.startswith(label)), None)
        if i is None:
            print("   no number called", label)
            return
        after = nodes[i + 1:i + 6]
        now = next((float(n.text) for n in after if re.fullmatch(r"\d+(\.\d+)?", n.text)), None)
        if now is None or abs(now - want) < .5:
            print("  ", label, now)
            return
        sign = next((n for n in after if n.text == ("−" if now > want else "+")), None)
        if not sign:
            return
        tap(sign)
        time.sleep(.4)


def onboard():
    sh(f"am start -W -n {ACT}")
    time.sleep(10)
    for _ in range(18):
        nodes = dump()
        words = [n.text for n in nodes if n.text]
        print("   start:", " | ".join(words)[:200])
        if any(n.pkg != PKG and "permission" in n.pkg for n in nodes):
            tap_text(nodes, "Don’t allow", "Don't allow")
            time.sleep(2)
            continue
        if "Lose fat" in words:
            tap_text(nodes, "Lose fat")
            time.sleep(1)
        if "Man" in words:
            tap_text(nodes, "Man")
            step_to("Weight", 78)
            time.sleep(1)
        if "Where are we going?" in words:
            step_to("Body fat today", 15)
            step_to("Target body fat", 10)
            print("   goal:", " | ".join(n.text for n in dump() if n.text)[:300])
        nodes = dump()
        hit = tap_text(nodes, *tour.NEXT)
        if not hit:
            t = next((n for n in nodes if re.match(r"Train \d day", n.text)), None)
            if not t:
                break
            tap(t)
        time.sleep(4 if hit != "Show me my plan" else 8)


def pick(name, i):
    """Puts one of the app's own pictures on the phone and chooses it."""
    im = Image.open("app/src/main/res/drawable-nodpi/" + name).convert("RGB")
    im.resize((im.width * 2, im.height * 2), Image.LANCZOS).save("pick.jpg", quality=95)
    adb("push", "pick.jpg", f"/sdcard/Pictures/pick{i}.jpg")
    sh("content call --uri content://media --method scan_volume --arg external_primary")
    time.sleep(3)
    if not i:
        keep("scan_pose")
    for _ in range(8):
        if tap_text(dump(), "Upload front photo", "Upload a photo"):
            break
        time.sleep(2)
    for _ in range(20):
        time.sleep(3)
        photo = next((n for n in dump() if n.desc.startswith("Photo")), None)
        if photo:
            tap(photo)
            time.sleep(2)
            tap_text(dump(), "Add", "Done", "Select")
            return


def reading():
    """Whether the photo was taken: the first step is left, or the refusal stays off the screen."""
    for _ in range(45):
        time.sleep(4)
        words = " | ".join(n.text or n.desc for n in dump() if n.text or n.desc)
        if "We couldn't read that photo" in words:
            return False
        if words and "Upload front photo" not in words:
            return True
    return True


def photo_scan():
    sh(f"pm revoke {PKG} android.permission.CAMERA")
    sh(f"pm set-permission-flags {PKG} android.permission.CAMERA user-set user-fixed")
    sh(f"am force-stop {PKG}")
    open_link("scan", 9)
    step_to("WEIGHT TODAY", 75)
    keep("scan_start")
    tap_text(dump(), "Start the scan")
    time.sleep(8)
    adb("logcat", "-b", "main", "-c")
    # The same photo twice: one that is refused and then read says the phone was at fault, not the photo.
    for i, name in enumerate(("pose_m_front.webp", "pose_m_front.webp", "coach2_front.jpg", "coach_front.jpg")):
        pick(name, i)
        if reading():
            print("   being read:", name)
            break
        print("   refused:", name, "|", " | ".join(n.text for n in dump() if n.text)[-400:])
        print("   the app noted:", adb("logcat", "-d", "-v", "raw", "-s", "SqueezeNote:E", t=30)[:3000])
        adb("logcat", "-b", "main", "-c")
        keep(f"refused_{i}")
    else:
        return False
    end = time.time() + 1500
    i = 0
    while time.time() < end:
        nodes = dump()
        words = [n.text or n.desc for n in nodes if n.text or n.desc]
        tap_text(nodes, "Show my report now")
        if "Retake" in words:
            time.sleep(3)
            pages("result", 6)
            for _ in range(8):
                if tap_text(dump(), "Save"):
                    time.sleep(9)
                    pages("saved", 2)
                    return True
                sh("input swipe 540 700 540 1900 250")
                time.sleep(1)
            return False
        if i in (6, 12, 20):
            keep(f"reading_{i}")
            print("   reading:", " | ".join(words)[:300])
        # The side and back photos are optional.
        tap_text(nodes, "Skip", "Finish with one photo", "Read this photo", "See my result", "Finish")
        i += 1
        time.sleep(4)
        if not nodes:
            safe()
    print("   the photo was not read:", " | ".join(words)[:600])
    keep("scan_unread")
    return False


def foods():
    open_link("fuel", 9)
    tap_text(dump(), "Your foods")
    time.sleep(3)
    for i in range(9):
        nodes = dump()
        add = [n for n in nodes if n.text == "Add"]
        if not add:
            up(.2)
            continue
        tap(add[i % len(add)])
        time.sleep(1.5)
    sh("input swipe 540 700 540 2000 250; input swipe 540 700 540 2000 250")
    time.sleep(2)
    pages("foods", 2)


def eat():
    sh(f"am force-stop {PKG}")
    open_link("fuel", 10)
    for _ in range(3):
        tap_text(dump(), "+")
        time.sleep(1)
    for meal in ("Breakfast", "Lunch"):
        for _ in range(7):
            nodes = dump()
            if any(n.text == meal for n in nodes):
                print("   ate", tap_text(nodes, meal))
                time.sleep(2)
                keep("meal_" + meal.lower())
                break
            up(.3)


def lift():
    sh(f"am force-stop {PKG}")
    open_link("log", 9)
    for i in range(6):
        nodes = dump()
        hit = next((n for n in nodes if n.text.startswith("Log set")), None)
        field = next((n for n in nodes if n.cls == "EditText"), None)
        if not hit or not field:
            up(.25)
            continue
        if i < 4 and field.text in ("0", ""):
            tap(field)
            time.sleep(1)
            sh("input keyevent KEYCODE_MOVE_END KEYCODE_DEL KEYCODE_DEL KEYCODE_DEL; input text 60; input keyevent KEYCODE_BACK")
            time.sleep(1.5)
            keep("log_bar")
            continue
        tap(hit)
        time.sleep(2)
        keep(f"log_set_{i}")
    sh("input swipe 540 700 540 2000 250; input swipe 540 700 540 2000 250")
    time.sleep(2)
    keep("log_top")


def attempt(name, run):
    print(f"\n##### {name}")
    safe()
    try:
        run()
    except Exception as e:
        print("   did not work:", repr(e))


def main():
    os.makedirs(tour.OUT, exist_ok=True)
    # The library that reads photos has no Intel version, so the phone's own version runs, translated.
    print(adb("install", "-r", "-g", "--abi", "arm64-v8a", sys.argv[1], t=300))
    for k in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        sh(f"settings put global {k} 0")
    first = TODAY - datetime.timedelta(days=7 * len(WEIGHT))
    on(first)
    sh(f"pm revoke {PKG} android.permission.POST_NOTIFICATIONS")
    onboard()
    sh("sync")
    for i, (kg, waist) in enumerate(zip(WEIGHT, WAIST)):
        d = first + datetime.timedelta(days=7 * i)

        def week():
            on(d)
            sh(f"am force-stop {PKG}")
            for _ in range(2):
                if tour.record(tour.density_now(), str(kg), str(waist), "39", f"week {i}"):
                    return sh("sync")
                safe()
        attempt(f"week {i}: {d}", week)
    on(TODAY)
    attempt("home before the scan", lambda: page("body", 2))
    attempt("photo scan", photo_scan)
    short = os.environ.get("STORE_SCREENS") == "scan"
    if not short:
        attempt("foods", foods)
    attempt("eat", eat)
    if not short:
        attempt("lift", lift)
    for link, n in (("train", 1), ("fuel", 1), ("body", 1), ("road", 1), ("form", 1), ("compare", 1)) if short else (("body", 4), ("train", 3), ("fuel", 4), ("insights", 4), ("road", 3), ("guide/pull-up", 1), ("guide/back-squat", 1),
                    ("form", 1), ("video", 1), ("physique", 2), ("awards", 1), ("progress", 2), ("alarm", 1), ("stopwatch", 1),
                    ("morning", 1), ("machine", 1), ("flex", 1), ("story", 1), ("compare", 1), ("ask", 1)):
        attempt(link, lambda: page(link, n))
    if short:
        return print("\nDone.")

    def orbit():
        sh(f"am force-stop {PKG}")
        open_link("body", 9)
        sh("input tap 540 2190")
        time.sleep(2)
        keep("orbit")
    attempt("orbit", orbit)
    print("\nDone.")


main()
