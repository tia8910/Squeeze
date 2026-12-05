#!/usr/bin/env python3
"""
Produces the alarm music beds in code, so the app owns every note.

Proper production rather than raw oscillators: band-limited supersaws with stereo unison,
resonant filter envelopes, layered drums, plucked strings (Karplus-Strong) for guitar and oud,
an FM electric piano, sidechain pumping, tempo-synced delay, a stereo reverb, bus compression
and a limiter.

    python3 tools/voice/music_synth.py           # writes design/voice/music/<theme>.wav
    python3 tools/voice/alarm_mix.py             # then lays the coach voice over them

Needs numpy, scipy and ffmpeg.
"""
from pathlib import Path

import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, lfilter, sosfilt

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "design/voice/music"
SR = 44100
rng = np.random.default_rng(11)


# ---------------------------------------------------------------- basics

def midi(m):
    return 440.0 * 2 ** ((m - 69) / 12)


def secs(n):
    return np.arange(n) / SR


def adsr(n, a=0.005, d=0.1, s=0.7, r=0.1, hold=None):
    hold = n / SR - r if hold is None else hold
    x = secs(n)
    e = np.where(x < a, x / max(a, 1e-5),
                 np.where(x < a + d, 1 - (1 - s) * (x - a) / max(d, 1e-5), s))
    rel = np.clip((x - hold) / max(r, 1e-5), 0, 1)
    return e * (1 - rel)


def lp(sig, cutoff, order=2):
    sos = butter(order, min(cutoff, SR * 0.45) / (SR / 2), "low", output="sos")
    return sosfilt(sos, sig, axis=0)


def hp(sig, cutoff, order=2):
    sos = butter(order, cutoff / (SR / 2), "high", output="sos")
    return sosfilt(sos, sig, axis=0)


def bp(sig, lo, hi, order=2):
    sos = butter(order, [lo / (SR / 2), min(hi, SR * 0.45) / (SR / 2)], "band", output="sos")
    return sosfilt(sos, sig, axis=0)


def sweep_lp(sig, cutoffs, q=1.4):
    """A resonant low-pass whose cutoff moves sample by sample (state-variable filter)."""
    low = band = 0.0
    out = np.empty_like(sig)
    damp = 1 / q
    for i, v in enumerate(sig):
        f = 2 * np.sin(np.pi * min(cutoffs[i], SR / 6) / SR)
        low += f * band
        high = v - low - damp * band
        band += f * high
        out[i] = low
    return out


def polyblep_saw(freq, n, phase=0.0):
    """A band-limited saw: no aliasing fizz."""
    dt = freq / SR
    ph = (phase + np.arange(n) * dt) % 1.0
    out = 2 * ph - 1
    m = ph < dt
    t = ph[m] / dt
    out[m] -= t + t - t * t - 1
    m = ph > 1 - dt
    t = (ph[m] - 1) / dt
    out[m] -= t * t + t + t + 1
    return out


def supersaw(freq, n, voices=7, detune=0.18, width=0.9):
    """Unison saws spread across the stereo field."""
    out = np.zeros((n, 2))
    for v in range(voices):
        d = (v - (voices - 1) / 2) / ((voices - 1) / 2)
        f = freq * 2 ** (d * detune / 12)
        s = polyblep_saw(f, n, rng.random())
        pan = 0.5 + d * width / 2
        out[:, 0] += s * np.cos(pan * np.pi / 2)
        out[:, 1] += s * np.sin(pan * np.pi / 2)
    return out / voices * 1.6


def stereo(mono, pan=0.5):
    return np.stack([mono * np.cos(pan * np.pi / 2), mono * np.sin(pan * np.pi / 2)], axis=1) * 1.414


def place(track, sound, at):
    if sound.ndim == 1:
        sound = stereo(sound)
    i = int(round(at * SR))
    if i >= len(track) or i + len(sound) <= 0:
        return
    s0 = max(0, -i)
    j = min(len(track), i + len(sound))
    track[max(i, 0):j] += sound[s0:s0 + j - max(i, 0)]


# ---------------------------------------------------------------- effects

