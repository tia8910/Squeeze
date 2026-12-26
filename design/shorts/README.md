# Shorts

Finished vertical videos and what they were built from, so a lost machine cannot take them away.

| Video | What it is |
| --- | --- |
| `saturday-ar/squeeze-fit-saturday-comedy-ar.mp4` | "I will start on Saturday": Egyptian Arabic comedy, 62 s, 1080 × 1920. The coach talks to a man with an excuse for each day. |

To build one again, in `src`: `gen.py` (voice), `audio.py` (timing), `matte.py`, `pup.py`, `pupj.py` and `bg.py` (the characters), `mix.py` (music and sound), then `page.html` drawn frame by frame by `shot.js` and joined with ffmpeg. The scripts point at a scratch folder: change the paths at the top first. `three` 0.170.0 goes in `src/three`.
