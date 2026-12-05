#!/usr/bin/env python3
"""
Builds the coach alarm tracks: an original music bed per style, synthesised here so the app
owns every note, with the recorded coach lines laid over it. The music dips under the voice
and comes back up between lines.

    python3 tools/voice/alarm_mix.py            # writes res/raw/alarm_<style>.mp3

Needs numpy and ffmpeg. Voice files are res/raw/vo_alarm_<style>_<n>.mp3; missing ones are
skipped, so a style mixes with whatever lines exist.
"""
import subprocess
import tempfile
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[2]
RAW = ROOT / "app/src/main/res/raw"
SR = 44100
rng = np.random.default_rng(7)


def t(sec):
    return np.arange(int(sec * SR)) / SR


def env(n, a=0.005, d=0.2, s=0.0, sus=0.0):
    """Attack, exponential decay to a sustain level."""
    x = np.arange(n) / SR
    e = np.where(x < a, x / a, s + (1 - s) * np.exp(-(x - a) / max(d, 1e-4)))
    return e


def kick(strength=1.0):
    n = int(0.45 * SR)
    x = np.arange(n) / SR
    f = 45 + 110 * np.exp(-x * 28)
    ph = 2 * np.pi * np.cumsum(f) / SR
    body = np.sin(ph) * np.exp(-x * 7)
    click = rng.standard_normal(n) * np.exp(-x * 400) * 0.25
    return strength * np.tanh(1.6 * (body + click))


def clap():
    n = int(0.25 * SR)
    x = np.arange(n) / SR
    noise = rng.standard_normal(n)
    # Three quick bursts make it a clap rather than a snare.
    e = sum(np.exp(-np.clip(x - o, 0, None) * 60) * (x >= o) for o in (0, 0.012, 0.024))
    tail = np.exp(-x * 18)
    return 0.45 * noise * np.maximum(e, tail * 0.5)


def hat(open_=False):
    n = int((0.18 if open_ else 0.05) * SR)
    x = np.arange(n) / SR
    noise = rng.standard_normal(n)
    hp = np.diff(noise, prepend=0)
    return 0.18 * hp * np.exp(-x * (18 if open_ else 90))


def tom(freq):
    n = int(0.5 * SR)
    x = np.arange(n) / SR
    f = freq * (1 + 0.6 * np.exp(-x * 20))
    return 0.8 * np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-x * 6)


def saw(freq, n, detune=0.0):
    x = np.arange(n) / SR
    out = np.zeros(n)
    for d in (-detune, 0.0, detune):
        ph = (x * freq * (1 + d)) % 1.0
        out += 2 * ph - 1
    return out / 3


def lowpass(sig, cutoff):
    a = np.exp(-2 * np.pi * cutoff / SR)
    out = np.empty_like(sig)
    y = 0.0
    for i, v in enumerate(sig):
        y = (1 - a) * v + a * y
        out[i] = y
    return out


def note(m):
    return 440.0 * 2 ** ((m - 69) / 12)


def place(track, sound, at):
    i = int(at * SR)
    j = min(len(track), i + len(sound))
    if i < len(track):
        track[i:j] += sound[: j - i]


def pad(chord, n, bright=900):
    out = np.zeros(n)
    for m in chord:
        out += saw(note(m), n, detune=0.004)
    out = lowpass(out / len(chord), bright)
    fade = np.minimum(1, np.minimum(np.arange(n) / (0.4 * SR), (n - np.arange(n)) / (0.4 * SR)))
    return out * fade