def reverb(sig, size=0.82, damp=0.35, wet=0.25, pre=0.02):
    """A Freeverb-style stereo reverb: parallel combs into series all-passes."""
    combs = [1557, 1617, 1491, 1422, 1277, 1356, 1188, 1116]
    alls = [556, 441, 341, 225]
    out = np.zeros_like(sig)
    mono = sig.mean(axis=1)
    pre_n = int(pre * SR)
    x = np.concatenate([np.zeros(pre_n), mono])[: len(mono)]
    for ch, spread in ((0, 0), (1, 23)):
        acc = np.zeros(len(x))
        for c in combs:
            d = c + spread
            # Damped feedback comb as an IIR filter.
            b = np.zeros(d + 1)
            b[d] = 1.0
            a = np.zeros(d + 2)
            a[0] = 1.0
            a[d] = -size * (1 - damp)
            a[d + 1] = -size * damp
            acc += lfilter(b, a[: d + 2], x)
        y = acc / len(combs)
        for ap in alls:
            d = ap + spread
            b = np.zeros(d + 1)
            b[0], b[d] = -0.5, 1.0
            a = np.zeros(d + 1)
            a[0], a[d] = 1.0, -0.5
            y = lfilter(b, a, y)
        out[:, ch] = y
    return sig * (1 - wet) + hp(out, 200) * wet * 3


def delay(sig, seconds, feedback=0.35, wet=0.25, pingpong=True):
    n = int(seconds * SR)
    out = sig.copy()
    tap = sig.copy()
    for k in range(1, 6):
        tap = np.roll(tap, n, axis=0)
        tap[:n] = 0
        tap = lp(tap * feedback, 5000)
        if pingpong:
            tap = tap[:, ::-1]
        out += tap * wet / feedback
    return out


def sidechain(sig, beats, beat, depth=0.6, release=0.22):
    """Ducks [sig] on every kick so the track breathes."""
    g = np.ones(len(sig))
    rn = int(release * beat * SR * 2)
    curve = 1 - depth * (1 - np.linspace(0, 1, rn) ** 0.6)
    for b in beats:
        i = int(b * SR)
        j = min(len(g), i + rn)
        if i < len(g):
            g[i:j] = np.minimum(g[i:j], curve[: j - i])
    return sig * g[:, None]


def compress(sig, threshold=0.3, ratio=4.0, attack=0.005, release=0.12):
    level = np.abs(sig).max(axis=1)
    a = np.exp(-1 / (attack * SR))
    r = np.exp(-1 / (release * SR))
    env = np.empty_like(level)
    e = 0.0
    for i, v in enumerate(level):
        e = a * e + (1 - a) * v if v > e else r * e + (1 - r) * v
        env[i] = e
    over = np.maximum(env / threshold, 1.0)
    gain = over ** (1 / ratio - 1)
    return sig * gain[:, None]


def master(sig, loud=0.92):
    sig = hp(sig, 28)
    sig = compress(sig, 0.35, 2.5, 0.01, 0.2)
    sig = sig / (np.max(np.abs(sig)) or 1) * 1.4
    sig = np.tanh(sig) / np.tanh(1.4)
    return sig / (np.max(np.abs(sig)) or 1) * loud


# ---------------------------------------------------------------- instruments

def kick(punch=1.0, n_sec=0.5):
    n = int(n_sec * SR)
    x = secs(n)
    f = 48 + 190 * np.exp(-x * 38)
    sub = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-x * 6.5)
    click = hp(rng.standard_normal(n), 2500) * np.exp(-x * 300) * 0.35
    return np.tanh(2.2 * punch * (sub + click)) * 0.9


def snare(tone=190, bright=1.0):
    n = int(0.35 * SR)
    x = secs(n)
    body = np.sin(2 * np.pi * tone * x) * np.exp(-x * 30) * 0.5
    noise = bp(rng.standard_normal(n), 1500, 9000 * bright) * np.exp(-x * 16) * 0.7
    return stereo(body + noise)


def clap():
    n = int(0.4 * SR)
    x = secs(n)
    noise = bp(rng.standard_normal(n), 900, 7000)
    e = np.zeros(n)
    for o in (0, 0.011, 0.022, 0.033):
        e += (x >= o) * np.exp(-np.clip(x - o, 0, None) * 140)
    e += np.exp(-x * 14) * 0.45
    return np.stack([noise * e * 0.6, np.roll(noise, 37) * e * 0.6], axis=1)


def hat(open_=False, pan=0.6):
    n = int((0.3 if open_ else 0.06) * SR)
    x = secs(n)
    # Six detuned square partials: the metallic colour of a real hat.
    metal = sum(np.sign(np.sin(2 * np.pi * f * x)) for f in (317, 450, 627, 830, 1020, 1342))
    sig = hp(metal + rng.standard_normal(n) * 2, 7000) * np.exp(-x * (11 if open_ else 70))
    return stereo(sig * 0.12, pan)


