"""Takes every kind of scan on the build that ships, with the coach standing in front of the camera.

The app walk (tour.py) reads the screens of the debug build. This one runs the shrunk release
build, whose code R8 has renamed and cut, and does what a user does: a photo from the gallery,
photos from the camera, the auto camera, the 360 turn, the live checks and the meal scan. The
camera's picture is a video of the coach, so there is a body to find. Any crash fails the run and
prints the stack, with its real names put back from the mapping.

    TOUR_PKG=fit.squeeze.app python3 tools/tour/scan.py app.apk out/ mapping.txt
"""
import os
import re
import subprocess
import sys
import time
import zipfile

import tour
from PIL import Image

from tour import PKG, adb, dump, open_link, sh, shot, tap, tap_text

MAPPING = sys.argv[3] if len(sys.argv) > 3 else ""
found = []
noted = []
# Stops inside the emulator's own graphics memory, which no real phone has.
emulated = []


def named(stack):
    tool = os.path.expandvars("$ANDROID_HOME/cmdline-tools/latest/bin/retrace")
    if not MAPPING or not os.path.exists(tool):
        return stack
    r = subprocess.run([tool, MAPPING], input=stack, capture_output=True, text=True)
    return r.stdout or stack + r.stderr


def crash(where):
    """Whether the app has stopped since the last look, and why."""
    log = adb("logcat", "-d", "-v", "brief", "-b", "crash", t=30)
    adb("logcat", "-b", "crash", "-c")
    lines = [l for l in log.splitlines() if not l.startswith("-----")]
    if not lines:
        return False
    if not tour.ours(log):
        print(f"   (a program of the phone itself stopped during {where}: {log[:600]})")
        return False
    if "Fatal signal" in log and "backtrace" not in log:
        # A stop outside Kotlin code writes where it happened a little later, and sometimes only to a file.
        time.sleep(6)
        more = adb("logcat", "-d", "-v", "brief", "-b", "crash", t=30)
        if "backtrace" not in more:
            more = sh("su 0 sh -c 'f=$(ls -t /data/tombstones/tombstone_?? | head -1); head -70 $f'")
        lines += [l for l in more.splitlines() if not l.startswith("-----")]
        adb("logcat", "-b", "crash", "-c")
    plain = "\n".join(l.split("): ", 1)[-1] for l in lines[:90])
    print(f"\n!!! STOPPED during: {where}\n{named(plain)}\n")
    if "Fatal signal" in log and memory():
        print("   the address is in the emulator's own graphics memory: not the app's, so this is done again")
        emulated.append(where)
    else:
        found.append(where)
    return True


def memory():
    """
    Prints what was in memory where a stop outside Kotlin code happened.

    True only when the phone itself says that the address lies in /dev/goldfish_address_space. That is
    where the emulator puts pictures shared with the computer it runs on, and it can take one back
    while the app still reads it. The video check, with preview, recording and frames at once, meets
    it about once in eight times, in old builds and new ones alike.
    """
    stone = sh("su 0 sh -c 'cat $(ls -t /data/tombstones/tombstone_?? | head -1)'")
    lines = stone.splitlines()
    start = next((i for i, l in enumerate(lines) if l.startswith("memory map")), None)
    at = next((l for l in lines if l.startswith("--->")), "")
    if start is not None:
        places = [int(a, 16) for a in re.findall(r"(?:fault addr 0x|\brip\s+)([0-9a-f]+)", stone)[:4]]
        for i, l in enumerate(lines[start:], start):
            m = re.match(r"[\s>-]*([0-9a-f']+)-([0-9a-f']+)", l)
            near = m and any(int(m[1].replace("'", ""), 16) - 0x40000 <= a <= int(m[2].replace("'", ""), 16) + 0x40000 for a in places)
            if i == start or near or "Fault address" in l:
                print("   map:", l[:200])
    print("   other notes:", "\n".join(l for l in lines if l.startswith(("Abort", "Cause", "Kernel")))[:600])
    print(sh("df -h /data /dev /dev/shm /apex 2>/dev/null; head -5 /proc/meminfo; grep -i shmem /proc/meminfo"))
    return "signal 7 (SIGBUS)" in stone and "/dev/goldfish_address_space" in at


def notes():
    """What the app itself noted about an error it survived."""
    log = adb("logcat", "-d", "-v", "raw", "-s", "SqueezeNote:E", t=30).strip()
    log = "\n".join(l for l in log.splitlines() if not l.startswith("-----"))
    if log:
        noted.append(log.splitlines()[1] if len(log.splitlines()) > 1 else log)
        print("   the app noted:\n" + named(log[:3000]))
    adb("logcat", "-b", "main", "-c")


def look(name):
    nodes = dump()
    if not nodes:
        print("   (the screen could not be read:", sh("uiautomator dump /sdcard/w.xml 2>&1").strip()[:160], "|", sh("dumpsys window | grep -m1 mCurrentFocus").strip()[:120] + ")")
    shot("scan_" + name.replace(" ", "_"))
    print(f"   [{name}] " + " | ".join(dict.fromkeys(n.text or n.desc for n in nodes if n.pkg == PKG and (n.text or n.desc)))[:1500])
    return nodes