def bed_hype(seconds):
    bpm = 128
    beat = 60 / bpm
    n = int(seconds * SR)
    drums = np.zeros(n)
    music = np.zeros(n)
    prog = [(57, [57, 60, 64]), (53, [53, 57, 60]), (48, [48, 52, 55]), (55, [55, 59, 62])]  # Am F C G
    bar = 4 * beat
    k = kick()
    for b in range(int(seconds / beat)):
        tb = b * beat
        bar_i = int(tb / bar)
        build = bar_i < 1  # one bar of build before the drop
        place(drums, k * (0.45 if build else 1.0), tb)
        if b % 4 in (1, 3):
            place(drums, clap() * (0.5 if build else 1), tb)
        for h in range(2):
            place(drums, hat(open_=(h == 1 and not build)), tb + h * beat / 2)
    for bar_i in range(int(seconds / bar) + 1):
        root, chord = prog[bar_i % 4]
        start = bar_i * bar
        if start >= seconds:
            break
        length = int(min(bar, seconds - start) * SR)
        place(music, 0.35 * pad([c + 12 for c in chord], length, 1400), start)
        # Driving off-beat bass.
        for e in range(8):
            ts = start + e * beat / 2 + beat / 4
            bn = int(beat / 2 * 0.8 * SR)
            b_sig = lowpass(saw(note(root - 12), bn), 500) * env(bn, 0.003, 0.12)
            place(music, 0.55 * b_sig, ts)
        # A bright arpeggio once the drop lands.
        if bar_i >= 1:
            for e in range(8):
                m = chord[e % 3] + 24
                an = int(beat / 2 * SR)
                place(music, 0.12 * saw(note(m), an) * env(an, 0.002, 0.08), start + e * beat / 2)
    # Riser across the build.
    rn = int(bar * SR)
    x = np.arange(rn) / SR
    riser = rng.standard_normal(rn) * (x / x[-1]) ** 2 * 0.12
    place(music, riser, 0)
    return drums + music


def bed_calm(seconds):
    n = int(seconds * SR)
    out = np.zeros(n)
    prog = [[60, 64, 67, 71], [57, 60, 64, 67], [53, 57, 60, 64], [55, 59, 62, 67]]  # Cmaj7 Am7 Fmaj7 G
    bar = 3.4
    for i in range(int(seconds / bar) + 1):
        s = i * bar
        if s >= seconds:
            break
        length = int(min(bar + 0.6, seconds - s) * SR)
        place(out, 0.45 * pad(prog[i % 4], length, 700), s)
        # A soft bell on each chord.
        for j, m in enumerate(prog[i % 4][::-1][:3]):
            bn = int(1.6 * SR)
            x = np.arange(bn) / SR
            bell = (np.sin(2 * np.pi * note(m + 12) * x) + 0.3 * np.sin(2 * np.pi * note(m + 24) * x)) * np.exp(-x * 2.5)
            place(out, 0.12 * bell, s + j * 0.42)
    return out


def bed_tough(seconds):
    bpm = 140
    beat = 60 / bpm
    n = int(seconds * SR)
    out = np.zeros(n)
    k = kick(1.2)
    for b in range(int(seconds / beat)):
        tb = b * beat
        place(out, k, tb)
        if b % 2 == 1:
            place(out, clap(), tb)
        if b % 4 == 3:
            place(out, tom(110), tb + beat / 2)
            place(out, tom(82), tb + 3 * beat / 4)
        place(out, hat(), tb + beat / 2)
    # Gritty pulsing bass on E, then G.
    for b in range(int(seconds / (beat / 2))):
        ts = b * beat / 2
        root = 40 if (ts // (8 * beat)) % 2 == 0 else 43
        bn = int(beat / 2 * 0.9 * SR)
        bass = np.tanh(3 * lowpass(saw(note(root - 12), bn, 0.01), 380)) * env(bn, 0.002, 0.15)
        place(out, 0.5 * bass, ts)
    # Brass-like stabs every two bars.
    for b in range(0, int(seconds / beat), 8):
        sn = int(0.35 * SR)
        stab = lowpass(sum(saw(note(m), sn, 0.006) for m in (52, 55, 59, 64)), 2200) * env(sn, 0.01, 0.2)
        place(out, 0.3 * stab, b * beat)
    return out


def load_voice(path):
    with tempfile.NamedTemporaryFile(suffix=".raw") as tmp:
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(path), "-f", "f32le", "-ac", "1", "-ar", str(SR), tmp.name], check=True)
        return np.fromfile(tmp.name, dtype=np.float32).astype(np.float64)


def normalise(sig, peak):
    m = np.max(np.abs(sig)) or 1.0
    return sig / m * peak