def sub_bass(m, n, glide_from=None):
    x = secs(n)
    f = np.full(n, midi(m))
    if glide_from is not None:
        f = midi(m) + (midi(glide_from) - midi(m)) * np.exp(-x * 40)
    ph = 2 * np.pi * np.cumsum(f) / SR
    return np.tanh(1.4 * (np.sin(ph) + 0.25 * np.sin(2 * ph))) * adsr(n, 0.004, 0.1, 0.8, 0.04)


def pluck_string(m, n, brightness=0.55, body=0.996):
    """Karplus-Strong: a plucked string, used for guitar and oud."""
    period = int(SR / midi(m))
    buf = lp(rng.uniform(-1, 1, period), 2000 + 9000 * brightness, 1)
    out = np.zeros(n)
    for i in range(n):
        v = buf[i % period]
        out[i] = v
        buf[i % period] = body * 0.5 * (v + buf[(i + 1) % period])
    return out


def epiano(m, n, vel=0.8):
    """An FM electric piano: bell-like attack, warm sustain, gentle tremolo."""
    x = secs(n)
    f = midi(m)
    mod_env = np.exp(-x * 5) * 2.2 * vel + 0.35
    mod = np.sin(2 * np.pi * f * 1.0 * x) * mod_env
    car = np.sin(2 * np.pi * f * x + mod)
    tine = np.sin(2 * np.pi * f * 14 * x) * np.exp(-x * 40) * 0.12 * vel
    e = adsr(n, 0.002, 1.2, 0.35, 0.3)
    trem = 1 + 0.08 * np.sin(2 * np.pi * 4.8 * x)
    return (car + tine) * e * trem * 0.35 * vel


def pad(chord, n, cutoff=1800):
    out = np.zeros((n, 2))
    for m in chord:
        out += supersaw(midi(m), n, 5, 0.12, 1.0)
    out = lp(out / len(chord), cutoff)
    return out * adsr(n, 0.6, 0.5, 0.85, 0.8)[:, None]


def riser(n):
    x = secs(n)
    noise = rng.standard_normal((n, 2))
    cut = 300 + 9000 * (x / x[-1]) ** 2.5
    mono = sweep_lp(noise[:, 0], cut, 2.0) * (x / x[-1]) ** 2
    return stereo(mono * 0.35)


def impact():
    n = int(2.5 * SR)
    x = secs(n)
    boom = np.sin(2 * np.pi * (40 + 60 * np.exp(-x * 8)) * x) * np.exp(-x * 2.2)
    crash = hp(rng.standard_normal(n), 4000) * np.exp(-x * 2.0) * 0.25
    return stereo(boom * 0.9 + crash)


# ---------------------------------------------------------------- tracks