def press(*want, tries=6, scroll=False):
    for i in range(tries):
        nodes = dump()
        hit = tap_text(nodes, *want)
        if hit:
            print("   pressed:", hit)
            return hit
        if scroll:
            sh("input swipe 360 1000 360 500 300")
        time.sleep(1.5)
    print("   not found:", want)
    look("missing " + want[0])
    return None


def camera_allowed(yes):
    """Without the camera the scan offers only uploads, and a slow phone is spared the live picture."""
    if yes:
        sh(f"pm clear-permission-flags {PKG} android.permission.CAMERA user-set user-fixed")
        sh(f"pm grant {PKG} android.permission.CAMERA")
    else:
        sh(f"pm revoke {PKG} android.permission.CAMERA")
        sh(f"pm set-permission-flags {PKG} android.permission.CAMERA user-set user-fixed")


def begin(way=None):
    sh(f"am force-stop {PKG}")
    open_link("scan", 8)
    if way:
        press(way, scroll=True)
        time.sleep(1)
    # A busy phone can lose a tap: the scan has started once its button is gone.
    for i in range(5):
        if not press("Start the scan", scroll=True):
            return
        if i:
            # Lost once already: a finger rests on a button for a moment, which a bare tap does not.
            n = next((n for n in dump() if (n.text or n.desc) == "Start the scan"), None)
            if not n:
                return
            x, y = (n.box[0] + n.box[2]) // 2, (n.box[1] + n.box[3]) // 2
            print("   the tap was lost: button at", n.box, "|", sh("dumpsys window | grep -m1 mCurrentFocus").strip()[:120])
            print("   ", adb("logcat", "-d", "-v", "brief", "-s", "ActivityManager:E", "InputDispatcher:W", t=30)[-600:])
            sh(f"input swipe {x} {y} {x} {y} 150")
        for _ in range(6):
            time.sleep(4)
            nodes = dump()
            if nodes and not any((n.text or n.desc) == "Start the scan" for n in nodes):
                return


reports = 0


def finish(what, wait=1200):
    """From a photo taken to a saved record. The muscle read alone takes this phone over seven minutes."""
    end = time.time() + wait
    refused = 0
    while time.time() < end:
        if crash(what):
            return False
        nodes = dump()
        if tap_text(nodes, "Show my report now"):
            print("   the photo was read")
        # A side or back photo the app will not use leaves its step open: go on without it.
        refused = refused + 1 if any(n.desc in ("Upload side photo", "Upload back photo") or n.text in ("Upload side photo", "Upload back photo") for n in nodes) else 0
        if refused == 20:
            look(what + " photo not used")
            sh("input keyevent 4")
        if any("Retake" in (n.text, n.desc) for n in nodes):
            look(what + " result")
            global reports
            reports += 1
            for _ in range(8):
                if tap_text(dump(), "Save"):
                    print("   saved")
                    break
                sh("input swipe 360 1050 360 300 250")
            time.sleep(6)
            look(what + " saved")
            return not crash(what + ", saving")
        time.sleep(3)
    look(what + " still waiting")
    crash(what)
    return False