def mix(style, bed_fn, lead_in, gap, music_level, duck_to, name=None):
    voices = [load_voice(p) for p in sorted(RAW.glob(f"vo_alarm_{style}_*.mp3"))]
    if not voices:
        return None
    voices = [normalise(v, 0.9) for v in voices]
    total = lead_in + sum(len(v) / SR + gap for v in voices) + 1.0
    raw_bed = bed_fn(total)
    # Level the bed by its loudness, not its peak, so one bright whistle or bell cannot push the
    # rest of the music down.
    rms = np.sqrt(np.mean(raw_bed ** 2)) or 1.0
    bed = raw_bed / rms * 0.16 * music_level
    voice = np.zeros(len(bed))
    gain = np.ones(len(bed))
    at = lead_in
    for v in voices:
        place(voice, v, at)
        i, j = int((at - 0.25) * SR), int((at + len(v) / SR + 0.35) * SR)
        gain[max(0, i):j] = duck_to
        at += len(v) / SR + gap
    # Smooth the ducking so the music glides down and back up.
    kernel = np.ones(int(0.25 * SR)) / int(0.25 * SR)
    gain = np.convolve(gain, kernel, mode="same")
    out = bed * gain + voice
    # Fade the very end so the loop point is clean.
    fe = int(0.6 * SR)
    out[-fe:] *= np.linspace(1, 0, fe)
    out = np.tanh(1.7 * out) / np.tanh(1.7)
    out = normalise(out, 0.95)
    dest = RAW / f"alarm_{name or style}.mp3"
    with tempfile.NamedTemporaryFile(suffix=".raw") as tmp:
        out.astype(np.float32).tofile(tmp.name)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", tmp.name,
                        "-c:a", "libmp3lame", "-b:a", "96k", str(dest)], check=True)
    return dest


if __name__ == "__main__":
    for style, fn, lead, gap, level, duck in (
        ("hype", bed_hype, 3.0, 2.0, 1.1, 0.32),
        ("calm", bed_calm, 3.0, 2.6, 0.8, 0.4),
        ("tough", bed_tough, 2.0, 1.6, 1.1, 0.3),
    ):
        print(mix(style, fn, lead, gap, level, duck))


# ---- Themed beds: built from training sounds -------------------------------------------------

def heartbeat(strength=1.0):
    """Lub-dub: two soft low thumps."""
    def thump(f, d):
        n = int(0.22 * SR)
        x = np.arange(n) / SR
        return np.sin(2 * np.pi * f * (1 + 0.5 * np.exp(-x * 30)) * x) * np.exp(-x * d)
    out = np.zeros(int(0.5 * SR))
    place(out, thump(55, 14), 0)
    place(out, 0.7 * thump(48, 16), 0.16)
    return strength * out


def breath(seconds, inhale=True):
    n = int(seconds * SR)
    x = np.arange(n) / SR
    shape = np.sin(np.pi * x / seconds) ** 2
    noise = lowpass(rng.standard_normal(n), 1800 if inhale else 1100)
    return 0.25 * noise * shape


def whistle(seconds=0.6, freq=2900):
    """A coach's pea whistle: a pure tone with a fast warble."""
    n = int(seconds * SR)
    x = np.arange(n) / SR
    f = freq * (1 + 0.025 * np.sin(2 * np.pi * 32 * x))
    tone = np.sin(2 * np.pi * np.cumsum(f) / SR)
    e = np.minimum(1, x / 0.02) * np.minimum(1, (seconds - x) / 0.05)
    return 0.07 * tone * e + 0.01 * rng.standard_normal(n) * e


def clank():
    """Iron plates knocking: inharmonic partials that ring and die."""
    n = int(0.7 * SR)
    x = np.arange(n) / SR
    out = sum(a * np.sin(2 * np.pi * f * x) * np.exp(-x * d) for f, a, d in ((523, 1, 9), (1187, .6, 12), (1931, .4, 16), (2789, .25, 22)))
    return 0.35 * out + 0.2 * rng.standard_normal(n) * np.exp(-x * 120)


def bell():
    """A boxing ring bell."""
    n = int(2.2 * SR)
    x = np.arange(n) / SR
    out = sum(a * np.sin(2 * np.pi * f * x) * np.exp(-x * d) for f, a, d in ((830, 1, 1.6), (1660, .5, 2.4), (2230, .35, 3.0), (3070, .2, 4.0)))
    return 0.4 * out


def step():
    """A running footstep on a path: a short low thud and grit."""
    n = int(0.12 * SR)
    x = np.arange(n) / SR
    return 0.35 * np.sin(2 * np.pi * 70 * x) * np.exp(-x * 40) + 0.12 * lowpass(rng.standard_normal(n), 2500) * np.exp(-x * 45)


def chirp():
    n = int(0.12 * SR)
    x = np.arange(n) / SR
    f = 3200 + 1800 * np.sin(np.pi * x / x[-1])
    return 0.07 * np.sin(2 * np.pi * np.cumsum(f) / SR) * np.sin(np.pi * x / x[-1])


