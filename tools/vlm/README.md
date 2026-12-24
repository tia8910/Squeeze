# On-device vision-language model

The app reads body fat from **how a body looks** — whether the abdominal muscles show
through the skin — with a CLIP ViT-B/32 model (OpenCLIP, trained on LAION-2B) running on the phone. It is the one
reading taken from inside the outline, and the only one that can tell a stage-lean
bodybuilder from a man with a soft lower stomach whose waist is the same width.

Nothing leaves the phone. The app holds no `INTERNET` permission.

## What ships

| file | size | where it comes from |
|---|---|---|
| `clip_vitb32_laion_q4.onnx` | 48.5 MB | CLIP image encoder (LAION-2B), fetched by `prepare_clip.py` from a pinned URL, SHA-256 verified; matrix weights to 4-bit (blocks of 128), patch convolution to 8-bit. Not in git. |
| `clip_prompts.json` | 73 KB | Text embeddings of the fifteen descriptions in `prompts.py`, made once by `embed_prompts.py`. In git. |

Native code ships for arm64-v8a only (see `app/build.gradle.kts`), which is every phone
Play has required 64-bit support on since 2019.

The text encoder (254 MB) does not ship: the sentences never change, so their embeddings
are computed here instead of on every phone.

## How it reads

The photo is padded to a square, resized to 224 and embedded. Each of three phrasings of
five bodies turns the similarities into a probability;
the reading is the expected body fat, averaged over the three phrasings. See
`AppearanceEstimator` in `:core`.

## The scale is the app's own ladder

The five reference bodies are valued exactly as the app's appearance ladder values them:
stage condition 5%, abs clearly visible relaxed 8%, soft layer over the lower stomach 15%,
no visible abs 20%, clearly rounded stomach 30%. The first version used 10% and 28% for two
of them, which put the AI on a different scale from the ladder printed under its reading.
Re-anchoring changed no model and no text, only what the answers are worth:

| | target | anchors 5/10/15/20/28 | **anchors 5/8/15/20/30 (shipped)** |
|---|---|---|---|
| stage-lean bodybuilder | 7% | 7.7 | **7.3** |
| lean man, abs visible relaxed | 8% | 10.8 | **9.1** |
| softer man, day 1 | 16% | 16.8 | **16.7** |
| softer man, day 2 | 16% | 15.5 | **15.1** |
| average error | | 1.2 | **0.8** |

## The model is shown the torso, not the whole photograph

The same lean man read 9.1% photographed from the waist up and 12.3% photographed full
length: his legs and the floor took half of the model's 224 pixels. The app now crops each
front photograph by its pose landmarks — head to a sixth of the trunk below the hips, twice
the shoulder width across (`AppearanceEstimator.region`) — before the model sees it:

| | target | whole photo | **torso crop (shipped)** |
|---|---|---|---|
| stage-lean bodybuilder | 7% | 7.6 | **8.4** |
| lean man, waist-up | 8% | 9.2 | **9.5** |
| lean man, full length | 8% | 12.3 | **9.6** |
| softer man, day 1 | 16% | 15.8 | **15.0** |
| softer man, day 2 | 16% | 15.8 | **15.2** |

The crop was chosen as the middle of a flat region in a grid of 36 alternatives, not the
grid's best cell, so that it is not fitted to five photographs.

Tuning further to force every photo onto its target would be fitting four photographs, and
would make the next one worse.

## Which model, and why

Four photographs, all run locally; no photograph went through CI or anywhere else.

| | true (approx.) | OpenAI B/32 | OpenAI B/16 | LAION-400M B/16 | **LAION-2B B/32, as shipped (48.5 MB)** |
|---|---|---|---|---|---|
| stage-lean bodybuilder | ~5% | 7.1 | 9.6 | 7.0 | **7.7** |
| lean man, abs visible relaxed | ~10% | 13.1 | 12.7 | 11.7 | **10.8** |
| man with a soft lower stomach, day 1 | ~16% | 15.2 | 12.8 | 16.9 | **16.8** |
| same man, day 2 | ~16% | 14.0 | 13.1 | 16.9 | **15.5** |
| average error | | 2.0 | 3.3 | 1.4 | **1.2** |

(First four columns full precision; the last is the compressed file the app ships, through the
phone's preprocessing and onnxruntime 1.20. Mirroring every photo moves no reading by more than
a point.)

The LAION-2B model has OpenAI's architecture and cost but learned from about five times as many
web images — which is where photographs of trained and untrained bodies come from. The B/16
models look at the image in finer patches for four times the compute and were no better.

Four photographs rank correctly and land within about two points; that is enough to trust the
ordering and nowhere near a validation, so the reading carries ±5.

