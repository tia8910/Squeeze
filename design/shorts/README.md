# Shorts

Finished vertical videos and what they were built from, so a lost machine cannot take them away.

| Video | What it is |
| --- | --- |
| `saturday-ar/squeeze-fit-saturday-comedy-ar.mp4` | "I will start on Saturday": Egyptian Arabic comedy, 62 s, 1080 × 1920. The coach talks to a man with an excuse for each day. |
| `stopwatch-ar/stopwatch-ar.mp4` | "This one is not for watching, it is a workout": Egyptian Arabic, 72 s, 1080 × 1920. The viewer holds a plank with the coach for 30 real seconds, then hears that earphones are enough to follow the time, and sees laps, intervals and the lock screen timer. |
| `muscles-ar/muscles-ar.mp4` | "If your muscles could talk": Egyptian Arabic comedy, 66 s, 1080 × 1920. Four lifts done wrong, the muscle that pays for it complains, then the right form. Made from the coach pictures in the app. |

To build one again, in `src`: `gen.py` (voice), `audio.py` (timing), `matte.py`, `pup.py`, `pupj.py` and `bg.py` (the characters), `mix.py` (music and sound), then `page.html` drawn frame by frame by `shot.js` and joined with ffmpeg. The scripts point at a scratch folder: change the paths at the top first. `three` 0.170.0 goes in `src/three`.

For `stopwatch-ar`: `gen.py`, `audio.py`, then `mat.py`, `fixm.py` and `warp.py` cut the coach out and slow the plank clip to 30 seconds; `mk.py` builds `page.html` from `body.js`; `mix.py` makes the sound. The earphones scene and the new interval line came later: `t2.py` and `t3.py` record them, and `add.py` places them into the first voice track (`tl_v2.json` and its audio).

For `muscles-ar`: `audio.py` gives each muscle its own voice; `up.py`, `cut.py`, `brand.py` and `machine.py` prepare the coach pictures; `warp.py` makes the faults and `morph.py` the moves between poses; then `mk.py`, `shot.js` and `mix.py`. It reuses pieces of the two videos above.
