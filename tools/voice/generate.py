#!/usr/bin/env python3
"""
Generates the coach voice lines with ElevenLabs, from design/voice/lines.json.

The key is read from ELEVENLABS_API_KEY. In a cloud session where the key is saved as a
network secret for api.elevenlabs.io, leave it unset: the proxy adds the header.

Each line becomes res/raw/vo_<id>.mp3 (English) or res/raw-ar/vo_<id>.mp3 (Arabic): mono,
64 kbps, silence trimmed at both ends, loudness matched to about -16 LUFS. Needs ffmpeg.

    python3 tools/voice/generate.py                  # English lines that have no file yet
    python3 tools/voice/generate.py --lang ar        # Arabic lines that have no file yet
    python3 tools/voice/generate.py --ids alarm_     # only ids starting with alarm_
    python3 tools/voice/generate.py --only n_1,w_to  # only these exact ids
    python3 tools/voice/generate.py --force          # regenerate even when a file exists
    python3 tools/voice/generate.py --dry-run        # list what would be generated
"""
import argparse
import json
import os
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
LINES = ROOT / "design/voice/lines.json"
OUT = {"en": ROOT / "app/src/main/res/raw", "ar": ROOT / "app/src/main/res/raw-ar"}
API = "https://api.elevenlabs.io/v1/text-to-speech/{voice}?output_format=mp3_44100_128"


DEFAULT_SETTINGS = {"stability": 0.45, "similarity_boost": 0.8, "style": 0.35, "use_speaker_boost": True}


def speak(text: str, voice: str, model: str, lang: str, settings: dict | None = None) -> bytes:
    body = {
        "text": text,
        "model_id": model,
        # A line can carry its own settings, e.g. the flat numbers said mid-sentence.
        "voice_settings": settings or DEFAULT_SETTINGS,
    }
    if model != "eleven_multilingual_v2":
        body["language_code"] = lang
    headers = {"Content-Type": "application/json", "Accept": "audio/mpeg"}
    key = os.environ.get("ELEVENLABS_API_KEY")
    # Without a key in the environment the request still carries a placeholder header, which a
    # cloud session's proxy replaces with the saved secret.
    headers["xi-api-key"] = key or "set-by-proxy"
    req = urllib.request.Request(API.format(voice=voice), data=json.dumps(body).encode(), headers=headers, method="POST")
    for attempt in range(4):
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                return r.read()
        except urllib.error.HTTPError as e:
            if e.code in (429, 500, 502, 503) and attempt < 3:
                time.sleep(2 ** attempt * 2)
                continue
            raise SystemExit(f"ElevenLabs said {e.code}: {e.read().decode(errors='replace')[:300]}")
    raise SystemExit("ElevenLabs did not answer")


def finish(raw: bytes, out: Path) -> None:
    """Trims silence at both ends, matches loudness, writes mono 64 kbps."""
    with tempfile.NamedTemporaryFile(suffix=".mp3", delete=False) as f:
        f.write(raw)
        src = f.name
    trim = "silenceremove=start_periods=1:start_threshold=-45dB,areverse,silenceremove=start_periods=1:start_threshold=-45dB,areverse"
    subprocess.run(
        ["ffmpeg", "-v", "error", "-y", "-i", src, "-af", f"{trim},loudnorm=I=-16:TP=-1.5:LRA=11",
         "-ac", "1", "-ar", "44100", "-b:a", "64k", str(out)],
        check=True,
    )
    os.unlink(src)


def main() -> None:
    p = argparse.ArgumentParser()
    p.add_argument("--lang", choices=["en", "ar"], default="en")
    p.add_argument("--ids", default="", help="only ids starting with this")
    p.add_argument("--only", default="", help="only these exact ids, comma separated")
    p.add_argument("--force", action="store_true")
    p.add_argument("--dry-run", action="store_true")
    a = p.parse_args()

    data = json.loads(LINES.read_text(encoding="utf-8"))
    voice = data["voices"][a.lang]
    todo = []
    only = {i.strip() for i in a.only.split(",") if i.strip()}
    for line in data["lines"]:
        if not line["id"].startswith(a.ids):
            continue
        if only and line["id"] not in only:
            continue
        # A line someone recorded by hand is kept as it is, even with --force.
        if line.get(f"{a.lang}_source"):
            continue
        out = OUT[a.lang] / f"vo_{line['id']}.mp3"
        if out.exists() and not a.force:
            continue
        # A line can carry its own spoken text (with delivery tags such as [excited]) and model.
        text = line.get(f"{a.lang}_speak") or line.get(a.lang)
        if text:
            todo.append((line, out, text))

    print(f"{len(todo)} {a.lang} lines to generate")
    for line, out, text in todo:
        model = line.get(f"{a.lang}_model") or data["model"].get("ar_numbers" if a.lang == "ar" and line["id"].startswith("num_") else a.lang)
        print(f"  {line['id']}: {text}")
        if a.dry_run:
            continue
        finish(speak(text, voice, model, a.lang, line.get(f"{a.lang}_settings")), out)
    print("done" if not a.dry_run else "dry run, nothing written")


if __name__ == "__main__":
    sys.exit(main())