def stomp():
    n = int(0.3 * SR)
    x = np.arange(n) / SR
    return 0.9 * np.tanh(2 * np.sin(2 * np.pi * 60 * x) * np.exp(-x * 14) + 0.3 * lowpass(rng.standard_normal(n), 400) * np.exp(-x * 20))


def doum():
    n = int(0.4 * SR)
    x = np.arange(n) / SR
    return 0.9 * np.sin(2 * np.pi * 85 * (1 + 0.3 * np.exp(-x * 25)) * x) * np.exp(-x * 9)


def tek():
    n = int(0.09 * SR)
    x = np.arange(n) / SR
    ring = np.sin(2 * np.pi * 980 * x) * np.exp(-x * 50)
    return 0.35 * (ring + 0.6 * np.diff(rng.standard_normal(n), prepend=0) * np.exp(-x * 70))


def mizmar(m, seconds):
    """A reedy double-reed lead for the Egyptian bed."""
    n = int(seconds * SR)
    x = np.arange(n) / SR
    f = note(m) * (1 + 0.006 * np.sin(2 * np.pi * 5.5 * x))
    ph = 2 * np.pi * np.cumsum(f) / SR
    tone = np.sin(ph) + 0.5 * np.sin(2 * ph) + 0.35 * np.sin(3 * ph) + 0.2 * np.sin(5 * ph)
    e = np.minimum(1, x / 0.03) * np.minimum(1, (seconds - x) / 0.04)
    return 0.12 * np.tanh(1.5 * tone) * e


def bed_heartbeat(seconds):
    """Your heart waking up: a slow beat and breathing that speed up into a full groove."""
    n = int(seconds * SR)
    out = np.zeros(n)
    tt, bpm = 0.0, 58.0
    while tt < seconds:
        place(out, heartbeat(0.6), tt)
        tt += 60 / bpm
        bpm = min(124, bpm * 1.055)
    for k in range(0, int(seconds / 4)):
        place(out, breath(1.6, True), k * 4)
        place(out, breath(2.0, False), k * 4 + 1.8)
    # Pads swell in as the heart speeds up.
    swell = np.linspace(0, 1, n) ** 1.5
    pads = np.zeros(n)
    prog = [[57, 60, 64], [53, 57, 60], [48, 52, 55], [55, 59, 62]]
    for i in range(int(seconds / 2.5) + 1):
        s = i * 2.5
        if s < seconds:
            place(pads, 0.35 * pad(prog[i % 4], int(min(3.0, seconds - s) * SR), 900), s)
    return out + pads * swell


def bed_gym(seconds):
    """Iron and a whistle: a beat played on the gym floor."""
    bpm = 122
    beat = 60 / bpm
    n = int(seconds * SR)
    out = np.zeros(n)
    place(out, whistle(0.45), 0.1)
    place(out, whistle(0.9), 0.75)
    k = kick()
    for b in range(int(seconds / beat)):
        tb = 1.8 + b * beat
        if tb >= seconds:
            break
        place(out, k, tb)
        if b % 2 == 1:
            place(out, clank(), tb)
        place(out, hat(), tb + beat / 2)
        if b % 8 == 7:
            place(out, clank() * 0.6, tb + beat * 0.75)
    for bar_i in range(int(seconds / (4 * beat)) + 1):
        root = [45, 41, 48, 43][bar_i % 4]
        for e in range(8):
            ts = 1.8 + bar_i * 4 * beat + e * beat / 2
            bn = int(beat / 2 * 0.85 * SR)
            place(out, 0.5 * lowpass(saw(note(root), bn, 0.008), 520) * env(bn, 0.003, 0.14), ts)
    # A whistle every eight bars to call the next set.
    for w in np.arange(1.8 + 16 * beat, seconds, 16 * beat):
        place(out, whistle(0.35), w)
    return out


def bed_boxing(seconds):
    """Ding ding: a ring bell, then a skipping rope rhythm with punches on the beat."""
    bpm = 150
    beat = 60 / bpm
    n = int(seconds * SR)
    out = np.zeros(n)
    for i in range(3):
        place(out, bell(), i * 0.28)
    k = kick(1.2)
    for b in range(int(seconds / beat)):
        tb = 1.4 + b * beat
        if tb >= seconds:
            break
        # The rope ticks on every half beat, the punch lands on the beat.
        place(out, hat() * 1.6, tb)
        place(out, hat() * 1.2, tb + beat / 2)
        if b % 2 == 0:
            place(out, k, tb)
        else:
            place(out, clap() * 1.2, tb)
    for bar_i in range(int(seconds / (4 * beat)) + 1):
        s = 1.4 + bar_i * 4 * beat
        sn = int(0.3 * SR)
        place(out, 0.28 * lowpass(sum(saw(note(m), sn, 0.006) for m in (50, 53, 57)), 2000) * env(sn, 0.01, 0.15), s)
    place(out, bell(), seconds - 2.2)
    return out