Two things that were tried and do not work: prompts containing numbers ("a man with 15
percent body fat" scored every photo within a point of 16%), and using it for women (the
descriptions are of men; it is switched off for women until there are some for women).

## Licences

CLIP weights: OpenCLIP ViT-B/32 laion2b_s34b_b79k, MIT. ONNX export: Jina `clip-as-service` (Apache-2.0).
ONNX Runtime: MIT.

## Regenerating

```
pip install onnx==1.17.0 onnxruntime==1.20.1   # the version the app runs
python tools/vlm/prepare_clip.py   # image encoder into app/src/main/assets
pip install open_clip_torch
python tools/vlm/embed_prompts.py  # after any change to prompts.py
```

## A soft waist under trained shoulders

The five bodies above are lean trained men and untrained soft ones, so a muscular man with a soft
waist read as lean. Now the abs crop decides first: where a six pack shows, the reading stands;
where none does, it is settled from descriptions of the waist alone (60%), the outline's waist over
hips (30%, slope from 250 men weighed underwater) and the first read without its six pack bodies
(10%). See `SoftRead` in `:core`.

| made picture of one body | first read | settled, plain | range over wall colour, half light, low contrast, half size, further away |
|---|---|---|---|
| 10% | 9.0 | 9.0 | 8.8 to 9.6 |
| 18% | 9.8 | 17.2 | 15.8 to 18.1 |
| 24% | 12.7 | 20.8 | 18.6 to 21.4 |
| 36% | 26.7 | 28.0 | 25.7 to 30.2 |

These are made pictures of one person, the waist wording was picked on them, and the percentages
are what they were drawn to look like, not lab results. A real photograph with a known figure is
still what this needs most.

## Dark photos, and progress between scans

Measured on six made pictures. With less light on the sensor (half, a third, a fifth) the waist
reading was 2.0 points off and muscle scores 15 to 18 points in 100; brightened first by `Exposure`,
0.45 points and 8 or 9. The gain comes from the brightest 2% of the whole frame, not from the body.

One body at 10 and at 24% read its chest 85 and 51, arms 87 and 66, legs 71 and 56: more fat over the
same muscle. `MuscleProgress` takes that out, and weighs the outline's sizes against the trunk, which
move far less with light: shoulders over waist 0.7%, shoulders 1.8%, arms 2.9%, thighs 4.3%.
The slopes come from one made body, so they are a first estimate, not a law.

## Muscle groups

The same image encoder also judges six muscle groups one at a time (`PhysiqueRegions` crops
each from the pose landmarks). Each group is scored against pairs of sentences in
`muscle_prompts.py` — developed against undeveloped — and the embeddings ship as
`clip_muscles.json`, written by `embed_prompts.py` alongside `clip_prompts.json`. No new
model, no extra megabytes beyond 165 KB of numbers.

On the five test photographs (probability of "developed"):

| | shoulders | chest | arms | abs | back width | legs |
|---|---|---|---|---|---|---|
| stage-lean bodybuilder | 0.47 | 0.74 | 0.51 | 0.98 | 0.84 | 0.67 |
| lean man, waist-up | 0.38 | 0.55 | 0.75 | 0.98 | 0.46 | — |
| lean man, full length | 0.37 | 0.35 | 0.57 | 0.98 | 0.52 | 0.51 |
| softer man, day 1 | 0.27 | 0.22 | 0.32 | 0.47 | 0.30 | — |
| softer man, day 2 | 0.32 | 0.40 | 0.30 | 0.49 | 0.34 | 0.20 |

It separates the trained bodies from the untrained one on every group. It is not precise:
the bodybuilder's shoulders read average because he is flexing with his arms up, and the
same lean man's chest moves 0.2 between framings. The app shows it as a coach's impression,
in three bands, not as a measurement.

### What moves a reading

Measured on the shipped 48.5 MB model with the app's own coach and pose pictures (made, not
real people, so this says how steady a reading is, not how right it is). Root mean square
shift of a muscle score out of 100:

| change to the photo | shift |
|---|---|
| blur of 0.2% of its height | 10 |
| blur of 0.4% | 22 |
| blur of 0.8% | 42 to 47, and body fat reads 2.3 higher |
| light halved | 7 |
| two stops darker | 14 |
| shrunk to a 640 pixel camera frame | 11 |
| crop nudged by a few per cent, one look | 9 |
| the same, four looks averaged | 6.6 |

So the sharpest shot of a burst is the one read, blurred shots are taken again
(`FrameQuality`), several shots are settled together (`MuscleFusion`), the physique check
reads its photo as well as its live frames, and a change under 12 points is not shown as one.

Tried and dropped: brightening a dark photo before reading it (made the shift larger, 7 to 12
at half light), mirroring half of the looks, and more looks per photo for the machine scanner.
