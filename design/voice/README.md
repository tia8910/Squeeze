# Squeeze coach voice

Recorded voice lines for the form coach, the physique check and the morning routine, so the
coach speaks in one consistent voice instead of the phone's text to speech.

`lines.json` holds every line in English and Arabic, with the voice to use for each language.

## Output

- English: `app/src/main/res/raw/vo_<id>.mp3`
- Arabic: `app/src/main/res/raw-ar/vo_<id>.mp3` (Android picks it on Arabic phones)
- Mono MP3, 64 kbps, silence trimmed at both ends, loudness matched (about -16 LUFS).

The app looks each line up by id and falls back to the phone voice when a file is missing, so
lines can be added or replaced one at a time.