def bed_sunrise(seconds):
    """A morning run: birds, footsteps at running cadence and a warm rising chord."""
    n = int(seconds * SR)
    out = np.zeros(n)
    for c in rng.uniform(0, seconds, int(seconds * 1.4)):
        place(out, chirp(), c)
    spm = 168
    tt = 2.0
    while tt < seconds:
        place(out, step(), tt)
        tt += 60 / spm
    prog = [[60, 64, 67, 72], [62, 65, 69, 74], [64, 67, 71, 76], [65, 69, 72, 77]]
    for i in range(int(seconds / 3) + 1):
        s = i * 3
        if s < seconds:
            place(out, 0.4 * pad(prog[i % 4], int(min(3.4, seconds - s) * SR), 1100), s)
    return out


def bed_stadium(seconds):
    """Stomp, stomp, clap: the stadium wants you up, with a whistle and brass on top."""
    bpm = 82
    beat = 60 / bpm
    n = int(seconds * SR)
    out = np.zeros(n)
    for b in range(int(seconds / beat)):
        tb = b * beat
        if b % 2 == 0:
            place(out, stomp(), tb)
            place(out, stomp(), tb + beat / 2)
        else:
            place(out, clap() * 1.6, tb)
            place(out, clap() * 0.7, tb + 0.012)
    for b in range(0, int(seconds / beat), 8):
        sn = int(0.6 * SR)
        place(out, 0.3 * lowpass(sum(saw(note(m), sn, 0.006) for m in (48, 55, 60, 64)), 1800) * env(sn, 0.02, 0.4), b * beat)
        place(out, whistle(0.3, 3100), b * beat + 4 * beat)
    return out


def bed_masri(seconds):
    """Egyptian morning: a darbuka in maqsum and a mizmar line in hijaz."""
    bpm = 112
    beat = 60 / bpm
    n = int(seconds * SR)
    out = np.zeros(n)
    # Maqsum on eighths: D T . T D . T .
    pattern = ["D", "T", None, "T", "D", None, "T", None]
    for bar_i in range(int(seconds / (4 * beat)) + 1):
        s = bar_i * 4 * beat
        for e, hit in enumerate(pattern):
            ts = s + e * beat / 2
            if ts >= seconds:
                break
            if hit == "D":
                place(out, doum(), ts)
            elif hit == "T":
                place(out, tek(), ts)
            place(out, tek() * 0.25, ts + beat / 4)
    # Hijaz on D: D Eb F# G A Bb C D.
    phrase = [62, 63, 66, 67, 69, 67, 66, 63, 62, 66, 69, 70, 69, 67, 66, 62]
    for i, m in enumerate(phrase * 4):
        ts = 2 * beat + i * beat / 2
        if ts >= seconds:
            break
        place(out, mizmar(m + 12, beat / 2 * 0.95), ts)
    for bar_i in range(int(seconds / (4 * beat)) + 1):
        s = bar_i * 4 * beat
        bn = int(4 * beat * SR)
        place(out, 0.3 * lowpass(saw(note(38), bn, 0.004), 300) * env(bn, 0.02, 1.2), s)
    return out


THEMES = (
    # name, bed, voice style, lead-in, gap, music level, duck
    ("heartbeat", bed_heartbeat, "calm", 4.0, 2.4, 1.0, 0.35),
    ("sunrise", bed_sunrise, "calm", 3.0, 2.4, 0.9, 0.35),
    ("gym", bed_gym, "hype", 2.6, 2.0, 1.1, 0.3),
    ("masri", bed_masri, "hype", 3.0, 2.0, 1.0, 0.32),
    ("boxing", bed_boxing, "tough", 2.0, 1.7, 1.4, 0.3),
    ("stadium", bed_stadium, "tough", 2.4, 1.8, 1.6, 0.3),
)


def mix_theme(name, bed_fn, style, lead_in, gap, music_level, duck_to):
    return mix(style, bed_fn, lead_in, gap, music_level, duck_to, name=name)


if __name__ == "__main__":
    for theme in THEMES:
        print(mix_theme(*theme))