def watch(what, seconds):
    for i in range(int(seconds // 6)):
        time.sleep(5)
        if crash(what):
            return
        if i % 3 == 0:
            look(f"{what} {i}")


def step(name, run):
    for again in range(3):
        before = len(emulated)
        print(f"\n##### {name}" + (", again" if again else ""))
        try:
            run()
        except Exception as e:
            print("   the test itself failed:", repr(e))
        crash(name)
        notes()
        tour.revive(name)
        if len(emulated) == before:
            return
    # The emulator's fault or not, a step that was not seen to its end has not passed.
    found.append(name + ", not once to its end")


PICTURES = "app/src/main/res/drawable-nodpi/"
count = 0


def upload(im):
    """Puts a picture on the phone and picks it, as the newest photo there."""
    global count
    count += 1
    im.convert("RGB").save("pick.jpg", quality=95)
    name = f"/sdcard/Pictures/pick{count}.jpg"
    adb("push", "pick.jpg", name)
    sh("content call --uri content://media --method scan_volume --arg external_primary")
    time.sleep(2)
    if not press("Upload a photo", "Upload front photo", "Upload side photo", "Upload back photo", tries=10):
        return False
    photo = None
    for _ in range(20):
        time.sleep(3)
        nodes = dump()
        photo = next((n for n in nodes if n.desc.startswith("Photo taken") or n.desc.startswith("Photo ")), None)
        if photo:
            break
    if not photo:
        print("   no photo to pick: " + " | ".join(n.desc or n.text for n in nodes if n.desc or n.text)[:300])
        return False
    tap(photo)
    time.sleep(2)
    tap_text(dump(), "Add", "Done", "Select")
    return True


def photos(front, *more):
    """The three photo scan: the front, then whichever others are given, then the report."""
    def run():
        begin()
        what = "3 photo scan"
        if not upload(front()):
            return
        for name, picture in more:
            for _ in range(90):
                if crash(what + ", reading the photo before the " + name):
                    return
                if tap_text(dump(), name):
                    break
                time.sleep(2)
            else:
                return look("no " + name)
            time.sleep(4)
            if not upload(picture()):
                return
        finish(what)
    return run


def picture(name, crop=None):
    def get():
        im = Image.open(PICTURES + name)
        if crop:
            w, h = im.size
            im = im.crop((int(crop[0] * w), int(crop[1] * h), int(crop[2] * w), int(crop[3] * h)))
        return im.resize((im.width * 2, im.height * 2), Image.LANCZOS)
    return get


def camera():
    begin()
    watch("camera open", 18)
    nodes = dump()
    a = next((n for n in nodes if n.desc == "Upload a photo"), None)
    if not a:
        return look("no shutter")
    y = (a.box[1] + a.box[3]) // 2
    tap_text(nodes, "Off")
    time.sleep(1)
    sh(f"input tap 360 {y}")
    print("   shutter")
    finish("photo from the camera")


def auto():
    begin()
    press("Auto", tries=2)
    watch("auto camera", 45)
    finish("auto camera", 60)


def turn():
    begin("360 turn")
    press("Start the turn", scroll=True)
    watch("360 turn", 80)
    if press("Save", tries=3, scroll=True):
        time.sleep(5)
        look("360 saved")


def live(link, *start, seconds=40):
    def run():
        sh(f"am force-stop {PKG}")
        open_link(link, 8)
        look(link)
        if start:
            press(*start, scroll=True)
        watch(link, seconds)
    return run


def main():
    os.makedirs(tour.OUT, exist_ok=True)
    # The app ships for ARM. Where a library has no Intel version the phone is told to run the ARM
    # code, which this phone can.
    libs = set(zipfile.ZipFile(sys.argv[1]).namelist())
    both = all(n.replace("arm64-v8a", "x86_64") in libs for n in libs if n.startswith("lib/arm64-v8a/"))
    print("   processors:", sh("getprop ro.product.cpu.abilist").strip(), "| every library for Intel:", both)
    # The whole file first, so nothing the app does waits for a part that is still on its way.
    print(adb("install", "--no-incremental", "-r", "-g", *([] if both else ["--abi", "arm64-v8a"]), sys.argv[1], t=300))
    adb("logcat", "-b", "crash", "-c")
    # Everything here is drawn by the processor, so there is less of it to draw.
    sh("wm size 720x1280; wm density 280")
    for k in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        sh(f"settings put global {k} 0")
    time.sleep(3)
    tour.onboard(280)
    crash("start")
    cameras = re.search(r"Number of camera devices: (\d+)", sh("dumpsys media.camera"))
    print("   cameras on this phone:", cameras.group(1) if cameras else "unknown")
    # Only one thing, several times: for finding out why it stops.
    if os.environ.get("TOUR_ONLY") == "video":
        camera_allowed(True)
        for i in range(int(os.environ.get("TOUR_TIMES", "4"))):
            step(f"Video check {i + 1}", live("video", "Start recording", seconds=60))
        print(f"\nDone. Stopped during: {found or 'nothing'}. Emulator's own stops: {emulated or 'none'}.")
        sys.exit(1 if found else 0)
    # The camera first: it is what people use, and what the photos alone do not show.
    camera_allowed(True)
    step("Photo from the camera", camera)
    step("Auto camera", auto)
    camera_allowed(False)
    front = picture("coach_front.jpg")
    side, back = ("Side photo", picture("coach2_side.jpg")), ("Back photo", picture("coach_back.jpg"))
    step("3 photos, whole body", photos(front, side, back))
    step("Front only, filling the picture", photos(picture("coach_front.jpg", (0.1, 0.09, 0.9, 0.90))))
    step("3 photos, cut at the knees", photos(picture("coach2_front.jpg"), side, ("Back photo", picture("coach2_back.jpg"))))
    # Once more as most people have it, with everything moving on screen while the photos are read.
    sh("settings put global animator_duration_scale 1")
    step("3 photos, with animations", photos(front, side, back))
    sh("settings put global animator_duration_scale 0")
    camera_allowed(True)
    step("360 turn", turn)
    step("Live physique check", live("physique", "Start", seconds=50))
    step("Video check", live("video", "Start recording", seconds=60))
    step("Meal scan", live("meal", seconds=20))
    step("Form coach", live("form", seconds=15))
    print(f"\nDone. Stopped during: {found or 'nothing'}. Emulator's own stops: {emulated or 'none'}. Errors survived: {noted or 'none'}. Reports made: {reports}")
    print(adb("shell", "dumpsys", "meminfo", PKG)[:900])
    # A run in which no photo was ever read proves nothing.
    if found or noted or not reports:
        sys.exit(1)


main()