def hype(seconds=40):
    """Festival workout EDM, 128 BPM, A minor: a filtered build, a riser, then the drop."""
    bpm = 128
    beat = 60 / bpm
    bar = 4 * beat
    n = int(seconds * SR)
    drums = np.zeros((n, 2))
    music = np.zeros((n, 2))
    prog = [(57, [69, 72, 76]), (53, [65, 69, 72]), (48, [67, 72, 76]), (55, [67, 71, 74])]  # Am F C G
    build_bars = 4
    kicks = []
    bars = int(seconds / bar) + 1
    for bi in range(bars):
        s = bi * bar
        root, chord = prog[bi % 4]
        drop = bi >= build_bars
        # Drums
        for b in range(4):
            tb = s + b * beat
            if drop or bi >= 2:
                place(drums, stereo(kick(1.0 if drop else 0.7)), tb)
                kicks.append(tb)
            if drop and b in (1, 3):
                place(drums, clap() * 0.9, tb)
                place(drums, snare(200) * 0.4, tb)
            place(drums, hat(False, 0.35) * (1 if drop else 0.6), tb + beat / 2)
            if drop:
                place(drums, hat(False, 0.65) * 0.5, tb + beat / 4)
                place(drums, hat(False, 0.65) * 0.5, tb + 3 * beat / 4)
        if drop and bi % 2 == 1:
            place(drums, hat(True, 0.5) * 0.8, s + 3.5 * beat)
        # Snare roll speeding up through the last build bar.
        if bi == build_bars - 1:
            k = 0
            for div in (4, 8, 16):
                step = beat * 4 / div / 2
                for i in range(div // 2):
                    place(drums, snare(220) * (0.2 + 0.5 * k / 14), s + k * step if k * step < bar else s + bar - step)
                    k += 1
        # Bass: off-beat pumping eighths in the drop, long notes in the build.
        if drop:
            for e in range(8):
                ts = s + e * beat / 2
                bn = int(beat / 2 * 0.9 * SR)
                place(music, stereo(sub_bass(root - 24, bn) * 0.75), ts)
        else:
            place(music, stereo(sub_bass(root - 24, int(bar * SR)) * 0.35), s)
        # Chords: a wide supersaw stab pattern, filtered open as the build rises.
        rhythm = [0, 1.5, 3, 4.5, 6] if drop else [0]
        for r in rhythm:
            length = beat * (0.9 if drop else 3.9)
            cn = int(length * SR)
            ch = np.zeros((cn, 2))
            for m in chord:
                ch += supersaw(midi(m), cn, 7, 0.2, 1.0)
            if drop:
                cut = 5500
            else:
                cut = 500 + 2600 * (bi / build_bars)
            ch = lp(ch / len(chord), cut) * adsr(cn, 0.004, 0.15, 0.6, 0.06)[:, None]
            place(music, ch * (0.55 if drop else 0.4), s + r * beat / 2 * (1 if drop else 0))
        # Lead hook once the drop lands: a pluck with ping-pong delay.
        if drop:
            hook = [76, 74, 72, 74, 76, 79, 76, 74] if bi % 2 == 0 else [72, 74, 76, 74, 72, 71, 69, 71]
            for e, m in enumerate(hook):
                ln = int(beat / 2 * SR)
                tone = polyblep_saw(midi(m), ln) * 0.5 + polyblep_saw(midi(m + 12), ln) * 0.2
                tone = lp(tone, 4200) * adsr(ln, 0.002, 0.12, 0.25, 0.05)
                place(music, stereo(tone * 0.55, 0.5 + 0.2 * np.sin(e)), s + e * beat / 2)
    place(music, riser(int(2 * bar * SR)), (build_bars - 2) * bar)
    place(music, impact() * 0.8, build_bars * bar)
    music = sidechain(music, kicks, beat, 0.65)
    music = delay(music, beat * 0.75, 0.35, 0.18)
    music = reverb(music, 0.84, 0.3, 0.22)
    drums = reverb(drums, 0.7, 0.4, 0.08)
    return master(drums * 0.9 + music)


def calm(seconds=40):
    """Morning lo-fi: an electric piano in warm seventh chords, soft swung drums, vinyl and rain."""
    bpm = 74
    beat = 60 / bpm
    bar = 4 * beat
    n = int(seconds * SR)
    out = np.zeros((n, 2))
    drums = np.zeros((n, 2))
    prog = [[50, 57, 60, 64, 65], [48, 55, 59, 62, 64], [46, 53, 57, 60, 62], [45, 52, 55, 60, 64]]  # Dm9 Cmaj9 Bbmaj9 Am7
    swing = beat * 0.12
    for bi in range(int(seconds / bar) + 1):
        s = bi * bar
        chord = prog[bi % 4]
        # Piano: the chord rolled, then a little answering figure.
        for i, m in enumerate(chord):
            pn = int(bar * 1.1 * SR)
            place(out, stereo(epiano(m, pn, 0.55 + 0.1 * (i == len(chord) - 1)), 0.35 + 0.08 * i), s + i * 0.025)
        fig = [chord[-1] + 12, chord[-2] + 12, chord[-3] + 12]
        for k, m in enumerate(fig):
            place(out, stereo(epiano(m, int(beat * SR), 0.35), 0.65), s + 2.5 * beat + k * beat / 2 + swing * (k % 2))
        # Bass
        place(out, stereo(sub_bass(chord[0] - 12, int(bar * 0.95 * SR)) * 0.4), s)
        if bi >= 1:
            for b in range(4):
                tb = s + b * beat
                if b in (0, 2):
                    place(drums, stereo(lp(kick(0.6), 3000)) * 0.6, tb)
                if b in (1, 3):
                    place(drums, lp(snare(180, 0.5), 5000) * 0.45, tb)
                for h in range(2):
                    place(drums, hat(False, 0.6) * 0.5, tb + h * beat / 2 + swing * h)
    # Vinyl crackle and soft rain.
    crackle = np.zeros(n)
    idx = rng.integers(0, n, int(seconds * 18))
    crackle[idx] = rng.uniform(-1, 1, len(idx))
    crackle = hp(crackle, 1500) * 0.25
    rain = lp(hp(rng.standard_normal((n, 2)), 1200), 6000) * 0.02
    out = lp(out, 5500)
    out = reverb(out, 0.86, 0.45, 0.3)
    return master(out + lp(drums, 7000) * 0.8 + stereo(crackle) + rain, 0.85)


def masri(seconds=40):
    """An Egyptian morning: darbuka in maqsum, an oud melody in hijaz and a warm bass."""
    bpm = 104
    beat = 60 / bpm
    bar = 4 * beat
    n = int(seconds * SR)
    out = np.zeros((n, 2))
    drums = np.zeros((n, 2))

    def doum(v=1.0):
        dn = int(0.45 * SR)
        x = secs(dn)
        f = 92 * (1 + 0.35 * np.exp(-x * 30))
        return stereo(np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-x * 8) * v)

    def tek(v=1.0, pan=0.6):
        tn = int(0.12 * SR)
        x = secs(tn)
        ring = np.sin(2 * np.pi * 1180 * x) * np.exp(-x * 45) + 0.5 * np.sin(2 * np.pi * 2370 * x) * np.exp(-x * 70)
        slap = bp(rng.standard_normal(tn), 2500, 10000) * np.exp(-x * 90)
        return stereo((ring * 0.5 + slap) * 0.35 * v, pan)

    def riq(v=1.0):
        rn = int(0.25 * SR)
        x = secs(rn)
        jingle = hp(rng.standard_normal(rn), 6000) * np.exp(-x * 18)
        return stereo(jingle * 0.15 * v, 0.3)

    # Maqsum: D T . T D . T . on eighths, with ghost teks between.
    maqsum = ["D", "T", None, "T", "D", None, "T", None]
    for bi in range(int(seconds / bar) + 1):
        s = bi * bar
        for e, hit in enumerate(maqsum):
            ts = s + e * beat / 2
            if hit == "D":
                place(drums, doum(), ts)
            elif hit == "T":
                place(drums, tek(1.0, 0.62), ts)
            else:
                place(drums, tek(0.35, 0.4), ts)
            place(drums, tek(0.2, 0.7), ts + beat / 4)
            if e % 2 == 0:
                place(drums, riq(0.8), ts)
        if bi >= 2:
            place(drums, stereo(kick(0.8)) * 0.6, s)
            place(drums, stereo(kick(0.8)) * 0.5, s + 2 * beat)
    # Hijaz on D: D Eb F# G A Bb C D. An oud melody with tremolo flourishes.
    melody = [
        (62, 1), (63, .5), (66, .5), (67, 1), (69, 1),
        (70, .5), (69, .5), (67, .5), (66, .5), (67, 1), (66, .5), (63, .5),
        (62, 1), (66, .5), (69, .5), (74, 1), (72, .5), (70, .5),
        (69, .5), (67, .5), (66, .5), (63, .5), (62, 2),
    ]
    t0 = 2 * bar
    pos = t0
    while pos < seconds - 1:
        for m, dur in melody:
            if pos >= seconds - 1:
                break
            dn = int(min(dur * beat * 1.4, 2.0) * SR)
            note = pluck_string(m - 12, dn, 0.6, 0.995) * 0.6
            place(out, stereo(note, 0.42), pos)
            if dur >= 1:
                # Risha tremolo on long notes, the oud's signature.
                for k in range(1, int(dur * 4)):
                    place(out, stereo(pluck_string(m - 12, int(0.25 * SR), 0.5, 0.99) * 0.25, 0.42), pos + k * beat / 4)
            pos += dur * beat
    # Bass on the doum: D, then C, then Bb, back to D.
    roots = [38, 38, 36, 34]
    for bi in range(int(seconds / bar) + 1):
        s = bi * bar
        r = roots[bi % 4]
        for e in (0, 4):
            place(out, stereo(sub_bass(r - 12, int(beat * 1.6 * SR)) * 0.55), s + e * beat / 2)
    # A soft string drone underneath.
    out += pad([50, 57, 62], n, 1200) * 0.18
    out = reverb(out, 0.8, 0.4, 0.2)
    drums = reverb(drums, 0.65, 0.5, 0.12)
    return master(out + drums * 0.95)


TRACKS = {"hype": hype, "calm": calm, "masri": masri}

if __name__ == "__main__":
    import sys

    OUT.mkdir(parents=True, exist_ok=True)
    names = sys.argv[1:] or list(TRACKS)
    for name in names:
        audio = TRACKS[name]()
        wavfile.write(OUT / f"{name}.wav", SR, (audio * 32767).astype(np.int16))
        print(OUT / f"{name}.wav")
