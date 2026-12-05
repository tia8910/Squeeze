#!/usr/bin/env python3
"""
Mixes the coach alarm tracks: a real music track per theme with the recorded coach lines laid
over it. The music dips under each line and comes back up between them, and the end fades so
the track loops cleanly while the alarm rings.

    python3 tools/voice/alarm_mix.py

Music goes in design/voice/music/<theme>.mp3 (any length; the first 40 seconds are used).
Each theme in THEMES names the voice style it uses; the voices are
res/raw/vo_alarm_<style>_<n>.mp3. Writes res/raw/alarm_<theme>.mp3. A theme without its music
file is skipped. Needs numpy and ffmpeg.
"""
import subprocess
import tempfile
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[2]
RAW = ROOT / "app/src/main/res/raw"
MUSIC = ROOT / "design/voice/music"
SR = 44100

# theme, voice style, seconds of music before the first line, seconds between lines,
# music level while the coach talks (1.0 = unchanged)
THEMES = (
    ("hype", "hype", 4.0, 3.0, 0.3),
    ("gym", "hype", 4.0, 3.0, 0.3),
    ("masri", "hype", 4.0, 3.0, 0.3),
    ("tough", "tough", 3.0, 2.5, 0.28),
    ("boxing", "tough", 3.0, 2.5, 0.28),
    ("calm", "calm", 5.0, 3.5, 0.4),
    ("sunrise", "calm", 5.0, 3.5, 0.4),
)


def load(path, seconds=None):
    args = ["ffmpeg", "-v", "error", "-y", "-i", str(path)]
    if seconds:
        args += ["-t", str(seconds)]
    with tempfile.NamedTemporaryFile(suffix=".raw") as tmp:
        subprocess.run(args + ["-f", "f32le", "-ac", "2", "-ar", str(SR), tmp.name], check=True)
        return np.fromfile(tmp.name, dtype=np.float32).astype(np.float64).reshape(-1, 2)


def mix(theme, style, lead_in, gap, duck_to):
    music_file = next((p for p in (MUSIC / f"{theme}.mp3", MUSIC / f"{theme}.wav") if p.exists()), None)
    voices = [load(p) for p in sorted(RAW.glob(f"vo_alarm_{style}_*.mp3"))]
    if music_file is None or not voices:
        return None
    voices = [v / (np.max(np.abs(v)) or 1) * 0.95 for v in voices]
    length = lead_in + sum(len(v) / SR + gap for v in voices)
    music = load(music_file, length + 1)
    if len(music) < int(length * SR):
        music = np.tile(music, (int(length * SR) // len(music) + 1, 1))
    music = music[: int(length * SR)]
    music = music / (np.max(np.abs(music)) or 1) * 0.8

    gain = np.ones(len(music))
    voice = np.zeros_like(music)
    at = lead_in
    for v in voices:
        i = int(at * SR)
        j = min(len(voice), i + len(v))
        voice[i:j] += v[: j - i]
        gain[max(0, int((at - 0.3) * SR)):int((at + len(v) / SR + 0.4) * SR)] = duck_to
        at += len(v) / SR + gap
    k = int(0.3 * SR)
    gain = np.convolve(gain, np.ones(k) / k, mode="same")
    out = music * gain[:, None] + voice
    fade = int(1.2 * SR)
    out[-fade:] *= np.linspace(1, 0, fade)[:, None]
    out = out / (np.max(np.abs(out)) or 1) * 0.97

    dest = RAW / f"alarm_{theme}.mp3"
    with tempfile.NamedTemporaryFile(suffix=".raw") as tmp:
        out.astype(np.float32).tofile(tmp.name)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(SR), "-ac", "2", "-i", tmp.name,
                        "-c:a", "libmp3lame", "-b:a", "128k", str(dest)], check=True)
    return dest


if __name__ == "__main__":
    for theme in THEMES:
        print(theme[0], mix(*theme) or "skipped: no music file yet")
