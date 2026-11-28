# Squeeze coach voice

Recorded voice lines for the form coach, the physique check and the morning routine, so the
coach speaks in one consistent voice instead of the phone's text to speech.

`lines.json` holds every line in English and Arabic, with the voice and model to use for each language.
The Arabic lines are written in everyday Egyptian Arabic, for an Egyptian voice, and are generated
with the language set to Arabic. Some words are spelled the way they are said (تبأى for تبقى).

## Output

- English: `app/src/main/res/raw/vo_<id>.mp3`
- Arabic: `app/src/main/res/raw-ar/vo_<id>.mp3` (Android picks it on Arabic phones)
- Mono MP3, 64 kbps, silence trimmed at both ends, loudness matched (about -16 LUFS).

The app looks each line up by id and falls back to the phone voice when a file is missing, so
lines can be added or replaced one at a time.
