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

## Per line options

- `en_speak` / `ar_speak`: the text sent for the recording when it differs from `en` / `ar`.
- `en_settings` / `ar_settings`: voice settings for that line only. The flat numbers `n_1` to
  `n_20` and `w_set_of` use a high stability and no style, so they sound like the middle of a
  sentence in the next exercise call ("three" "sets of" "eight" "to" "twelve"). The `num_*`
  clips stay for counts said on their own.
- `--only id1,id2` regenerates exact ids (with `--force` to replace files).
